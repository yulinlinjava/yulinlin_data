package com.yulinlin.data.cache.benchmark;

import com.yulinlin.data.cache.caffeine.CaffeineCacheProperties;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheLookup;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.CacheValueType;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;

import java.time.Duration;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/** Fast in-process query cache. */
/** 升级前的 Caffeine 实现（单字段分区，第二个字段出现后整表降级），仅用于基准对比。 */
public final class LegacyCaffeineQueryCache implements QueryCache {
    @Override public String providerName() { return "caffeine"; }

    /** 每张表在内存里保留版本号的条件值个数；超出后淘汰最久未用的值，不再清空整表。 */
    private static final int MAX_PARTITION_VALUES = 4096;

    private final Cache<CacheKey, Entry> cache;
    private final QueryCacheProperties common;
    private final AtomicLong globalVersion = new AtomicLong();
    private final ConcurrentMap<CacheNamespace, AtomicLong> namespaceVersions = new ConcurrentHashMap<>();
    private final ConcurrentMap<CacheNamespace, PartitionState> partitionStates = new ConcurrentHashMap<>();
    private final AtomicLong applicationGlobalVersion = new AtomicLong();
    private final ConcurrentMap<String, AtomicLong> applicationNamespaceVersions = new ConcurrentHashMap<>();

    public LegacyCaffeineQueryCache(QueryCacheProperties common, CaffeineCacheProperties properties) {
        this.common = common;
        Caffeine<CacheKey, Entry> builder = Caffeine.newBuilder()
                .initialCapacity(properties.getInitialCapacity())
                .maximumSize(properties.getMaximumSize())
                .expireAfter(new Expiry<CacheKey, Entry>() {
                    @Override public long expireAfterCreate(CacheKey key, Entry value, long currentTime) {
                        return value.ttlNanos();
                    }
                    @Override public long expireAfterUpdate(CacheKey key, Entry value,
                                                            long currentTime, long currentDuration) {
                        return value.ttlNanos();
                    }
                    @Override public long expireAfterRead(CacheKey key, Entry value,
                                                          long currentTime, long currentDuration) {
                        return properties.getExpirationPolicy()
                                == CaffeineCacheProperties.ExpirationPolicy.AFTER_ACCESS
                                ? value.ttlNanos()
                                : currentDuration;
                    }
                });
        if (properties.isUseSystemScheduler()) builder.scheduler(Scheduler.systemScheduler());
        if (properties.getExecutor() == CaffeineCacheProperties.ExecutorMode.DIRECT) {
            builder.executor(Runnable::run);
        }
        if (properties.isRecordStats()) builder.recordStats();
        this.cache = builder.build();
    }

    @Override
    public boolean clearOnWrite() {
        return common.isClearOnWrite();
    }

    @Override
    public Duration resolveTtl(Duration requested, Set<CacheNamespace> namespaces) {
        return common.resolveTtl(requested, namespaces);
    }

    @Override
    public CacheKey scope(CacheKey key, Set<CacheNamespace> namespaces) {
        return scope(key, namespaces, null);
    }

    @Override
    public CacheKey scope(CacheKey key, Set<CacheNamespace> namespaces, Duration ttl) {
        LinkedHashMap<CacheNamespace, Long> versions = new LinkedHashMap<>();
        namespaces.stream().sorted().forEach(namespace -> versions.put(namespace,
                namespaceVersions.computeIfAbsent(namespace, ignored -> new AtomicLong()).get()));
        return key.scoped(globalVersion.get(), versions, common.resolveKeyTtl(ttl));
    }

    @Override
    public CacheKey scopePartition(CacheKey key, CachePartition partition, Duration ttl) {
        PartitionState state = partitionStates.computeIfAbsent(partition.namespace(), ignored -> new PartitionState());
        synchronized (state) {
            if (state.mode == PartitionMode.TABLE) {
                return scope(key, Set.of(partition.namespace()), ttl);
            }
            if (state.mode == PartitionMode.UNSEEN) {
                state.mode = PartitionMode.SINGLE;
                state.field = partition.field();
            } else if (!state.field.equals(partition.field())) {
                state.upgradeToTable();
                return scope(key, Set.of(partition.namespace()), ttl);
            }
            long partitionVersion = state.version(partition.valueKey());
            return key.scopedPartition(globalVersion.get(), state.tableVersion,
                    partitionVersion, common.resolveKeyTtl(ttl));
        }
    }

    @Override
    public CacheLookup get(CacheKey key, CacheValueType valueType) {
        Entry entry = cache.getIfPresent(key);
        return entry == null ? CacheLookup.miss() : CacheLookup.hit(entry.value());
    }

