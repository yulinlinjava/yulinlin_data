package com.yulinlin.data.mcp.api.cluster;

import com.yulinlin.data.mcp.api.McpSpi;

import java.time.Duration;

/** 任务租约：保证同一任务同一时间只在一个实例上执行（第三、四阶段使用）。 */
@McpSpi(McpSpi.Stability.EXPERIMENTAL)
public interface TaskLease {
    /** 获取或续约；已被其他 owner 持有且未过期时返回 false。 */
    boolean acquire(String taskId, String owner, Duration ttl);

    void release(String taskId, String owner);
}
