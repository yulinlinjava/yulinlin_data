package com.yulinlin.data.cache.ehcache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EhcachePartitionVersionTest {
    private static final CacheNamespace USERS = new CacheNamespace("jdbc", "main", "users");

    @TempDir Path directory;
    EhcacheQueryCache cache;

    @BeforeEach void open() {
        var properties = new EhcacheProperties();
        properties.setDirectory(directory);
        cache = new EhcacheQueryCache(new QueryCacheProperties(), properties, new ObjectMapper());
    }

    @AfterEach void close() {
        cache.close();
    }

    private String key(Object value) {
        CachePartition partition = CachePartition.of(USERS, "user_id", value).orElseThrow();
        return cache.scopeRows(CacheKey.fromMaterials("select", value), partition, "user_id", null).key().value();
    }

    @Test void manyDistinctValuesDoNotInvalidateHotValues() {
        String hot = key(1);
        for (int i = 2; i < 20_000; i++) {
            key(i);
            if (i % 1000 == 0) assertEquals(hot, key(1));
        }
    }

    @Test void invalidatedOrEvictedValuesNeverReuseAVersion() {
        Set<String> seen = new HashSet<>();
        seen.add(key(7));
        cache.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 7).orElseThrow()));
        assertTrue(seen.add(key(7)));
        for (int i = 10_000; i < 20_000; i++) key(i);
        assertTrue(seen.add(key(7)));
    }
}