    @Override
    public void put(CacheKey key, CacheValueType valueType, Object value, Duration ttl) {
        cache.put(key, new Entry(value, ttlNanos(common.resolveTtl(ttl))));
    }

    @Override
    public void invalidate(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) {
            namespaceVersions.computeIfAbsent(namespace, ignored -> new AtomicLong()).incrementAndGet();
        }
    }

    @Override
    public void invalidatePartitions(Set<CachePartition> partitions) {
        for (CachePartition partition : partitions) {
            PartitionState state = partitionStates.get(partition.namespace());
            if (state == null) continue;
            synchronized (state) {
                if (state.mode == PartitionMode.UNSEEN || state.mode == PartitionMode.TABLE) continue;
                if (state.field.equals(partition.field())) {
                    state.invalidate(partition.valueKey());
                } else {
                    state.upgradeToTable();
                }
            }
        }
    }

    @Override
    public void invalidatePartitionTables(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) {
            PartitionState state = partitionStates.get(namespace);
            if (state == null) continue;
            synchronized (state) {
                if (state.mode == PartitionMode.SINGLE) state.invalidateTable();
            }
        }
    }

    @Override
    public void invalidateAll() {
        globalVersion.incrementAndGet();
        partitionStates.clear();
    }

    @Override
    public CacheLookup getApplication(String namespace, String key, Type valueType) {
        Entry entry = cache.getIfPresent(applicationKey(namespace, key));
        return entry == null ? CacheLookup.miss() : CacheLookup.hit(entry.value());
    }

    @Override
    public void putApplication(String namespace, String key, Object value, Duration ttl) {
        cache.put(applicationKey(namespace, key), new Entry(value, ttlNanos(common.resolveTtl(ttl))));
    }

    @Override
    public boolean containsApplication(String namespace, String key) {
        return cache.getIfPresent(applicationKey(namespace, key)) != null;
    }

    @Override
    public boolean removeApplication(String namespace, String key) {
        return cache.asMap().remove(applicationKey(namespace, key)) != null;
    }

    @Override
    public void invalidateApplication(String namespace) {
        applicationNamespaceVersions.computeIfAbsent(namespace, ignored -> new AtomicLong()).incrementAndGet();
    }

    @Override
    public void clearApplication() {
        applicationGlobalVersion.incrementAndGet();
    }

    private CacheKey applicationKey(String namespace, String key) {
        long namespaceVersion = applicationNamespaceVersions
                .computeIfAbsent(namespace, ignored -> new AtomicLong()).get();
        return CacheKey.application(namespace, key, applicationGlobalVersion.get(), namespaceVersion);
    }

    public long estimatedSize() {
        return cache.estimatedSize();
    }

    public com.github.benmanes.caffeine.cache.stats.CacheStats stats() {
        return cache.stats();
    }

    /** Performs pending expiry and eviction maintenance immediately. */
    public void cleanUp() {
        cache.cleanUp();
    }

    private static long ttlNanos(Duration ttl) {
        try {
            return ttl.toNanos();
        } catch (ArithmeticException ignored) {
            return Long.MAX_VALUE;
        }
    }

    private record Entry(Object value, long ttlNanos) {
    }

    private enum PartitionMode {
        UNSEEN,
        SINGLE,
        TABLE
    }

    /**
     * Mutable state is deliberately guarded by the state instance; transitions and versions stay atomic.
     * <p>
     * 条件值的版本取自本表单调递增的序号，而不是从 0 开始：某个值被淘汰或失效后再次出现时，
     * 一定拿到从未用过的新版本，旧条目自然不可达。因此版本表可以按 LRU 淘汰冷门值，
     * 不需要在值多时清空整表。
     */
    private static final class PartitionState {
        private PartitionMode mode = PartitionMode.UNSEEN;
        private String field;
        private long tableVersion;
        private long sequence;
        private final Map<String, Long> valueVersions = new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > MAX_PARTITION_VALUES;
            }
        };

        private long version(String valueKey) {
            Long version = valueVersions.get(valueKey);
            if (version != null) return version;
            long created = ++sequence;
            valueVersions.put(valueKey, created);
            return created;
        }

        /** 下次读取该值时分配新版本。 */
        private void invalidate(String valueKey) {
            valueVersions.remove(valueKey);
        }

        private void upgradeToTable() {
            mode = PartitionMode.TABLE;
            field = null;
            tableVersion++;
            valueVersions.clear();
        }

        private void invalidateTable() {
            tableVersion++;
            valueVersions.clear();
        }
    }
}
