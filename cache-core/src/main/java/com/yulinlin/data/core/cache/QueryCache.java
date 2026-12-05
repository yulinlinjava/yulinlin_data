package com.yulinlin.data.core.cache;

import java.time.Duration;
import java.lang.reflect.Type;
import java.util.Set;

/** Optional query-result cache implemented by separate provider modules. */
public interface QueryCache extends AutoCloseable {
    default boolean available() { return true; }
    /** Whether writes should clear related query-cache namespaces unless a request overrides it. */
    default boolean clearOnWrite() { return available(); }
    /** Resolves the effective ORM TTL after its table namespaces are known. */
    default Duration resolveTtl(Duration requested, Set<CacheNamespace> namespaces) { return requested; }
    /** Adds the provider's current global and namespace versions to a logical query key. */
    default CacheKey scope(CacheKey key, Set<CacheNamespace> namespaces) { return key; }
    /** Also isolates entries that intentionally use different expiry durations. */
    default CacheKey scope(CacheKey key, Set<CacheNamespace> namespaces, Duration ttl) {
        return scope(key, namespaces);
    }
    /** Scopes an equality query; providers without partition support retain safe table scoping. */
    default CacheKey scopePartition(CacheKey key, CachePartition partition) {
        return scopePartition(key, partition, null);
    }
    /** Scopes an equality query while preserving an optional per-query expiry identity. */
    default CacheKey scopePartition(CacheKey key, CachePartition partition, Duration ttl) {
        return scope(key, Set.of(partition.namespace()), ttl);
    }
    CacheLookup get(CacheKey key, CacheValueType valueType);
    void put(CacheKey key, CacheValueType valueType, Object value, Duration ttl);
    default void put(CacheKey key, CacheValueType valueType, Object value) {
        put(key, valueType, value, null);
    }
    default void invalidate(Set<CacheNamespace> namespaces) { }
    /** Invalidates exact equality buckets; unsupported providers may rely on the caller's table fallback. */
    default void invalidatePartitions(Set<CachePartition> partitions) { }
    /** Invalidates every equality bucket belonging to the supplied tables. */
    default void invalidatePartitionTables(Set<CacheNamespace> namespaces) { }
    default void invalidateAll() { }

    /**
     * 按主键行失效的分区作用域。{@code primaryKeyField} 为结果实体的单主键列，没有时传 null。
     * 返回 null 表示实现不支持，调用方改用 {@link #scopePartition(CacheKey, CachePartition, Duration)}。
     */
    default RowScope scopeRows(CacheKey key, CachePartition partition, String primaryKeyField, Duration ttl) {
        return null;
    }

    /**
     * 回源后登记结果包含的主键行。{@code rows} 为 null 表示无法确定（结果过大或没有主键），
     * 空集合表示结果为空。返回 false 时不能写入缓存：回源期间相关数据已经被修改。
     */
    default boolean registerRows(RowScope scope, Set<String> rows) {
        return false;
    }

    /** 应用写入对分区缓存的影响；不支持行级失效的实现退化为整表分区失效。 */
    default void invalidateRows(Set<CacheRowChange> changes) {
        if (changes.isEmpty()) return;
        Set<CacheNamespace> tables = new java.util.HashSet<>();
        for (CacheRowChange change : changes) tables.add(change.namespace());
        invalidatePartitionTables(tables);
    }
    default CacheLookup getApplication(String namespace, String key, Type valueType) {
        return CacheLookup.miss();
    }
    default void putApplication(String namespace, String key, Object value, Duration ttl) { }
    default boolean containsApplication(String namespace, String key) { return false; }
    default boolean removeApplication(String namespace, String key) { return false; }
    default void invalidateApplication(String namespace) { }
    default void clearApplication() { }
    default String providerName() { return getClass().getSimpleName(); }
    @Override default void close() { }
}
