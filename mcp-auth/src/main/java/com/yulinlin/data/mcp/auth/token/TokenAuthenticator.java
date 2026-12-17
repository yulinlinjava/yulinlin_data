package com.yulinlin.data.mcp.auth.token;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.security.Credential;
import com.yulinlin.data.mcp.api.security.McpAuthenticator;
import com.yulinlin.data.mcp.api.store.McpToken;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import com.yulinlin.data.mcp.auth.scope.McpScope;
import java.time.Clock;
import java.util.Objects;

/**
 * 默认认证器：{@code Authorization: Bearer ylmcp_{keyId}_{secret}}。
 * 按 keyId 查内存缓存 → SHA-256(secret) 常量时间比较（含轮换宽限期内的旧密钥）→ 状态、过期、IP 白名单。
 * 最近使用时间异步写入；限流由请求链的 RateLimit 拦截器按凭证 rateLimit 执行。
 */
public class TokenAuthenticator implements McpAuthenticator {
    public static final String TYPE = "token";
    private final McpTokenService tokens;
    private final Clock clock;

    public TokenAuthenticator(McpTokenService tokens) { this(tokens, Clock.systemUTC()); }

    public TokenAuthenticator(McpTokenService tokens, Clock clock) {
        this.tokens = Objects.requireNonNull(tokens);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override public String type() { return TYPE; }

    @Override
    public Credential authenticate(McpRequest request) {
        var headers = request.headers("Authorization");
        if (headers.isEmpty()) return null;
        if (headers.size() != 1) throw McpException.unauthorized();
        String header = headers.getFirst();
        if (!header.regionMatches(true, 0, "Bearer ", 0, 7)) return null;
        var parsed = McpTokenCodec.parse(header.substring(7).strip());
        if (parsed == null) return null; // 不是本格式，交给其他认证器
        long now = clock.millis();
        var token = tokens.findByKeyId(parsed.keyId());
        if (token == null || !matches(token, McpTokenCodec.hash(parsed.secret()), now) || !token.usable(now))
            throw McpException.unauthorized();
        String ip = request.remoteAddress();
        if (!McpIpRules.allows(token.allowedIps(), ip)) throw McpException.forbidden("当前来源 IP 不允许使用此令牌");
        tokens.touchAsync(token, ip);
        return credential(token);
    }

    @Override
    public Credential refresh(Credential credential) {
        var token = tokens.findById(credential.id());
        if (token == null || !token.usable(clock.millis())) return null;
        return credential(token);
    }

    /** 当前密钥，或轮换宽限期内的旧密钥。 */
    static boolean matches(McpToken token, String secretHash, long now) {
        if (McpTokenCodec.sameHash(token.tokenHash(), secretHash)) return true;
        return token.previousExpiresAt() > now && McpTokenCodec.sameHash(token.previousHash(), secretHash);
    }

    public static Credential credential(McpToken token) {
        return new Credential(TYPE, token.id(), token.name(), token.ownerId(), McpScope.parse(token.scope()), token.attributes(), token.rateLimit());
    }
}
