package com.yulinlin.data.security.auth;

import java.time.Instant;

/**
 * 登录接口响应；不返回签名密钥或密码。expiresAt 为 null 表示不声明到期时间，由底层决定有效性。
 * refreshToken / refreshExpiresAt 只在实现支持 refresh 轮换且未改用 Cookie 下发时有值。
 * Token 改由 HttpOnly Cookie 下发时 token 为 null，避免前端脚本读到。
 */
public record LoginResult(String token, Instant expiresAt, IUserDetails user, String authType,
                          String refreshToken, Instant refreshExpiresAt) {
    public LoginResult(String token, Instant expiresAt, IUserDetails user, String authType) {
        this(token, expiresAt, user, authType, null, null);
    }

    public static LoginResult of(LoginSession session) {
        return new LoginResult(session.token(), session.expiresAt(), session.user(), session.authType());
    }

    @Override public String toString() { return "LoginResult[expiresAt=" + expiresAt + ", refreshExpiresAt=" + refreshExpiresAt + "]"; }
}
