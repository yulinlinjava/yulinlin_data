package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.auth.AbstractUserSecurityManager;
import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.auth.LoginAuthenticatorRegistry;
import com.yulinlin.data.security.auth.LoginException;
import com.yulinlin.data.security.auth.LoginResult;
import com.yulinlin.data.security.auth.LoginSession;
import com.yulinlin.data.security.auth.SecurityContext;
import com.yulinlin.data.security.auth.UserStore;
import com.yulinlin.data.security.jwt.TokenRejectedException.Reason;
import com.yulinlin.data.security.limit.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * JWT 安全管理器。默认是纯无状态 JWT：Token 格式和验签委托 JwtTokenCodec，通过 userId 加载当前用户，
 * 不保存登录记录。以下能力默认关闭，按配置开启：
 * <ul>
 *     <li>环境绑定（binding）：签发时记录国家、语言、时区，之后任何一项变化 Token 即失效；</li>
 *     <li>Cookie（cookie）：指定端用 HttpOnly Cookie 下发和读取 Token，写请求校验 CSRF；</li>
 *     <li>refresh 轮换（refresh）：短 access token + 服务端保存的 refresh token，旧 refresh 被重用时作废该设备的全部 Token。</li>
 * </ul>
 */
public final class JwtSecurityManager extends AbstractUserSecurityManager {
    private static final Logger log = LoggerFactory.getLogger(JwtSecurityManager.class);
    static final String CSRF = "csrf";
    static final String SESSION = "sid";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final Pattern REFRESH_FORMAT = Pattern.compile("[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 可选扩展；未提供的项使用默认行为。 */
    public record Extensions(CountryResolver countries, IpResolver ipResolver, RefreshTokenStore refreshTokens) {
        public static final Extensions NONE = new Extensions(null, null, null);
    }

    private final JwtTokenCodec tokens;
    private final JwtProperties properties;
    private final EnvironmentBinding environment;
    private final JwtCookies cookies;
    private final RefreshTokenStore refreshTokens;

    public JwtSecurityManager(UserStore users, JwtProperties properties, LoginAuthenticatorRegistry authenticators) {
        this(users, new DefaultJwtTokenCodec(properties), properties, authenticators);
    }

    public JwtSecurityManager(UserStore users, JwtTokenCodec tokens, JwtProperties properties,
                              LoginAuthenticatorRegistry authenticators) {
        this(users, tokens, properties, authenticators, Extensions.NONE);
    }

    public JwtSecurityManager(UserStore users, JwtTokenCodec tokens, JwtProperties properties,
                              LoginAuthenticatorRegistry authenticators, Extensions extensions) {
        super(users, authenticators);
        properties.validate();
        this.tokens = Objects.requireNonNull(tokens, "JwtTokenCodec 不能为空");
        this.properties = properties;
        Extensions options = extensions == null ? Extensions.NONE : extensions;
        if (properties.anyCountryBinding() && options.countries() == null) {
            throw new IllegalStateException("已开启国家绑定（yulinlin.security.jwt.binding.country），但没有国家识别方式："
                    + "请注册 CountryResolver Bean，或配置 yulinlin.security.jwt.binding.country-header，或把 country 设为 false");
        }
        IpResolver ips = options.ipResolver();
        this.environment = new EnvironmentBinding(properties, options.countries(), request -> {
            String ip = ips == null ? null : ips.resolve(request);
            return ip == null || ip.isBlank() ? request.getRemoteAddr() : ip;
        });
        this.cookies = new JwtCookies(properties.getCookie());
        this.refreshTokens = properties.getRefresh().isEnabled()
                ? (options.refreshTokens() == null ? new InMemoryRefreshTokenStore() : options.refreshTokens())
                : null;
    }

    @Override
    protected LoginResult createLogin(IUserDetails user, String deviceType, String authType) {
        HttpServletRequest request = currentRequest();
        Map<String, String> bound = new TreeMap<>();
        environment.capture(properties.bindingRule(deviceType), request, bound);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String familyId = refreshTokens == null ? null : randomToken(16);
        Instant familyExpiresAt = refreshTokens == null ? null : now.plus(properties.getRefresh().getTtl());
        return issue(user, deviceType, authType, bound, familyId, familyExpiresAt, now);
    }

    /** 签发 access token（以及开启时的 refresh token），设置当前上下文，按端写 Cookie 或放进响应体。 */
    private LoginResult issue(IUserDetails user, String deviceType, String authType, Map<String, String> environmentBindings,
                              String familyId, Instant familyExpiresAt, Instant now) {
        String userId = user.getUserId();
        boolean cookie = properties.usesCookie(deviceType);
        HttpServletResponse response = cookie ? requireResponse() : null;
        Map<String, String> bindings = new TreeMap<>(environmentBindings);
        String csrf = null;
        if (cookie) {
            csrf = randomToken(32);
            bindings.put(CSRF, hash(csrf));
        }
        if (familyId != null) bindings.put(SESSION, familyId);

        String token = tokens.generate(user, deviceType, authType, Map.copyOf(bindings));
        TokenInfo info = verifiedInfo(token);
        // 回读生成结果，不能允许自定义生成器改写本次登录的用户、设备或绑定。
        if (info == null || !userId.equals(info.userId()) || !deviceType.equals(info.deviceType())
                || !authType.equals(info.authType()) || !info.bindings().equals(TokenInfo.copyBindings(bindings))
                || !userId.equals(user.getUserId())) {
            throw new IllegalStateException("JwtTokenCodec 生成与解析结果不一致，请保留本次登录的 userId、deviceType、authType 和 bindings");
        }

        String refreshToken = null;
        Instant refreshExpiresAt = null;
        if (familyId != null) {
            String id = randomToken(16);
            String secret = randomToken(32);
            Map<String, String> refreshBindings = new TreeMap<>(bindings);
            refreshBindings.remove(SESSION);
            RefreshTokenRecord record = new RefreshTokenRecord(id, familyId, hash(secret), userId, deviceType, authType,
                    refreshBindings, familyExpiresAt, now, false);
            refreshExpiresAt = record.expiresAt(properties.getRefresh().getIdleTimeout());
            refreshTokens.save(record, Duration.between(now, refreshExpiresAt));
            refreshToken = id + "." + secret;
        }

        LoginSession session = new LoginSession(token, info.expiresAt(), user, info.authType());
        SecurityContext.set(session);
        if (!cookie) return new LoginResult(token, info.expiresAt(), user, info.authType(), refreshToken, refreshExpiresAt);

        Duration accessAge = Duration.between(Instant.now(), info.expiresAt());
        cookies.writeAccess(response, token, accessAge);
        if (refreshToken != null) cookies.writeRefresh(response, refreshToken, Duration.between(Instant.now(), refreshExpiresAt));
        cookies.writeCsrf(response, csrf, refreshExpiresAt == null ? accessAge : Duration.between(Instant.now(), refreshExpiresAt));
        // Token 只放在 HttpOnly Cookie 中，响应体不返回，避免被前端脚本读取。
        return new LoginResult(null, info.expiresAt(), user, info.authType(), null, refreshExpiresAt);
    }

    @Override
    public LoginSession resolveSession(String token) {
        TokenInfo info = verifiedInfo(token);
        if (info == null) return null;
        checkBindings(info, currentRequest());
        IUserDetails user = getUserDetails(info.userId());
        // 用户加载期间 Token 也可能到期；不能把加载耗时变成额外有效期。
        return user == null || !info.validAt(Instant.now())
                ? null : new LoginSession(token, info.expiresAt(), user, info.authType());
    }

    private void checkBindings(TokenInfo info, HttpServletRequest request) {
        Map<String, String> bound = info.bindings();
        if (request != null) {
            Object source = request.getAttribute(JwtLoginInterceptor.TOKEN_SOURCE_ATTRIBUTE);
            boolean fromCookie = JwtLoginInterceptor.SOURCE_COOKIE.equals(source);
            if (fromCookie != properties.usesCookie(info.deviceType())) throw reject(Reason.TOKEN_SOURCE_MISMATCH, null);
            if (fromCookie) checkCsrf(request, bound.get(CSRF));
        }
        String changed = environment.changed(properties.bindingRule(info.deviceType()), bound, request);
        if (changed != null) throw reject(Reason.ENVIRONMENT_CHANGED, changed);
        if (refreshTokens != null) {
            String familyId = bound.get(SESSION);
            if (familyId == null || refreshTokens.isFamilyRevoked(familyId)) throw reject(Reason.SESSION_REVOKED, null);
        }
    }

    private void checkCsrf(HttpServletRequest request, String expectedHash) {
        if (SAFE_METHODS.contains(request.getMethod().toUpperCase(java.util.Locale.ROOT))) return;
        String presented = request.getHeader(cookies.csrfHeader());
        if (expectedHash == null || presented == null || presented.isBlank() || presented.length() > 256
                || !MessageDigest.isEqual(hash(presented.strip()).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII))) {
            throw reject(Reason.CSRF_INVALID, null);
        }
    }

