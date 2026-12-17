package com.yulinlin.data.mcp.api.store;

import com.yulinlin.data.mcp.api.McpSpi;

/** 幂等记录存储（yulinlin_mcp_idempotency），写工具的 requestId 使用（例如 data.execute）。 */
@McpSpi(McpSpi.Stability.EXPERIMENTAL)
public interface IdempotencyStore {
    default void initialize() { }

    IdempotencyRecord find(String key);

    /** 原子占用；key 已存在返回 false。 */
    boolean claim(IdempotencyRecord record);

    void complete(String key, String result);

    /** 释放尚未完成（result 为 null）的占用，供执行失败且确定没有提交时重试；已完成的记录不受影响。返回是否删除了记录。 */
    boolean release(String key);

    long deleteExpired(long now);
}
