package com.yulinlin.data.mcp.api.store;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.List;

/** 令牌存储 SPI，实现必须按 applicationId 隔离。默认实现见 mcp-store-orm。 */
@McpSpi
public interface TokenStore {
    default void initialize() { }

    McpToken findById(String id);

    McpToken findByKeyId(String keyId);

    List<McpToken> list(McpTokenQuery query);

    long count(McpTokenQuery query);

    /** updatedAt &gt;= since 的令牌（按 updatedAt 升序，最多 limit 条），用于缓存增量加载。 */
    List<McpToken> listUpdatedSince(long since, int limit);

    long countUnrevoked(String ownerId);

    /** keyId 冲突时抛异常。 */
    void insert(McpToken token);

    /** 乐观锁：仅当库中 version 等于 expectedVersion 时写入全部可变字段（含新 version），不覆盖 lastUsedAt / lastUsedIp。 */
    boolean update(McpToken token, long expectedVersion);

    /** 只更新使用信息：单调递增且每分钟最多一次；不改 version、不改 updatedAt。 */
    void markUsed(String id, long usedAt, String ip);

    void delete(String id);
}
