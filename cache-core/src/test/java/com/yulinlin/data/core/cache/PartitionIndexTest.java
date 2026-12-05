package com.yulinlin.data.core.cache;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** PartitionIndex 的契约测试，并用很小的容量验证淘汰时仍然保守。 */
class PartitionIndexTest extends RowCacheContract {

    /** 把 PartitionIndex 包成一个最小的 QueryCache，值存在 HashMap 里。 */
    static final class IndexCache implements QueryCache {
        final PartitionIndex index;
        final java.util.Map<CacheKey, Object> values = new java.util.concurrent.ConcurrentHashMap<>();
        IndexCache(int maxValues) { index = new PartitionIndex(maxValues); }
        @Override public CacheLookup get(CacheKey key, CacheValueType type) {
            Object value = values.get(key);
            return value == null ? CacheLookup.miss() : CacheLookup.hit(value);
        }
        @Override public void put(CacheKey key, CacheValueType type, Object value, Duration ttl) { values.put(key, value); }
        @Override public void invalidate(Set<CacheNamespace> namespaces) { }
        @Override public RowScope scopeRows(CacheKey key, CachePartition partition, String pk, Duration ttl) {
            return index.scope(key, partition, pk, 0L, null);
        }
        @Override public boolean registerRows(RowScope scope, Set<String> rows) { return index.register(scope, rows); }
        @Override public void invalidateRows(Set<CacheRowChange> changes) { changes.forEach(index::apply); }
        @Override public void invalidatePartitions(Set<CachePartition> partitions) {
            partitions.forEach(partition -> index.apply(CacheRowChange.bucketOnly(partition)));
        }
        @Override public void invalidatePartitionTables(Set<CacheNamespace> namespaces) { namespaces.forEach(index::invalidateTable); }
        @Override public void invalidateAll() { index.clear(); values.clear(); }
        @Override public void close() { }
    }

    @Override protected QueryCache newCache() {
        return new IndexCache(8192);
    }

    /** 容量只有 4：条件值、行绑定、行修改记录都会频繁淘汰，随机读写仍然不能读到旧数据。 */
    @Test void tinyCapacityEvictionsStayConservative() {
        cache = new IndexCache(4);
        randomOperationsNeverReturnStaleResultsWithoutHitFloor();
    }

    private void randomOperationsNeverReturnStaleResultsWithoutHitFloor() {
        java.util.Random random = new java.util.Random(7);
        String[] names = {"123456", "other", "third", "a", "b"};
        for (int step = 0; step < 5000; step++) {
            int op = random.nextInt(8);
            if (op < 5) {
                String field = new String[]{"id", "username", "status"}[random.nextInt(3)];
                Object value = switch (field) {
                    case "id" -> random.nextInt(10);
                    case "username" -> names[random.nextInt(names.length)];
                    default -> random.nextInt(4);
                };
                assertEquals(snapshot(field, value), query(field, value).users(), "第 " + step + " 步");
            } else if (op == 5) {
                updateById(cache, random.nextInt(10), java.util.Map.of("status", random.nextInt(4)));
            } else if (op == 6) {
                int id = random.nextInt(10);
                synchronized (this) {
                    if (table.containsKey(id)) { deleteWhere(cache, "id", id); continue; }
                }
                insertWithId(cache, id, names[random.nextInt(names.length)], random.nextInt(4));
            } else {
                updateById(cache, random.nextInt(10), java.util.Map.of("username", names[random.nextInt(names.length)]));
            }
        }
    }

    @Test void queriesWithADifferentPrimaryKeyFallBackToAnyRow() {
        // 第一次查询登记了主键 id；另一个实体以 code 为主键查询同一张表时，行标识对不上，只能绑定到“任意行”
        query("id", 1);
        CachePartition partition = bucket("username", "123456");
        RowScope scope = cache.scopeRows(CacheKey.fromMaterials("by code"), partition, "code", null);
        assertTrue(cache.registerRows(scope, Set.of(bucket("code", "c1").valueKey())));
        cache.put(scope.key(), TYPE, java.util.List.of(), null);
        updateById(cache, 3, java.util.Map.of("status", 1));
        RowScope again = cache.scopeRows(CacheKey.fromMaterials("by code"), partition, "code", null);
        assertNotEquals(scope.key(), again.key(), "任意写入都要让它失效");
    }
}
