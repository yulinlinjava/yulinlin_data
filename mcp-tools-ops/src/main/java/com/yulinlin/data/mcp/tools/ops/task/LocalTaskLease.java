package com.yulinlin.data.mcp.tools.ops.task;

import com.yulinlin.data.mcp.api.cluster.TaskLease;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 单实例租约（内存）。多实例共享任务时由集群模块提供分布式实现（mcp-cluster-redis，第四阶段）。 */
public class LocalTaskLease implements TaskLease {
    private record Held(String owner, long expiresAt) { }

    private final ConcurrentMap<String, Held> leases = new ConcurrentHashMap<>();
    private final Clock clock;

    public LocalTaskLease() { this(Clock.systemUTC()); }

    public LocalTaskLease(Clock clock) { this.clock = clock; }

    @Override
    public boolean acquire(String taskId, String owner, Duration ttl) {
        long now = clock.millis(), expires = now + ttl.toMillis();
        var result = leases.compute(taskId, (id, held) ->
                held == null || held.owner().equals(owner) || held.expiresAt() <= now ? new Held(owner, expires) : held);
        return result.owner().equals(owner) && result.expiresAt() == expires;
    }

    @Override
    public void release(String taskId, String owner) { leases.computeIfPresent(taskId, (id, held) -> held.owner().equals(owner) ? null : held); }
}
