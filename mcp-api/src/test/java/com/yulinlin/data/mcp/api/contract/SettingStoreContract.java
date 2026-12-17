package com.yulinlin.data.mcp.api.contract;

import com.yulinlin.data.mcp.api.store.SettingStore;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** {@link SettingStore} 契约：同一 applicationId 共享、不同 applicationId 隔离；put 覆盖且并发首次写入不报错。 */
public abstract class SettingStoreContract {
    protected abstract SettingStore store(String applicationId);

    @Test void missingKeyIsNullAndPutOverwrites() {
        var store = store("contract-setting");
        assertNull(store.get(SettingStore.ENABLED));
        store.put(SettingStore.ENABLED, "true");
        assertEquals("true", store("contract-setting").get(SettingStore.ENABLED));
        store.put(SettingStore.ENABLED, "false");
        assertEquals("false", store("contract-setting").get(SettingStore.ENABLED));
        store.put("other", "x".repeat(1000));
        assertEquals("x".repeat(1000), store.get("other"));
        assertEquals("false", store.get(SettingStore.ENABLED));
    }

    @Test void concurrentFirstWritesDoNotFail() throws Exception {
        var barrier = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (String value : List.of("a", "b", "c", "d")) futures.add(pool.submit(() -> {
                barrier.await();
                store("contract-setting-race").put("key", value);
                return null;
            }));
            barrier.countDown();
            for (var f : futures) f.get(10, TimeUnit.SECONDS);
        }
        assertTrue(List.of("a", "b", "c", "d").contains(store("contract-setting-race").get("key")));
    }

    @Test void applicationsAreIsolated() {
        store("contract-setting-a").put(SettingStore.ENABLED, "true");
        assertNull(store("contract-setting-b").get(SettingStore.ENABLED));
    }
}
