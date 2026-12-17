package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.auth.LoginAuthenticatorRegistry;
import com.yulinlin.data.security.auth.LoginResult;
import com.yulinlin.data.security.auth.LoginSession;
import com.yulinlin.data.security.auth.SecurityContext;
import com.yulinlin.data.security.auth.UserIdLogin;
import com.yulinlin.data.security.auth.UserStore;
import com.yulinlin.data.security.jwt.TokenRejectedException.Reason;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtBindingTest {
    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);
    private final AtomicReference<String> country = new AtomicReference<>("CN");

    @AfterEach void clear() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContext.clear();
    }

    // ---------- 环境检测 ----------

    @Test void defaultsKeepOldBehaviourWithoutBindingClaims() {
        JwtSecurityManager manager = manager(properties());
        bind(request("POST"));
        String token = manager.login(new UserIdLogin("u1", "android")).token();
        bind(request("GET"));
        assertThat(manager.resolveSession(token)).isNotNull();
        assertThat(new DefaultJwtTokenCodec(properties()).parse(token).bindings()).isEmpty();
    }

    @Test void unlistedOrEmptyDeviceIsNotChecked() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("web", List.of()));
        assertThat(properties.envCheckRule("web").enabled()).isFalse();
        assertThat(properties.envCheckRule("android").enabled()).isFalse();
    }

    @Test void anyEnvironmentChangeInvalidatesToken() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("android", List.of("country", "Accept-Language", "X-Time-Zone")));
        JwtSecurityManager manager = manager(properties);
        bind(envRequest("POST", "zh-CN,zh;q=0.9", "Asia/Shanghai"));
        String token = manager.login(new UserIdLogin("u1", "android")).token();

        bind(envRequest("GET", " zh-CN,zh;q=0.9 ", "Asia/Shanghai"));
        assertThat(manager.resolveSession(token)).as("只忽略首尾空白").isNotNull();

        bind(envRequest("GET", "zh-CN,zh;q=0.9,en;q=0.5", "Asia/Shanghai"));
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "Accept-Language");

        bind(envRequest("GET", "zh-CN,zh;q=0.9", "Asia/Tokyo"));
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "X-Time-Zone");

        bind(envRequest("GET", "zh-CN,zh;q=0.9", null));
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "X-Time-Zone");

        country.set("US");
        bind(envRequest("GET", "zh-CN,zh;q=0.9", "Asia/Shanghai"));
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "country");
    }

    @Test void missingValueAtLoginMustStayMissing() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("web", List.of("Accept-Language", "X-Time-Zone")));
        JwtSecurityManager manager = manager(properties);
        bind(envRequest("POST", null, "Asia/Shanghai"));
        String token = manager.login(new UserIdLogin("u1", "web")).token();
        bind(envRequest("GET", null, "Asia/Shanghai"));
        assertThat(manager.resolveSession(token)).isNotNull();
        bind(envRequest("GET", "zh-CN", "Asia/Shanghai"));
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "Accept-Language");
    }

    @Test void eachDeviceHasItsOwnItems() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("Android", List.of("X-Time-Zone"), "web", List.of()));
        JwtSecurityManager manager = new JwtSecurityManager(users(), new DefaultJwtTokenCodec(properties), properties,
                registry(), JwtSecurityManager.Extensions.NONE);

        bind(envRequest("POST", "zh-CN", "Asia/Shanghai"));
        String androidToken = manager.login(new UserIdLogin("u1", "android")).token();
        String webToken = manager.login(new UserIdLogin("u1", "web")).token();
        bind(envRequest("GET", "en-US", "Asia/Shanghai"));
        assertThat(manager.resolveSession(androidToken)).as("安卓没列语言").isNotNull();
        bind(envRequest("GET", "zh-CN", "Europe/London"));
        assertRejected(() -> manager.resolveSession(androidToken), Reason.ENVIRONMENT_CHANGED, "X-Time-Zone");
        assertThat(manager.resolveSession(webToken)).as("web 列表为空，不检测").isNotNull();
    }

    @Test void customHeaderValuesAreStoredAsHash() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("android", List.of("X-Device-Model")));
        JwtSecurityManager manager = manager(properties);
        MockHttpServletRequest login = request("POST");
        login.addHeader("X-Device-Model", "Pixel 9");
        bind(login);
        String token = manager.login(new UserIdLogin("u1", "android")).token();
        assertThat(new DefaultJwtTokenCodec(properties).parse(token).bindings())
                .as("原值只保存哈希").containsOnlyKeys("env.h.x-device-model").doesNotContainValue("Pixel 9");

        MockHttpServletRequest same = request("GET");
        same.addHeader("x-device-model", "Pixel 9");
        bind(same);
        assertThat(manager.resolveSession(token)).isNotNull();

        MockHttpServletRequest changed = request("GET");
        changed.addHeader("X-Device-Model", "Pixel 8");
        bind(changed);
        assertRejected(() -> manager.resolveSession(token), Reason.ENVIRONMENT_CHANGED, "X-Device-Model");
    }

    @Test void countryBindingWithoutResolverFailsFast() {
        JwtProperties properties = properties();
        properties.setEnvCheck(Map.of("android", List.of("Country")));
        assertThat(properties.anyCountryCheck()).isTrue();
        assertThatThrownBy(() -> new JwtSecurityManager(users(), new DefaultJwtTokenCodec(properties), properties, registry()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("CountryResolver");
    }

    @Test void tokenWithoutBindingIsRejectedAfterBindingEnabled() {
        String token = manager(properties()).login(new UserIdLogin("u1", "android")).token();
        JwtProperties strict = properties();
        strict.setEnvCheck(Map.of("android", List.of("X-Time-Zone")));
        bind(envRequest("GET", null, "Asia/Shanghai"));
        assertRejected(() -> manager(strict).resolveSession(token), Reason.ENVIRONMENT_CHANGED, null);
    }

    @Test void headerCountryResolverOnlyTrustsProxies() {
        HeaderCountryResolver resolver = new HeaderCountryResolver("CF-IPCountry", "10.0.0.1"::equals);
        MockHttpServletRequest direct = request("GET");
        direct.setRemoteAddr("203.0.113.9");
        direct.addHeader("CF-IPCountry", "US");
        assertThat(resolver.resolve(null, direct)).isNull();
        MockHttpServletRequest proxied = request("GET");
        proxied.setRemoteAddr("10.0.0.1");
        proxied.addHeader("CF-IPCountry", "US");
        assertThat(resolver.resolve(null, proxied)).isEqualTo("US");
        proxied.addHeader("CF-IPCountry", "CN");
        assertThat(resolver.resolve(null, proxied)).as("重复的头不采信").isNull();
    }

    @Test void customCodecWithoutBindingSupportFailsClearly() {
        JwtProperties properties = properties();
        properties.getRefresh().setEnabled(true);
        DefaultJwtTokenCodec real = new DefaultJwtTokenCodec(properties);
        JwtTokenCodec legacy = new JwtTokenCodec() {
            @Override public String generate(IUserDetails user, String deviceType, String authType) {
                return real.generate(user, deviceType, authType);
            }
            @Override public TokenInfo parse(String token) { return real.parse(token); }
        };
        JwtSecurityManager manager = new JwtSecurityManager(users(), legacy, properties, registry());
        assertThatThrownBy(() -> manager.login(new UserIdLogin("u1", "android")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("bindings");
    }

    // ---------- Cookie + CSRF ----------

    @Test void cookieDeviceGetsHttpOnlyCookiesAndNoTokenInBody() {
        JwtProperties properties = cookieProperties();
        JwtSecurityManager manager = manager(properties);
        MockHttpServletResponse response = bind(request("POST"));
        LoginResult result = manager.login(new UserIdLogin("u1", "web"));
        assertThat(result.token()).isNull();
        assertThat(result.refreshToken()).isNull();
        List<String> cookies = response.getHeaders("Set-Cookie");
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("YL_AT=").contains("HttpOnly", "Secure", "SameSite=Lax"));
        assertThat(cookies).noneSatisfy(c -> assertThat(c).startsWith("YL_RT="));
        assertThat(cookies).anySatisfy(c -> assertThat(c).startsWith("YL_CSRF=").doesNotContain("HttpOnly"));

        String access = cookie(response, "YL_AT");
        String csrf = cookie(response, "YL_CSRF");
        MockHttpServletRequest get = cookieRequest("GET", access);
        bind(get);
        assertThat(manager.resolveSession(access)).isNotNull();

        bind(cookieRequest("POST", access));
        assertRejected(() -> manager.resolveSession(access), Reason.CSRF_INVALID, null);

        MockHttpServletRequest wrong = cookieRequest("POST", access);
        wrong.addHeader("X-CSRF-Token", "forged");
        bind(wrong);
        assertRejected(() -> manager.resolveSession(access), Reason.CSRF_INVALID, null);

        MockHttpServletRequest ok = cookieRequest("POST", access);
        ok.addHeader("X-CSRF-Token", csrf);
        bind(ok);
        assertThat(manager.resolveSession(access)).isNotNull();
    }

    @Test void tokenSourceMustMatchDeviceConfiguration() {
        JwtProperties properties = cookieProperties();
        JwtSecurityManager manager = manager(properties);
        MockHttpServletResponse response = bind(request("POST"));
        manager.login(new UserIdLogin("u1", "web"));
        String webToken = cookie(response, "YL_AT");
        bind(request("POST"));
        String androidToken = manager.login(new UserIdLogin("u1", "android")).token();
        assertThat(androidToken).isNotNull();

        MockHttpServletRequest header = request("GET");
        header.setAttribute(JwtLoginInterceptor.TOKEN_SOURCE_ATTRIBUTE, JwtLoginInterceptor.SOURCE_HEADER);
        bind(header);
        assertRejected(() -> manager.resolveSession(webToken), Reason.TOKEN_SOURCE_MISMATCH, null);
        assertThat(manager.resolveSession(androidToken)).isNotNull();

        bind(cookieRequest("GET", androidToken));
        assertRejected(() -> manager.resolveSession(androidToken), Reason.TOKEN_SOURCE_MISMATCH, null);
    }

    @Test void interceptorPrefersHeaderThenCookie() {
        JwtProperties properties = cookieProperties();
        JwtLoginInterceptor interceptor = new JwtLoginInterceptor(() -> null,
                new com.yulinlin.data.security.SecurityAuthProperties(), properties);
        MockHttpServletRequest both = request("GET");
        both.addHeader("Authorization", "Bearer from-header");
        both.setCookies(new Cookie("YL_AT", "from-cookie"));
        assertThat(interceptor.resolveToken(both)).isEqualTo("from-header");
        assertThat(both.getAttribute(JwtLoginInterceptor.TOKEN_SOURCE_ATTRIBUTE)).isEqualTo("header");
        MockHttpServletRequest cookieOnly = request("GET");
        cookieOnly.setCookies(new Cookie("YL_AT", "from-cookie"));
        assertThat(interceptor.resolveToken(cookieOnly)).isEqualTo("from-cookie");
        assertThat(cookieOnly.getAttribute(JwtLoginInterceptor.TOKEN_SOURCE_ATTRIBUTE)).isEqualTo("cookie");
        MockHttpServletRequest conflicting = request("GET");
        conflicting.setCookies(new Cookie("YL_AT", "a"), new Cookie("YL_AT", "b"));
        assertThatThrownBy(() -> interceptor.resolveToken(conflicting))
                .isInstanceOf(com.yulinlin.data.security.auth.LoginException.class);
    }

    // ---------- refresh 轮换 ----------

    @Test void refreshRotatesAndShortensAccessToken() {
        JwtProperties properties = refreshProperties();
        JwtSecurityManager manager = manager(properties);
        bind(request("POST"));
        LoginResult first = manager.login(new UserIdLogin("u1", "android"));
        assertThat(first.refreshToken()).isNotNull();
        assertThat(java.time.Duration.between(java.time.Instant.now(), first.expiresAt()))
                .isLessThanOrEqualTo(java.time.Duration.ofMinutes(15));

        LoginResult second = manager.renew(first.refreshToken());
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        bind(request("GET"));
        assertThat(manager.resolveSession(second.token())).isNotNull();
        assertThat(manager.resolveSession(first.token())).as("旧 access token 在到期前仍有效").isNotNull();
    }

    @Test void reusingOldRefreshTokenRevokesWholeDevice() {
        JwtSecurityManager manager = manager(refreshProperties());
        bind(request("POST"));
        LoginResult first = manager.login(new UserIdLogin("u1", "android"));
        LoginResult other = manager.login(new UserIdLogin("u1", "android"));
        LoginResult second = manager.renew(first.refreshToken());

        assertRejected(() -> manager.renew(first.refreshToken()), Reason.REFRESH_REUSED, null);
        bind(request("GET"));
        assertRejected(() -> manager.resolveSession(second.token()), Reason.SESSION_REVOKED, null);
        assertRejected(() -> manager.renew(second.refreshToken()), Reason.SESSION_REVOKED, null);
        assertThat(manager.resolveSession(other.token())).as("其他设备的登录不受影响").isNotNull();
    }

    @Test void invalidOrForgedRefreshTokensAreRejected() {
        JwtSecurityManager manager = manager(refreshProperties());
        bind(request("POST"));
        LoginResult first = manager.login(new UserIdLogin("u1", "android"));
        String forged = first.refreshToken().substring(0, 23) + "A".repeat(43);
        assertRejected(() -> manager.renew(forged), Reason.REFRESH_INVALID, null);
        assertRejected(() -> manager.renew("garbage"), Reason.REFRESH_INVALID, null);
        assertThat(manager.renew(first.refreshToken()).token()).as("伪造请求不应作废真实 token").isNotNull();
    }

    @Test void idleTimeoutExpiresRefreshToken() {
        JwtProperties properties = refreshProperties();
        InMemoryRefreshTokenStore store = new InMemoryRefreshTokenStore();
        JwtSecurityManager manager = new JwtSecurityManager(users(), new DefaultJwtTokenCodec(properties), properties,
                registry(), new JwtSecurityManager.Extensions(null, null, store));
        bind(request("POST"));
        LoginResult first = manager.login(new UserIdLogin("u1", "android"));
        String id = first.refreshToken().substring(0, 22);
        RefreshTokenRecord record = store.find(id);
        store.save(new RefreshTokenRecord(id, record.familyId(), record.secretHash(), record.userId(), record.deviceType(),
                record.authType(), record.bindings(), record.familyExpiresAt(),
                java.time.Instant.now().minus(properties.getRefresh().getIdleTimeout()).minusSeconds(1), false),
                java.time.Duration.ofMinutes(1));
        assertRejected(() -> manager.renew(first.refreshToken()), Reason.REFRESH_EXPIRED, null);
    }

    @Test void logoutRevokesDeviceWhenRefreshEnabled() {
        JwtSecurityManager manager = manager(refreshProperties());
        bind(request("POST"));
        LoginResult result = manager.login(new UserIdLogin("u1", "android"));
        SecurityContext.set(new LoginSession(result.token(), result.expiresAt(), result.user(), result.authType()));
        manager.logout();
        assertRejected(() -> manager.resolveSession(result.token()), Reason.SESSION_REVOKED, null);
        assertRejected(() -> manager.renew(result.refreshToken()), Reason.SESSION_REVOKED, null);
    }

    @Test void cookieRefreshNeedsCsrfAndRotatesCookies() {
        JwtProperties properties = cookieProperties();
        properties.getRefresh().setEnabled(true);
        JwtSecurityManager manager = manager(properties);
        MockHttpServletResponse login = bind(request("POST"));
        manager.login(new UserIdLogin("u1", "web"));
        String refresh = cookie(login, "YL_RT");
        String csrf = cookie(login, "YL_CSRF");

        MockHttpServletRequest noCsrf = request("POST");
        noCsrf.setCookies(new Cookie("YL_RT", refresh));
        bind(noCsrf);
        assertRejected(manager::renew, Reason.CSRF_INVALID, null);

        MockHttpServletRequest ok = request("POST");
        ok.setCookies(new Cookie("YL_RT", refresh));
        ok.addHeader("X-CSRF-Token", csrf);
        MockHttpServletResponse renewed = bind(ok);
        LoginResult result = manager.renew();
        assertThat(result.token()).isNull();
        assertThat(renewed.getHeaders("Set-Cookie")).anySatisfy(c -> assertThat(c).startsWith("YL_RT=").contains("HttpOnly"));
        assertThat(cookie(renewed, "YL_RT")).isNotEqualTo(refresh);
        assertThat(cookie(renewed, "YL_CSRF")).isNotEqualTo(csrf);

        MockHttpServletRequest header = request("POST");
        header.addHeader("X-Refresh-Token", cookie(renewed, "YL_RT"));
        bind(header);
        assertRejected(manager::renew, Reason.TOKEN_SOURCE_MISMATCH, null);
    }

    @Test void refreshKeepsEnvironmentBindingAndRevokesOnChange() {
        JwtProperties properties = refreshProperties();
        properties.setEnvCheck(Map.of("android", List.of("country", "X-Time-Zone")));
        JwtSecurityManager manager = manager(properties);
        bind(envRequest("POST", "zh-CN", "Asia/Shanghai"));
        LoginResult first = manager.login(new UserIdLogin("u1", "android"));
        LoginResult second = manager.renew(first.refreshToken());
        assertThat(manager.resolveSession(second.token())).isNotNull();

        country.set("RU");
        assertRejected(() -> manager.renew(second.refreshToken()), Reason.ENVIRONMENT_CHANGED, "country");
        country.set("CN");
        assertRejected(() -> manager.renew(second.refreshToken()), Reason.SESSION_REVOKED, null);
    }

    @Test void propertiesValidation() {
        JwtProperties cookie = properties();
        cookie.getCookie().setEnabled(true);
        assertThatThrownBy(cookie::validate).hasMessageContaining("device-types");
        JwtProperties none = cookieProperties();
        none.getCookie().setSameSite("None");
        none.getCookie().setSecure(false);
        assertThatThrownBy(none::validate).hasMessageContaining("secure");
        JwtProperties refresh = refreshProperties();
        refresh.getRefresh().setAccessTtl(java.time.Duration.ofDays(8));
        assertThatThrownBy(refresh::validate).isInstanceOf(IllegalArgumentException.class);
        JwtProperties duplicate = properties();
        duplicate.setEnvCheck(Map.of("android", List.of("X-A", "x-a")));
        assertThatThrownBy(duplicate::validate).hasMessageContaining("重复");
        JwtProperties badName = properties();
        badName.setEnvCheck(Map.of("android", List.of("X A")));
        assertThatThrownBy(badName::validate).isInstanceOf(IllegalArgumentException.class);
    }

    // ---------- helpers ----------

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, Reason reason, String detail) {
        assertThatThrownBy(call).isInstanceOfSatisfying(TokenRejectedException.class, error -> {
            assertThat(error.reason()).isEqualTo(reason);
            if (detail != null) assertThat(error.detail()).isEqualTo(detail);
        });
    }

    private static JwtProperties properties() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        return properties;
    }

    private static JwtProperties cookieProperties() {
        JwtProperties properties = properties();
        properties.getCookie().setEnabled(true);
        properties.getCookie().setDeviceTypes(List.of("web"));
        return properties;
    }

    private static JwtProperties refreshProperties() {
        JwtProperties properties = properties();
        properties.getRefresh().setEnabled(true);
        return properties;
    }

    private JwtSecurityManager manager(JwtProperties properties) {
        return new JwtSecurityManager(users(), new DefaultJwtTokenCodec(properties), properties, registry(),
                new JwtSecurityManager.Extensions((ip, request) -> country.get(), null, null));
    }

    private static LoginAuthenticatorRegistry registry() { return new LoginAuthenticatorRegistry(List.of(), users()); }

    private static UserStore users() {
        return id -> new IUserDetails() {
            @Override public String getUserId() { return id; }
            @Override public String getUsername() { return id; }
            @Override public Set<String> getRoles() { return Set.of(); }
            @Override public Set<String> getPermissions() { return Set.of(); }
            @Override public Object getAttribute(String name) { return null; }
        };
    }

    private static MockHttpServletRequest request(String method) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api");
        request.setRemoteAddr("198.51.100.7");
        return request;
    }

    private static MockHttpServletRequest envRequest(String method, String language, String timeZone) {
        MockHttpServletRequest request = request(method);
        if (language != null) request.addHeader("Accept-Language", language);
        if (timeZone != null) request.addHeader("X-Time-Zone", timeZone);
        return request;
    }

    private static MockHttpServletRequest cookieRequest(String method, String access) {
        MockHttpServletRequest request = request(method);
        request.setCookies(new Cookie("YL_AT", access));
        request.setAttribute(JwtLoginInterceptor.TOKEN_SOURCE_ATTRIBUTE, JwtLoginInterceptor.SOURCE_COOKIE);
        return request;
    }

    private static MockHttpServletResponse bind(MockHttpServletRequest request) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        return response;
    }

    private static String cookie(MockHttpServletResponse response, String name) {
        return response.getHeaders("Set-Cookie").stream().filter(c -> c.startsWith(name + "="))
                .map(c -> c.substring(name.length() + 1, c.indexOf(';'))).reduce((a, b) -> b).orElseThrow();
    }
}
