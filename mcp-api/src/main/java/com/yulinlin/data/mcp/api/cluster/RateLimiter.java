package com.yulinlin.data.mcp.api.cluster;

import com.yulinlin.data.mcp.api.McpSpi;

/** 限流 SPI。默认本地固定窗口；多实例时由 mcp-cluster-redis 提供分布式实现。 */
@FunctionalInterface
@McpSpi
public interface RateLimiter {
    /**
     * @param key              限流对象，例如 {@code credential:<id>}
     * @param permitsPerMinute 每分钟上限，大于 0
     */
    Decision acquire(String key, int permitsPerMinute);

    record Decision(boolean allowed, long retryAfterMs) {
        public static final Decision ALLOWED = new Decision(true, 0);
    }
}
