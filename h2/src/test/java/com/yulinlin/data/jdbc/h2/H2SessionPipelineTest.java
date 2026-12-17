package com.yulinlin.data.jdbc.h2;

import com.yulinlin.data.cache.QueryCacheProperties;
import com.yulinlin.data.cache.caffeine.CaffeineCacheProperties;
import com.yulinlin.data.cache.caffeine.CaffeineQueryCache;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.cache.CacheMissException;
import com.yulinlin.data.core.cache.CacheMode;
import com.yulinlin.data.core.coder.IDataBuffer;
import com.yulinlin.data.core.exception.NoticeException;
import com.yulinlin.data.core.filter.IFilterManager;
import com.yulinlin.data.core.loadbalan.RandomLoadBalance;
import com.yulinlin.data.core.parse.ParseResult;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.queue.WriteQueueManager;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionExecution;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.factory.WrapperFactoryImpl;
import com.yulinlin.data.core.wrapper.impl.*;
import com.yulinlin.data.jdbc.h2.coder.H2CoderManager;
import com.yulinlin.data.core.session.DataProperties;
import lombok.Data;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 端到端覆盖从 AbstractSession / RouteSession 拆出的三段执行管线：
 * QueryCacheSupport（缓存模式、事务内绕过、回源计数）、RouteWriteExecutor（独立写、事务写、重放、延迟写的边界）
 * 和 SessionExecutionReporter（执行结果上报、观察方异常隔离）。用真实 H2 和 Caffeine，回源次数判断是否命中。
 */
@ResourceLock("SessionUtil.route")
class H2SessionPipelineTest {

    @Data @JoinTable("pipeline_items")
    public static class Item {
        @JoinMeta(primaryKey = true)
        private Integer id;
        private String name;
        private Integer qty;
        public Item() { }
        Item(Integer id, String name, Integer qty) { this.id = id; this.name = name; this.qty = qty; }
    }

    static final class PipelineSession extends H2Session {
        final AtomicInteger selects = new AtomicInteger();
        final List<SessionExecution> printed = new CopyOnWriteArrayList<>();
        volatile boolean failPrint;
        PipelineSession(JdbcDataSource source) { super(source); }
        @Override protected List<IDataBuffer> executeSelect(ParseResult request) {
            selects.incrementAndGet();
            return super.executeSelect(request);
        }
        @Override protected void printExecution(SessionExecution execution) {
            printed.add(execution);
            if (failPrint) throw new IllegalStateException("log backend down");
        }
    }

    RouteSession previous;
    RouteSession route;
    PipelineSession session;
    CaffeineQueryCache cache;
    Connection anchor;
    final List<String> writes = new CopyOnWriteArrayList<>();

    @BeforeEach void open() throws Exception {
        previous = SessionUtil.route();
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:pipeline_" + UUID.randomUUID());
        anchor = source.getConnection();
        try (var s = anchor.createStatement()) {
            s.execute("CREATE TABLE \"pipeline_items\" (\"id\" INTEGER PRIMARY KEY, \"name\" VARCHAR(50), \"qty\" INTEGER)");
            s.execute("INSERT INTO \"pipeline_items\" VALUES (1, 'apple', 10), (2, 'pear', 20)");
        }
        session = new PipelineSession(source);
        session.setGroup("h2");
        session.setCoderManager(new H2CoderManager());
        session.setProxyService(EntityProxyService.newInstance());
        route = RouteSession.builder().proxyService(EntityProxyService.newInstance()).filterManager(new IFilterManager() {
            @Override public ExecuteRequest<?> beforeWrite(String group, ExecuteRequest<?> request) {
                writes.add("before:" + request.getRequestType());
                return request;
            }
            @Override public void afterWrite(String group, ExecuteRequest<?> request, int affectedRows) {
                writes.add("after:" + request.getRequestType() + ":" + affectedRows);
            }
        }).build();
        route.setLoadBalance(new RandomLoadBalance());
        route.registerSession(session);
        route.setWrapperFactory(WrapperFactoryImpl.newInstance(InsertWrapper.class, UpdateWrapper.class,
                DeleteWrapper.class, SelectWrapper.class, GroupWrapper.class));
        cache = new CaffeineQueryCache(new QueryCacheProperties(), new CaffeineCacheProperties());
        session.setQueryCache(cache);
        route.setQueryCache(cache);
        route.setClearOnWrite(true);
        new SessionUtil(route);
    }

    @AfterEach void close() throws Exception {
        try { if (route.isOpenTransaction()) route.rollbackTransaction(); }
        finally {
            new SessionUtil(previous);
            session.getThreadPoolExecutor().shutdownNow();
            anchor.close();
        }
    }

    List<Item> byName(String name, CacheMode mode) {
        return ModelSelectWrapper.newInstance(Item.class).eq("name", name).cache(mode).selectList();
    }

