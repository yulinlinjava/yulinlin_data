package com.yulinlin.data.mcp.api.contract;

import com.yulinlin.data.mcp.api.audit.AuditRecord;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.audit.AuditState;
import com.yulinlin.data.mcp.api.store.McpIds;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AuditSink} 契约。实现提供 {@link #sink()} 和 {@link #recorded()}（已写出的事件，按写出顺序）；
 * 异步实现在 {@link #flush()} 中等待写出完成。
 */
public abstract class AuditSinkContract {
    protected abstract AuditSink sink();

    /** 已写出的审计事件（STARTED 与结束状态各算一条）。 */
    protected abstract List<AuditRecord> recorded();

    protected void flush() { }

    protected static AuditRecord started(String tool, Map<String, String> target) {
        return AuditRecord.started(McpIds.newId(), "app", "cred", "admin", tool, target, 1000, "i1", "r1");
    }

    @Test void writeToolEmitsStartedThenFinishedWithAllFields() {
        var sink = sink();
        var started = started("note", Map.of("id", "1", "名称", "含\"引号\"\n换行"));
        sink.begin(started);
        var finished = started.finish(false, "OUTCOME_UNKNOWN", 1500);
        sink.finish(finished, true);
        flush();
        var events = recorded().stream().filter(r -> r.id().equals(started.id())).toList();
        assertEquals(List.of(AuditState.STARTED, AuditState.FAILED), events.stream().map(AuditRecord::state).toList());
        assertEquals(started, events.get(0));
        assertEquals(finished, events.get(1));
        assertEquals(500, events.get(1).durationMs());
    }

    @Test void readOnlyToolEmitsOnlyFinished() {
        var sink = sink();
        var finished = started("echo", Map.of()).finish(true, null, 1010);
        sink.finish(finished, false);
        flush();
        assertEquals(List.of(finished), recorded().stream().filter(r -> r.id().equals(finished.id())).toList());
    }

    @Test void concurrentFinishesAreAllRecordedWithoutErrors() throws Exception {
        var sink = sink();
        var ids = ConcurrentHashMap.<String>newKeySet();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (int i = 0; i < 50; i++) futures.add(pool.submit(() -> {
                var record = started("echo", Map.of()).finish(true, null, 1001);
                ids.add(record.id());
                sink.finish(record, false);
                return null;
            }));
            for (var f : futures) f.get(10, TimeUnit.SECONDS);
        }
        flush();
        var seen = recorded().stream().map(AuditRecord::id).filter(ids::contains).distinct().count();
        assertEquals(50, seen);
    }
}
