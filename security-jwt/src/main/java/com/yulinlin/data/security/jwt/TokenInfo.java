package com.yulinlin.data.security.jwt;

import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;

import com.yulinlin.data.security.auth.LoginAuthenticatorRegistry;

/**
 * 经过验证的 Token 登录信息；不包含用户资料。tokenId 是每次登录的唯一标识。
 * authType 必须来自已验证的认证器名称；不兼容缺少 authType/deviceType 的旧 Token。
 * bindings 是框架签入的绑定声明（环境、CSRF、refresh 会话等），未开启相关功能时为空。
 */
public record TokenInfo(String userId, String deviceType, String authType, String tokenId, Instant issuedAt,
                        Instant expiresAt, Map<String, String> bindings) {
    /** 单个绑定值的最大长度，防止超大声明。 */
    static final int MAX_BINDING_LENGTH = 256;

    public TokenInfo {
        if (tokenId == null || tokenId.isBlank()) throw new IllegalArgumentException("tokenId 不能为空");
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("userId 不能为空");
        if (deviceType == null || deviceType.isBlank()) throw new IllegalArgumentException("deviceType 不能为空");
        LoginAuthenticatorRegistry.requireName(authType);
        if (issuedAt == null || expiresAt == null || !expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("Token 签发时间和过期时间不能为空，且过期时间必须晚于签发时间");
        }
        bindings = copyBindings(bindings);
    }

    /** 不带绑定声明的 Token，兼容只返回六个字段的自定义 Codec。 */
    public TokenInfo(String userId, String deviceType, String authType, String tokenId, Instant issuedAt, Instant expiresAt) {
        this(userId, deviceType, authType, tokenId, issuedAt, expiresAt, Map.of());
    }

    public boolean validAt(Instant now) {
        return !issuedAt.isAfter(now) && expiresAt.isAfter(now);
    }

    static Map<String, String> copyBindings(Map<String, String> bindings) {
        if (bindings == null || bindings.isEmpty()) return Map.of();
        if (bindings.size() > 32) throw new IllegalArgumentException("Token 绑定声明过多");
        Map<String, String> sorted = new TreeMap<>();
        bindings.forEach((key, value) -> {
            if (key == null || key.isBlank() || key.length() > 64) throw new IllegalArgumentException("Token 绑定声明名称无效");
            if (value == null || value.length() > MAX_BINDING_LENGTH) throw new IllegalArgumentException("Token 绑定声明值无效");
            sorted.put(key, value);
        });
        return java.util.Collections.unmodifiableMap(sorted);
    }

    @Override public String toString() { return "TokenInfo[expiresAt=" + expiresAt + "]"; }
}
