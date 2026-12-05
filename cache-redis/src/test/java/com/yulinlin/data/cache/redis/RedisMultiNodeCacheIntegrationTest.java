package com.yulinlin.data.cache.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** 真实 Redis：两个 RedisQueryCache 模拟两个应用实例，共享 Redis，各自开启 L1。 */
@EnabledIfSystemProperty(named = "redis.test.host", matches = ".+")
class RedisMultiNodeCacheIntegrationTest {
    private static final CacheNamespace USERS = new CacheNamespace("jdbc", "main", "users");

    final List<AutoCloseable> closing = new ArrayList<>();
    final String prefix = "test-" + UUID.randomUUID();

    LettuceConnectionFactory factory;

    @BeforeEach void connect() {
        var config = new RedisStandaloneConfiguration(System.getProperty("redis.test.host"),
                Integer.getInteger("redis.test.port", 6379));
        factory = new LettuceConnectionFactory(config);
        factory.afterPropertiesSet();
        factory.start();
    }

    @AfterEach void close() throws Exception {
        for (AutoCloseable closeable : closing) closeable.close();
        factory.destroy();
    }

    RedisQueryCache node(boolean broadcast, Duration versionRefresh, boolean l1) {
        var properties = new RedisCacheProperties();
        properties.setKeyPrefix(prefix);
        properties.setWriteMode(RedisWriteMode.SYNC);
        properties.getCaffeine().setEnabled(l1);
        properties.getCaffeine().setBroadcast(broadcast);
        properties.getCaffeine().setVersionRefresh(versionRefresh);
        var cache = new RedisQueryCache(new QueryCacheProperties(), properties, factory, new ObjectMapper());
        closing.add(cache);
        return cache;
    }

    static String tableKey(RedisQueryCache cache) {
        return cache.scope(CacheKey.fromMaterials("select users"), Set.of(USERS), null).value();
    }

    static String partitionKey(RedisQueryCache cache, Object value) {
        return cache.scopeRows(CacheKey.fromMaterials("select", value),
                CachePartition.of(USERS, "user_id", value).orElseThrow(), "user_id", null).key().value();
    }

    static void awaitChange(String before, Supplier<String> current, Duration limit) throws InterruptedException {
        long deadline = System.nanoTime() + limit.toNanos();
        while (System.nanoTime() < deadline) {
            if (!before.equals(current.get())) return;
            Thread.sleep(10);
        }
        fail("另一个实例在 " + limit + " 内仍在使用旧版本");
    }

    @Test void broadcastMakesOtherNodeSeeTableWriteImmediately() throws Exception {
        var a = node(true, Duration.ofMinutes(10), true);
        var b = node(true, Duration.ofMinutes(10), true);
        Thread.sleep(300); // 等订阅建立
        String before = tableKey(a);
        assertEquals(before, tableKey(a), "租约内重复读取应使用本地版本");
        b.invalidate(Set.of(USERS));
        awaitChange(before, () -> tableKey(a), Duration.ofSeconds(2));
        assertEquals(tableKey(a), tableKey(b));
    }

    @Test void leaseBoundsStalenessWithoutBroadcast() throws Exception {
        var a = node(false, Duration.ofMillis(200), true);
        var b = node(false, Duration.ofMillis(200), true);
        String before = tableKey(a);
        b.invalidate(Set.of(USERS));
        awaitChange(before, () -> tableKey(a), Duration.ofSeconds(2));
    }

    @Test void partitionWriteOnOneNodeReachesTheOther() throws Exception {
        var a = node(true, Duration.ofMinutes(10), true);
        var b = node(true, Duration.ofMinutes(10), true);
        Thread.sleep(300);
        String one = partitionKey(a, 1);
        String two = partitionKey(a, 2);
        assertEquals(one, partitionKey(b, 1), "两个实例对同一条件值使用同一个共享版本");
        b.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 1).orElseThrow()));
        awaitChange(one, () -> partitionKey(a, 1), Duration.ofSeconds(2));
        assertEquals(two, partitionKey(a, 2), "只失效被写入的条件值");
        assertEquals(partitionKey(a, 1), partitionKey(b, 1));
    }

    @Test void partitionVersionsAreNeverReusedAndHaveNoTableWideCap() {
        var a = node(false, Duration.ZERO, false);
        Set<String> seen = new HashSet<>();
        String hot = partitionKey(a, 1);
        seen.add(hot);
        for (int i = 2; i < 6000; i++) partitionKey(a, i);
        assertEquals(hot, partitionKey(a, 1), "值多时不再清空整表");
        a.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 1).orElseThrow()));
        assertTrue(seen.add(partitionKey(a, 1)));
        a.invalidatePartitionTables(Set.of(USERS));
        assertTrue(seen.add(partitionKey(a, 1)));
    }

    @Test void secondFieldNoLongerDowngradesTheTable() throws Exception {
        var a = node(true, Duration.ofMinutes(10), true);
        var b = node(true, Duration.ofMinutes(10), true);
        Thread.sleep(300);
        String one = partitionKey(a, 1);
        String two = partitionKey(a, 2);
        b.scopeRows(CacheKey.fromMaterials("by name"),
                CachePartition.of(USERS, "username", "alice").orElseThrow(), "user_id", null);
        assertEquals(one, partitionKey(b, 1), "第二个字段出现后，第一个字段的条件值照常使用");
        b.invalidatePartitions(Set.of(CachePartition.of(USERS, "user_id", 1).orElseThrow()));
        awaitChange(one, () -> partitionKey(a, 1), Duration.ofSeconds(2));
        assertEquals(two, partitionKey(a, 2), "按主键写入只影响这个主键");
    }
}
