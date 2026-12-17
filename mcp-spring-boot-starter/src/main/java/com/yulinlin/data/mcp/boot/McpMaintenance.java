package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 每小时清理过期幂等记录（审计写日志，不由框架清理）。自带线程，不开启应用的全局调度。 */
public class McpMaintenance implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(McpMaintenance.class);
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("mcp-maintenance").factory());
    private final IdempotencyStore idempotency;
    private final Clock clock;
    private boolean started;

    /** idempotency 为 null 时不做任何事（应用没有提供幂等存储）。 */
    public McpMaintenance(IdempotencyStore idempotency, Clock clock) {
        this.idempotency = idempotency;
        this.clock = clock;
    }

    public synchronized void start() {
        if (started || idempotency == null) return;
        started = true;
        executor.scheduleWithFixedDelay(this::cleanOnce, 60, 3600, TimeUnit.SECONDS);
    }

    void cleanOnce() {
        if (idempotency == null) return;
        try { idempotency.deleteExpired(clock.millis()); }
        catch (RuntimeException e) { log.warn("MCP 幂等记录清理失败", e); }
    }

    @Override public void close() { executor.shutdownNow(); }
}