    /**
     * 用当前请求里的 refresh token 换一组新 Token：Cookie 端读 refresh Cookie（需带 CSRF 请求头），
     * 其他端读 yulinlin.security.jwt.refresh.header 请求头。业务在一个 @ApiPublic 的 POST 接口里调用即可。
     */
    public LoginResult renew() {
        HttpServletRequest request = currentRequest();
        if (request == null) throw new IllegalStateException("renew() 只能在 Web 请求中调用，非 Web 场景请使用 renew(String)");
        String fromCookie = properties.getCookie().isEnabled() ? JwtCookies.read(request, cookies.refreshName()) : null;
        if (fromCookie != null) return renew(fromCookie, true, request);
        return renew(request.getHeader(properties.getRefresh().getHeader()), false, request);
    }

    /** 用客户端提交的 refresh token（如安卓放在请求体里）换一组新 Token。 */
    public LoginResult renew(String refreshToken) {
        return renew(refreshToken, false, currentRequest());
    }

    private LoginResult renew(String refreshToken, boolean fromCookie, HttpServletRequest request) {
        SecurityContext.clear();
        if (refreshTokens == null) throw new IllegalStateException("未开启 yulinlin.security.jwt.refresh.enabled");
        if (refreshToken == null || !REFRESH_FORMAT.matcher(refreshToken).matches()) throw reject(Reason.REFRESH_INVALID, null);
        String id = refreshToken.substring(0, 22);
        RefreshTokenRecord record = refreshTokens.find(id);
        if (record == null || !MessageDigest.isEqual(hash(refreshToken.substring(23)).getBytes(StandardCharsets.US_ASCII),
                record.secretHash().getBytes(StandardCharsets.US_ASCII))) {
            throw reject(Reason.REFRESH_INVALID, null);
        }
        Duration remaining = Duration.between(Instant.now(), record.familyExpiresAt());
        if (refreshTokens.isFamilyRevoked(record.familyId())) throw reject(Reason.SESSION_REVOKED, null);
        if (record.consumed()) {
            refreshTokens.revokeFamily(record.familyId(), remaining);
            log.warn("检测到已使用的 refresh token 被再次使用，已作废该设备（userId={}, deviceType={}）的全部 Token",
                    record.userId(), record.deviceType());
            throw reject(Reason.REFRESH_REUSED, null);
        }
        Instant now = Instant.now();
        if (!record.expiresAt(properties.getRefresh().getIdleTimeout()).isAfter(now)) throw reject(Reason.REFRESH_EXPIRED, null);
        if (fromCookie != properties.usesCookie(record.deviceType())) throw reject(Reason.TOKEN_SOURCE_MISMATCH, null);
        if (fromCookie) checkCsrf(request, record.bindings().get(CSRF));
        String changed = environment.changed(properties.bindingRule(record.deviceType()), record.bindings(), request);
        if (changed != null) {
            // 环境变化的 refresh 请求只可能来自持有 refresh token 的一方，按泄露处理，作废整个设备的登录。
            refreshTokens.revokeFamily(record.familyId(), remaining);
            throw reject(Reason.ENVIRONMENT_CHANGED, changed);
        }
        if (!refreshTokens.consume(id)) {
            refreshTokens.revokeFamily(record.familyId(), remaining);
            log.warn("refresh token 被并发重复使用，已作废该设备（userId={}, deviceType={}）的全部 Token",
                    record.userId(), record.deviceType());
            throw reject(Reason.REFRESH_REUSED, null);
        }
        IUserDetails user = loadRequiredUser(record.userId());
        Map<String, String> environmentBindings = new TreeMap<>(record.bindings());
        environmentBindings.remove(CSRF);
        try {
            return issue(user, record.deviceType(), record.authType(), environmentBindings, record.familyId(),
                    record.familyExpiresAt(), now.truncatedTo(ChronoUnit.SECONDS));
        } catch (RuntimeException | Error failure) {
            SecurityContext.clear();
            throw failure;
        }
    }