    int selects(Runnable action) {
        int before = session.selects.get();
        action.run();
        return session.selects.get() - before;
    }

    void sql(String statement) throws Exception {
        try (var s = anchor.createStatement()) { s.execute(statement); }
    }

    // ---------- QueryCacheSupport ----------

    @Test void cacheOnlyMissFailsWithoutTouchingTheDatabase() {
        assertEquals(0, selects(() -> assertThrows(CacheMissException.class, () -> byName("apple", CacheMode.CACHE_ONLY))));
        byName("apple", CacheMode.READ_THROUGH);
        assertEquals(0, selects(() -> assertEquals(10, byName("apple", CacheMode.CACHE_ONLY).getFirst().getQty())));
    }

    @Test void refreshAlwaysReadsTheSourceAndReplacesTheCachedValue() throws Exception {
        assertEquals(1, selects(() -> byName("apple", CacheMode.READ_THROUGH)));
        sql("UPDATE \"pipeline_items\" SET \"qty\" = 11 WHERE \"id\" = 1");
        assertEquals(0, selects(() -> assertEquals(10, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty())),
                "外部直接改库不经过 ORM，缓存仍是旧值");
        assertEquals(1, selects(() -> assertEquals(11, byName("apple", CacheMode.REFRESH).getFirst().getQty())));
        assertEquals(0, selects(() -> assertEquals(11, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty())));
    }

    @Test void queriesInsideTransactionBypassTheGlobalCache() {
        byName("apple", CacheMode.READ_THROUGH);
        route.transaction(() -> {
            assertEquals(1, selects(() -> byName("apple", CacheMode.READ_THROUGH)), "事务内不读全局缓存");
            assertThrows(CacheMissException.class, () -> byName("apple", CacheMode.CACHE_ONLY));
            return null;
        });
        assertEquals(0, selects(() -> byName("apple", CacheMode.READ_THROUGH)), "事务结束后照常命中");
    }

    @Test void noneModeNeverStoresOrReads() {
        assertEquals(1, selects(() -> byName("apple", CacheMode.NONE)));
        assertEquals(1, selects(() -> byName("apple", CacheMode.NONE)));
        assertThrows(CacheMissException.class, () -> byName("apple", CacheMode.CACHE_ONLY), "NONE 不写缓存");
    }

    @Test void withoutProviderCacheOnlyFailsAndOtherModesQueryTheSource() {
        session.setQueryCache(null);
        route.setQueryCache(null);
        assertThrows(CacheMissException.class, () -> byName("apple", CacheMode.CACHE_ONLY));
        assertEquals(1, selects(() -> byName("apple", CacheMode.READ_THROUGH)));
        assertEquals(1, selects(() -> byName("apple", CacheMode.READ_THROUGH)));
    }

    @Test void countResultsAreCachedSeparatelyFromRowLists() {
        int first = ModelSelectWrapper.newInstance(Item.class).cache().count();
        assertEquals(2, first);
        assertEquals(0, selects(() -> assertEquals(2, ModelSelectWrapper.newInstance(Item.class).cache().count())));
        ModelInsertWrapper.newInstance(new Item(3, "plum", 30)).execute();
        assertEquals(3, ModelSelectWrapper.newInstance(Item.class).cache().count(), "写入后失效计数缓存");
    }

    // ---------- RouteWriteExecutor ----------

    @Test void independentWriteRunsInItsOwnTransactionAndInvalidatesAfterCommit() {
        byName("apple", CacheMode.READ_THROUGH);
        assertEquals(1, ModelUpdateWrapper.newInstance(Item.class).field("qty", 12).eq("id", 1).execute());
        assertFalse(route.isOpenTransaction());
        assertFalse(session.isOpenTransaction());
        assertEquals(List.of("before:update", "after:update:1"), writes);
        assertEquals(1, selects(() -> assertEquals(12, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty())));
    }

    @Test void writeInsideTransactionInvalidatesOnlyAfterCommit() {
        byName("apple", CacheMode.READ_THROUGH);
        route.transaction(() -> {
            ModelUpdateWrapper.newInstance(Item.class).field("qty", 13).eq("id", 1).execute();
            assertEquals(13, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty(), "事务内读到自己的写入");
            return null;
        });
        assertEquals(1, selects(() -> assertEquals(13, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty())));
    }

    @Test void rolledBackWriteLeavesDataUnchanged() {
        byName("apple", CacheMode.READ_THROUGH);
        assertThrows(IllegalStateException.class, () -> route.transaction(() -> {
            ModelUpdateWrapper.newInstance(Item.class).field("qty", 99).eq("id", 1).execute();
            throw new IllegalStateException("rollback");
        }));
        assertEquals(10, byName("apple", CacheMode.REFRESH).getFirst().getQty());
        assertEquals(List.of("before:update", "after:update:1"), writes, "已执行的写入仍通知 afterWrite");
    }

