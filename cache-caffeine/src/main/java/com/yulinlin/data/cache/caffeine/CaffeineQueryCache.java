package com.yulinlin.data.cache.caffeine;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheLookup;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.CacheRowChange;
import com.yulinlin.data.core.cache.PartitionIndex;
import com.yulinlin.data.core.cache.RowScope;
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
public final class CaffeineQueryCache implements QueryCache {
    @Override public String providerName() { return "caffeine"; }

    /** 每张表在内存里保留的条件值、行绑定和行修改记录个数；超出后按保守方向淘汰最久未用的。 */
    private static final int MAX_PARTITION_VALUES = 8192;

    private final Cache<CacheKey, Entry> cache;
    private final QueryCacheProperties common;
    private final AtomicLong globalVersion = new AtomicLong();
    private final ConcurrentMap<CacheNamespace, AtomicLong> namespaceVersions = new ConcurrentHashMap<>();
    private final PartitionIndex partitions = new PartitionIndex(MAX_PARTITION_VALUES);
    private final AtomicLong applicationGlobalVersion = new AtomicLong();
    private final ConcurrentMap<String, AtomicLong> applicationNamespaceVersions = new ConcurrentHashMap<>();

    public CaffeineQueryCache(QueryCacheProperties common, CaffeineCacheProperties properties) {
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

    /** 旧的按条件值作用域：没有登记行，无法按行失效，只能跟随整表版本。 */
    @Override
    public CacheKey scopePartition(CacheKey key, CachePartition partition, Duration ttl) {
        return scope(key, Set.of(partition.namespace()), ttl);
    }

    @Override
    public RowScope scopeRows(CacheKey key, CachePartition partition, String primaryKeyField, Duration ttl) {
        return partitions.scope(key, partition, primaryKeyField, globalVersion.get(), common.resolveKeyTtl(ttl));
    }

    @Override
    public boolean registerRows(RowScope scope, Set<String> rows) {
        return partitions.register(scope, rows);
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
        for (CachePartition partition : partitions) this.partitions.apply(CacheRowChange.bucketOnly(partition));
    }

    @Override
    public void invalidateRows(Set<CacheRowChange> changes) {
        for (CacheRowChange change : changes) partitions.apply(change);
    }

    @Override
    public void invalidatePartitionTables(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) partitions.invalidateTable(namespace);
    }

    @Override
    public void invalidateAll() {
        globalVersion.incrementAndGet();
        partitions.clear();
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
}
