package com.yulinlin.data.security.jwt;

import java.time.Duration;

/**
 * refresh token 的服务端存储。默认单机内存；多实例部署必须使用共享存储（内置 Redis 实现，
 * 或注册自定义 Bean），否则在 A 实例签发的 refresh token 到 B 实例会被视为无效。实现必须线程安全。
 */
public interface RefreshTokenStore {
    /** 保存新签发的记录；ttl 到期后可自动删除。 */
    void save(RefreshTokenRecord record, Duration ttl);

    /** 不存在或已过期返回 null。 */
    RefreshTokenRecord find(String id);

    /**
     * 原子地把未使用的记录标记为已使用。只有一个并发调用能返回 true；
     * 记录已被使用或不存在时返回 false，调用方据此判定重放。
     */
    boolean consume(String id);

    /** 撤销一次登录（一个设备）的全部 Token：之后该 family 的 refresh token 和 access token 都无效。 */
    void revokeFamily(String familyId, Duration ttl);

    boolean isFamilyRevoked(String familyId);
}
