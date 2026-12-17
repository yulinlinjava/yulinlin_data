package com.yulinlin.data.mcp.api.contract;

import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** {@link IdempotencyStore} 契约：claim 跨实例原子、complete 可见、过期清理、按 applicationId 隔离。 */
public abstract class IdempotencyStoreContract {
    protected abstract IdempotencyStore store(String applicationId);

    protected static IdempotencyRecord record(String key, long expiresAt) {
        return new IdempotencyRecord(key, "note", "cred", "hash-" + key, null, 1000, expiresAt);
    }

    @Test void claimIsAtomicAcrossInstances() throws Exception {
        var barrier = new CountDownLatch(1);
        var winners = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (int i = 0; i < 4; i++) futures.add(pool.submit(() -> {
                barrier.await();
                if (store("contract-idem").claim(record("k1", 5000))) winners.incrementAndGet();
                return null;
            }));
            barrier.countDown();
            for (var f : futures) f.get(10, TimeUnit.SECONDS);
        }
        assertEquals(1, winners.get());
        var found = store("contract-idem").find("k1");
        assertEquals("note", found.tool());
        assertEquals("cred", found.credentialId());
        assertEquals("hash-k1", found.requestHash());
        assertNull(found.result());
        assertEquals(5000, found.expiresAt());
    }

    @Test void completeStoresResult() {
        var store = store("contract-idem-complete");
        assertNull(store.find("k"));
        assertTrue(store.claim(record("k", 5000)));
        store.complete("k", "{\"ok\":true}");
        assertEquals("{\"ok\":true}", store("contract-idem-complete").find("k").result());
        assertFalse(store.claim(record("k", 9000)), "已完成的 key 不能再次 claim");
    }

    @Test void releaseFreesOnlyUnfinishedClaims() {
        var store = store("contract-idem-release");
        assertTrue(store.claim(record("running", 9000)));
        assertTrue(store.release("running"));
        assertNull(store.find("running"));
        assertTrue(store.claim(record("running", 9000)), "释放后可以重新占用");
        assertTrue(store.claim(record("done", 9000)));
        store.complete("done", "{}");
        assertFalse(store.release("done"), "已完成的记录不能释放");
        assertNotNull(store.find("done"));
        assertFalse(store("contract-idem-release-other").release("running"), "不能释放其他应用的记录");
    }

    @Test void expiredRecordsAreDeleted() {
        var store = store("contract-idem-expiry");
        store.claim(record("old", 2000));
        store.claim(record("new", 9000));
        assertEquals(1, store.deleteExpired(5000));
        assertNull(store.find("old"));
        assertNotNull(store.find("new"));
        assertTrue(store.claim(record("old", 9000)), "过期清理后 key 可以重新使用");
    }

    @Test void applicationsAreIsolated() {
        assertTrue(store("contract-idem-a").claim(record("k", 5000)));
        assertTrue(store("contract-idem-b").claim(record("k", 5000)));
        assertEquals(1, store("contract-idem-b").deleteExpired(6000));
        assertNotNull(store("contract-idem-a").find("k"));
    }
}
