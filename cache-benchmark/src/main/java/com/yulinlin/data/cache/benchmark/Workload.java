package com.yulinlin.data.cache.benchmark;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.cache.caffeine.CaffeineCacheProperties;
import com.yulinlin.data.cache.caffeine.CaffeineQueryCache;
import com.yulinlin.data.cache.redis.LegacyRedisQueryCache;
import com.yulinlin.data.cache.redis.RedisCacheProperties;
import com.yulinlin.data.cache.redis.RedisQueryCache;
import com.yulinlin.data.cache.redis.RedisWriteMode;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheLookup;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.CacheRowChange;
import com.yulinlin.data.core.cache.CacheValueType;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import com.yulinlin.data.core.cache.RowScope;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * 模拟一张用户表上的读写混合负载，分别按升级前和升级后的方式使用查询缓存。
 *
 * <ul>
 *     <li>读：按 id 或 username 等值查询，热点按 Zipf 分布（少数用户被频繁访问）。</li>
 *     <li>写：85% 按 id 更新 status，15% 插入新用户（自增主键）。</li>
 *     <li>升级前：与旧版 CachePartitionResolver 一致，按 id 写入只失效 id 条件值；插入整表失效；
 *         同一张表出现第二个查询字段后整表降级为表级版本。</li>
 *     <li>升级后：与新版 CachePartitionResolver 生成的 CacheRowChange 一致。</li>
 * </ul>
 * 未命中时按 missPenaltyNanos 自旋，模拟一次数据库查询的耗时。
 */
public final class Workload implements AutoCloseable {

    public enum Impl { LEGACY, ROWS }

    /** ID_ONLY：只按 id 查；ID_AND_USERNAME：70% 按 id、30% 按 username。 */
    public enum Mix { ID_ONLY, ID_AND_USERNAME }

    public record User(int id, String username, int status) {
    }

    public static final CacheNamespace USERS = new CacheNamespace("jdbc", "main", "users");
    private static final CacheValueType TYPE = CacheValueType.listOf(User.class);
    private static final Duration TTL = Duration.ofMinutes(30);
    public static final int OP_WRITE = 0;
    public static final int OP_HIT = 1;
    public static final int OP_MISS = 2;

    private final QueryCache cache;
    private final LettuceConnectionFactory factory;
    private final Impl impl;
    private final Mix mix;
    private final int writePercent;
    private final long missPenaltyNanos;
    private final SplittableRandom random;
    private final double[] zipf;
    private int[] status;
    private int size;

    public long hits;
    public long misses;
    public long writes;

