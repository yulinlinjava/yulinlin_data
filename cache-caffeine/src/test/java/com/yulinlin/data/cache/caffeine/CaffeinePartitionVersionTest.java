package com.yulinlin.data.cache.caffeine;

import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 分区版本：值多时只淘汰冷门值，不清空整表；失效或淘汰后的值一定拿到新版本。 */
class CaffeinePartitionVersionTest {
    private static final CacheNamespace USERS = new CacheNamespace("jdbc", "main", "users");

    private final CaffeineQueryCache cache = new CaffeineQueryCache(new QueryCacheProperties(), new CaffeineCacheProperties());

    private String key(Object value) {
        CachePartition partition = CachePartition.of(USERS, "user_id", value).orElseThrow();
        return cache.scopeRows(CacheKey.fromMaterials("select", value), partition, "user_id", null).key().value();
    }

    @Test void manyDistinctValuesDoNotInvalidateHotValues() {
        String hot = key(1);
        for (int i = 2; i < 20_000; i++) {
            key(i);
            if (i % 1000 == 0) assertEquals(hot, key(1), "热点值不能因为其他值太多而失效");
        }
        assertEquals(hot, key(1));
    }

    @Test void invalidatedOrEvictedValuesNeverReuseAVersion() {
        Set<String> seen = new HashSet<>();
        String first = key(7);
        seen.add(first);
        cache.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 7).orElseThrow()));
        String afterWrite = key(7);
        assertNotEquals(first, afterWrite);
        assertTrue(seen.add(afterWrite));
        for (int i = 10_000; i < 20_000; i++) key(i);   // 7 被挤出版本表
        String afterEviction = key(7);
        assertTrue(seen.add(afterEviction), "淘汰后重新出现的值不能复用旧版本");
    }

    @Test void otherValuesSurviveSingleValueWrite() {
        String other = key(2);
        key(1);
        cache.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 1).orElseThrow()));
        assertEquals(other, key(2));
        cache.invalidatePartitionTables(Set.of(USERS));
        assertNotEquals(other, key(2));
    }
}