    /**
     * 清理当前请求身份。未开启 refresh 时与原来一样：已签发 Token 仍有效至到期，客户端应删除 Token。
     * 开启 refresh 时撤销本次登录（该设备）的全部 Token；开启 Cookie 时同时清除 Cookie。
     */
    @Override
    public void logout() {
        String token = SecurityContext.getToken();
        SecurityContext.clear();
        HttpServletRequest request = currentRequest();
        if (refreshTokens != null) {
            TokenInfo info = token == null ? null : verifiedInfo(token);
            if (info != null && info.bindings().get(SESSION) != null) {
                refreshTokens.revokeFamily(info.bindings().get(SESSION), properties.getRefresh().getTtl());
            }
            String refreshToken = request == null ? null
                    : properties.getCookie().isEnabled() && JwtCookies.read(request, cookies.refreshName()) != null
                    ? JwtCookies.read(request, cookies.refreshName())
                    : request.getHeader(properties.getRefresh().getHeader());
            revokeByRefreshToken(refreshToken);
        }
        if (properties.getCookie().isEnabled()) {
            HttpServletResponse response = currentResponse();
            if (response != null && !response.isCommitted()) cookies.clear(response);
        }
    }

    private void revokeByRefreshToken(String refreshToken) {
        if (refreshToken == null || !REFRESH_FORMAT.matcher(refreshToken).matches()) return;
        RefreshTokenRecord record = refreshTokens.find(refreshToken.substring(0, 22));
        if (record != null && MessageDigest.isEqual(hash(refreshToken.substring(23)).getBytes(StandardCharsets.US_ASCII),
                record.secretHash().getBytes(StandardCharsets.US_ASCII))) {
            refreshTokens.revokeFamily(record.familyId(), Duration.between(Instant.now(), record.familyExpiresAt()));
        }
    }

    private TokenInfo verifiedInfo(String token) {
        if (token == null || token.isBlank() || token.length() > 8192
                || token.chars().anyMatch(Character::isWhitespace)) return null;
        try {
            TokenInfo info = tokens.parse(token);
            return info != null && info.validAt(Instant.now()) ? info : null;
        } catch (TokenRejectedException error) {
            throw error;
        } catch (LoginException error) {
            // 只把 Token 验证失败视为匿名，不吞掉密钥服务等基础设施异常。
            return null;
        }
    }

    private static TokenRejectedException reject(Reason reason, String detail) {
        if (log.isDebugEnabled()) log.debug("JWT 被拒绝：{}{}", reason, detail == null ? "" : " (" + detail + ")");
        return new TokenRejectedException(reason, detail);
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }

    private static HttpServletResponse currentResponse() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servlet ? servlet.getResponse() : null;
    }

    private static HttpServletResponse requireResponse() {
        HttpServletResponse response = currentResponse();
        if (response == null || response.isCommitted()) {
            throw new IllegalStateException("该端配置为 Cookie 模式，登录必须在可写响应的 Web 请求中进行");
        }
        return response;
    }

    private static String randomToken(int bytes) {
        byte[] value = new byte[bytes];
        RANDOM.nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