    @Test void failedWriteSkipsAfterWriteAndKeepsTransactionUsable() {
        assertThrows(RuntimeException.class, () -> ModelInsertWrapper.newInstance(new Item(1, "dup", 0)).execute());
        assertEquals(List.of("before:insert"), writes);
        assertFalse(route.isOpenTransaction());
        assertEquals(1, ModelInsertWrapper.newInstance(new Item(5, "kiwi", 5)).execute());
    }

    @Test void replayWriteSkipsFiltersButStillWritesAndInvalidates() {
        byName("apple", CacheMode.READ_THROUGH);
        var request = ModelUpdateWrapper.newInstance(Item.class).field("qty", 14).eq("id", 1).getRequest();
        assertEquals(1, route.replayWrite("h2", request));
        assertTrue(writes.isEmpty(), "重放不执行 before/after");
        assertEquals(1, selects(() -> assertEquals(14, byName("apple", CacheMode.READ_THROUGH).getFirst().getQty())));
        assertThrows(IllegalArgumentException.class, () -> route.replayWrite(" ", request));
        assertThrows(IllegalArgumentException.class, () -> route.replayWrite("h2",
                ModelUpdateWrapper.newInstance(Item.class).field("qty", 1).eq("id", 1).queue().getRequest()),
                "延迟队列请求不能重放");
    }

    @Test void queuedWriteIsRejectedInsideTransactionAndFlushedOutsideIt() {
        var properties = new DataProperties.QueueProperties();
        properties.setFlushInterval(Duration.ofHours(1));
        try (var queue = new WriteQueueManager(properties)) {
            route.setWriteQueueManager(queue);
            assertThrows(NoticeException.class, () -> route.transaction(() ->
                    ModelUpdateWrapper.newInstance(Item.class).field("qty", 1).eq("id", 1).queue().execute()));
            byName("pear", CacheMode.READ_THROUGH);
            assertEquals(0, ModelUpdateWrapper.newInstance(Item.class).field("qty", 21).eq("id", 2).queue().execute());
            assertEquals(1, queue.pending());
            assertEquals(20, byName("pear", CacheMode.REFRESH).getFirst().getQty(), "flush 前未执行");
            assertEquals(1, queue.flush());
            assertEquals(1, selects(() -> assertEquals(21, byName("pear", CacheMode.READ_THROUGH).getFirst().getQty())),
                    "延迟写执行后失效缓存");
        }
    }

    // ---------- SessionExecutionReporter ----------

    @Test void listenersSeeEveryExecutionWithAffectedRowsAndErrors() {
        var seen = new CopyOnWriteArrayList<SessionExecution>();
        session.setExecutionListeners(List.of(seen::add));
        ModelUpdateWrapper.newInstance(Item.class).field("qty", 15).eq("id", 1).execute();
        assertThrows(RuntimeException.class, () -> ModelInsertWrapper.newInstance(new Item(2, "dup", 0)).execute());
        ModelSelectWrapper.newInstance(Item.class).eq("id", 1).selectList();

        var updates = seen.stream().filter(e -> e.affectedRows() != null && e.error() == null).toList();
        assertTrue(updates.stream().anyMatch(e -> e.affectedRows() == 1), seen.toString());
        var failed = seen.stream().filter(e -> e.error() != null).toList();
        assertEquals(1, failed.size(), seen.toString());
        assertNull(failed.getFirst().affectedRows(), "失败的执行不报告影响行数");
        assertTrue(seen.stream().allMatch(e -> e.session() == session && e.elapsedNanos() >= 0 && !e.requests().isEmpty()));
        assertEquals(seen.size(), session.printed.size(), "日志与监听器看到同样的执行");
    }

    @Test void observerFailuresNeverChangeTheExecutionResult() {
        var second = new AtomicInteger();
        session.failPrint = true;
        session.setExecutionListeners(List.of(
                execution -> { throw new IllegalStateException("listener down"); },
                execution -> second.incrementAndGet()));
        assertEquals(1, ModelUpdateWrapper.newInstance(Item.class).field("qty", 16).eq("id", 1).execute());
        assertEquals(16, byName("apple", CacheMode.NONE).getFirst().getQty());
        assertTrue(second.get() >= 2, "前一个监听器失败不影响后续监听器");
        session.setExecutionListeners(null);
        int calls = second.get();
        int printed = session.printed.size();
        session.failPrint = false;
        byName("apple", CacheMode.NONE);
        assertEquals(printed + 1, session.printed.size());
        assertEquals(calls, second.get(), "清空监听器后不再回调");
    }
}
