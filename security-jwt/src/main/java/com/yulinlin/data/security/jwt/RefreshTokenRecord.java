package com.yulinlin.data.security.jwt;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * 服务端保存的一枚 refresh token。familyId 标识一次登录（一个设备），轮换出的新 token 共用同一个 familyId。
 * 只保存 secret 的哈希，不保存原值；bindings 为签发时的环境、CSRF 等绑定，轮换时据此比对。
 *
 * @param familyExpiresAt 本次登录的最长有效期，轮换不会延长
 * @param lastUsedAt      签发或上次轮换的时间，闲置超时从这里算
 * @param consumed        是否已被使用；已使用的再次出现即判定泄露
 */
public record RefreshTokenRecord(String id, String familyId, String secretHash, String userId, String deviceType,
                                 String authType, Map<String, String> bindings, Instant familyExpiresAt,
                                 Instant lastUsedAt, boolean consumed) {
    public RefreshTokenRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(familyId, "familyId");
        Objects.requireNonNull(secretHash, "secretHash");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(deviceType, "deviceType");
        Objects.requireNonNull(authType, "authType");
        Objects.requireNonNull(familyExpiresAt, "familyExpiresAt");
        Objects.requireNonNull(lastUsedAt, "lastUsedAt");
        bindings = TokenInfo.copyBindings(bindings);
    }

    public RefreshTokenRecord markConsumed() {
        return new RefreshTokenRecord(id, familyId, secretHash, userId, deviceType, authType, bindings,
                familyExpiresAt, lastUsedAt, true);
    }

    /** 最长有效期和闲置时间两者先到者。 */
    public Instant expiresAt(Duration idleTimeout) {
        Instant idle = lastUsedAt.plus(idleTimeout);
        return idle.isBefore(familyExpiresAt) ? idle : familyExpiresAt;
    }

    @Override public String toString() { return "RefreshTokenRecord[familyExpiresAt=" + familyExpiresAt + "]"; }
}