    public Workload(String provider, Impl impl, Mix mix, int writePercent, int users,
                    long missPenaltyNanos, long seed) {
        this.impl = impl;
        this.mix = mix;
        this.writePercent = writePercent;
        this.missPenaltyNanos = missPenaltyNanos;
        this.random = new SplittableRandom(seed);
        this.status = new int[users * 2 + 1];
        this.size = users;
        this.zipf = zipf(users, 1.0);
        if ("redis".equals(provider)) {
            factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(
                    System.getProperty("redis.host", "127.0.0.1"), Integer.getInteger("redis.port", 6379)));
            factory.afterPropertiesSet();
            factory.start();
            var properties = new RedisCacheProperties();
            properties.setKeyPrefix("bench-" + UUID.randomUUID());
            properties.setWriteMode(RedisWriteMode.SYNC);
            properties.getCaffeine().setEnabled(false);
            cache = impl == Impl.LEGACY
                    ? new LegacyRedisQueryCache(new QueryCacheProperties(), properties, factory, new ObjectMapper())
                    : new RedisQueryCache(new QueryCacheProperties(), properties, factory, new ObjectMapper());
        } else {
            factory = null;
            var properties = new CaffeineCacheProperties();
            properties.setMaximumSize(1_000_000);
            cache = impl == Impl.LEGACY
                    ? new LegacyCaffeineQueryCache(new QueryCacheProperties(), properties)
                    : new CaffeineQueryCache(new QueryCacheProperties(), properties);
        }
    }

    /** 执行一次操作，返回 OP_WRITE / OP_HIT / OP_MISS。 */
    public int step() {
        if (random.nextInt(100) < writePercent) {
            write();
            writes++;
            return OP_WRITE;
        }
        boolean hit = read();
        if (hit) hits++;
        else misses++;
        return hit ? OP_HIT : OP_MISS;
    }

    public void resetCounters() {
        hits = misses = writes = 0;
    }

    public double hitRate() {
        long reads = hits + misses;
        return reads == 0 ? 0 : (double) hits / reads;
    }

    private int hotId() {
        int index = Arrays.binarySearch(zipf, random.nextDouble());
        return Math.min(size, (index < 0 ? -index - 1 : index) + 1);
    }

    private boolean read() {
        int id = hotId();
        boolean byName = mix == Mix.ID_AND_USERNAME && random.nextInt(10) < 3;
        String field = byName ? "username" : "id";
        Object value = byName ? "user" + id : id;
        CacheKey base = CacheKey.fromMaterials("select * from users where", field, value);
        CachePartition partition = CachePartition.of(USERS, field, value).orElseThrow();
        if (impl == Impl.LEGACY) {
            CacheKey key = cache.scopePartition(base, partition, TTL);
            CacheLookup lookup = cache.get(key, TYPE);
            if (lookup.hit()) return true;
            cache.put(key, TYPE, load(id), TTL);
            return false;
        }
        RowScope scope = cache.scopeRows(base, partition, "id", TTL);
        CacheLookup lookup = cache.get(scope.key(), TYPE);
        if (lookup.hit()) return true;
        List<User> rows = load(id);
        Set<String> keys = rows.isEmpty() ? Set.of()
                : Set.of(CachePartition.of(USERS, "id", id).orElseThrow().valueKey());
        if (cache.registerRows(scope, keys)) cache.put(scope.key(), TYPE, rows, TTL);
        return false;
    }

    private List<User> load(int id) {
        if (missPenaltyNanos > 0) {
            long deadline = System.nanoTime() + missPenaltyNanos;
            while (System.nanoTime() < deadline) Thread.onSpinWait();
        }
        List<User> rows = new ArrayList<>(1);
        if (id <= size) rows.add(new User(id, "user" + id, status[id]));
        return rows;
    }

    private void write() {
        cache.invalidate(Set.of(USERS));   // 表级条目（列表、计数等）在两种实现里都按表版本失效
        if (random.nextInt(100) < 85) {
            int id = hotId();
            status[id]++;
            CachePartition condition = CachePartition.of(USERS, "id", id).orElseThrow();
            if (impl == Impl.LEGACY) cache.invalidatePartitions(Set.of(condition));
            else cache.invalidateRows(Set.of(CacheRowChange.write(condition, Set.of("status"))));
            return;
        }
        if (size + 1 >= status.length) status = Arrays.copyOf(status, status.length * 2);
        int id = ++size;
        if (impl == Impl.LEGACY) {
            cache.invalidatePartitionTables(Set.of(USERS));
        } else {
            cache.invalidateRows(Set.of(CacheRowChange.insert(USERS, Set.of(
                    CachePartition.of(USERS, "username", "user" + id).orElseThrow(),
                    CachePartition.of(USERS, "status", 0).orElseThrow()), Set.of("username", "status"))));
        }
    }

    private static double[] zipf(int n, double s) {
        double[] cdf = new double[n];
        double sum = 0;
        for (int i = 1; i <= n; i++) sum += 1.0 / Math.pow(i, s);
        double running = 0;
        for (int i = 1; i <= n; i++) {
            running += 1.0 / Math.pow(i, s) / sum;
            cdf[i - 1] = running;
        }
        return cdf;
    }

    @Override
    public void close() throws Exception {
        cache.close();
        if (factory != null) factory.destroy();
    }
}
