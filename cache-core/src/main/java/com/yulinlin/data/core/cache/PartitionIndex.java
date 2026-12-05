package com.yulinlin.data.core.cache;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 进程内的“按主键行失效”分区索引，供 Caffeine、Ehcache 等本地实现共用。
 *
 * <h2>模型</h2>
 * <ul>
 *     <li>每个条件值（字段 + 值）有一个版本号，取自本表单调递增的序号，进入缓存 Key。
 *         版本被移除后再次读取一定拿到新序号，旧条目自然不可达。</li>
 *     <li>回源前记下本表的写水位线 W；回源后登记结果里的主键行。任一行的最后修改序号大于 W，
 *         说明回源期间被改过，拒绝登记，调用方不写缓存。</li>
 *     <li>写入时：精确失效条件值；把被改主键的最后修改序号设为新序号，并失效所有包含这些行的条件值；
 *         SET 的字段和无法确定行的写入，整体失效相关字段。</li>
 * </ul>
 * 所有映射都有上限，淘汰时按保守方向处理：失效条件值，或把最后修改序号记入“最低水位”。
 */
public final class PartitionIndex {

    /** 结果无法确定行（过大、无主键）时绑定到这个标记，任何写入都会失效。 */
    public static final String ANY_ROW = "*";
    /** 空结果绑定到这个标记，插入了未知主键时失效。 */
    public static final String EMPTY_RESULT = "#empty";

    private final int maxValues;
    private final ConcurrentMap<CacheNamespace, Table> tables = new ConcurrentHashMap<>();

    public PartitionIndex(int maxValues) {
        if (maxValues <= 0) throw new IllegalArgumentException("maxValues must be positive");
        this.maxValues = maxValues;
    }

    public RowScope scope(CacheKey key, CachePartition partition, String primaryKeyField,
                          long globalVersion, Duration keyTtl) {
        Table table = tables.computeIfAbsent(partition.namespace(), namespace -> new Table(namespace, maxValues));
        synchronized (table) {
            // 主键字段以第一次登记为准；之后主键对不上的查询只能绑定到 ANY_ROW
            if (table.primaryKey == null && primaryKeyField != null) table.primaryKey = primaryKeyField;
            boolean rowsUsable = primaryKeyField != null && primaryKeyField.equals(table.primaryKey);
            Field field = table.field(partition.field());
            long watermark = table.sequence;
            long version = field.version(partition.valueKey(), table);
            CacheKey scoped = key.scopedPartition(globalVersion, table.tableVersion, version, keyTtl);
            return new RowScope(scoped, new Token(table, field, partition.valueKey(), version, watermark, table.writes, rowsUsable));
        }
    }

    public boolean register(RowScope scope, Set<String> rows) {
        if (!(scope.token() instanceof Token token)) return false;
        Table table = token.table;
        synchronized (table) {
            if (tables.get(table.namespace) != table || table.fields.get(token.field.name) != token.field) return false;
            Long current = token.field.versions.get(token.valueKey);
            if (current == null || current != token.version) return false;
            Bucket bucket = new Bucket(token.field, token.valueKey, token.version);
            if (!token.rowsUsable && rows != null && !rows.isEmpty()) rows = null;
            // 无法确定行的结果（过大、无主键、空结果）没有行可比对：回源期间本表有任何写入就放弃
            if ((rows == null || rows.isEmpty()) && table.writes != token.writes) return false;
            if (rows == null) {
                table.bind(ANY_ROW, bucket);
                return true;
            }
            if (rows.isEmpty()) {
                table.bind(EMPTY_RESULT, bucket);
                return true;
            }
            for (String row : rows) {
                if (table.lastModified(row) > token.watermark) return false;
            }
            for (String row : rows) table.bind(row, bucket);
            return true;
        }
    }

    public void apply(CacheRowChange change) {
        Table table = tables.get(change.namespace());
        if (table == null) return;
        synchronized (table) {
            long sequence = ++table.sequence;
            table.writes++;
            for (CachePartition bucket : change.buckets()) {
                Field field = table.fields.get(bucket.field());
                if (field != null) field.versions.remove(bucket.valueKey());
            }
            // 条件字段或插入字段是主键时，它的值就是被修改的行
            String primaryKey = table.primaryKey;
            for (CachePartition bucket : change.buckets()) {
                if (bucket.field().equals(primaryKey)) {
                    table.modified(bucket.valueKey(), sequence);
                    table.release(bucket.valueKey());
                }
            }
            table.release(ANY_ROW);
            for (String name : change.fields()) table.resetField(name);
            if (!change.isInsert() && !change.keyField().equals(primaryKey)) {
                // 按非主键条件写入，不知道改了哪些行：除条件字段外全部失效
                for (String name : List.copyOf(table.fields.keySet())) {
                    if (!name.equals(change.keyField())) table.resetField(name);
                }
            }
            if (change.isInsert()) {
                for (String name : List.copyOf(table.fields.keySet())) {
                    if (change.insertedFields().contains(name)) continue;
                    if (name.equals(table.primaryKey)) table.release(EMPTY_RESULT);
                    else table.resetField(name);
                }
            }
        }
    }

    /** 整表分区失效：表版本进入 Key，递增后旧条目全部不可达。 */
    public void invalidateTable(CacheNamespace namespace) {
        Table table = tables.get(namespace);
        if (table == null) return;
        synchronized (table) {
            table.tableVersion++;
            table.sequence++;
            table.writes++;
            for (Field field : table.fields.values()) field.versions.clear();
            table.bindings.clear();
        }
    }

    public void clear() {
        tables.clear();
    }

    private record Token(Table table, Field field, String valueKey, long version, long watermark, long writes,
                         boolean rowsUsable) {
    }

    private record Bucket(Field field, String valueKey, long version) {
        void invalidate() {
            Long current = field.versions.get(valueKey);
            if (current != null && current == version) field.versions.remove(valueKey);
        }
    }

    private static final class Table {
        private final CacheNamespace namespace;
        private final int maxValues;
        private final Map<String, Field> fields = new HashMap<>();
        private long tableVersion;
        private long sequence;
        private long writes;
        private long modifiedFloor;
        private String primaryKey;
        private final Map<String, Long> lastModified;
        private final Map<String, LinkedHashSet<Bucket>> bindings;

        private Table(CacheNamespace namespace, int maxValues) {
            this.namespace = namespace;
            this.maxValues = maxValues;
            this.lastModified = new LinkedHashMap<>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                    if (size() <= maxValues) return false;
                    // 忘记具体行时保留最低水位：之后无法判断的行都按“在此之前改过”处理
                    modifiedFloor = Math.max(modifiedFloor, eldest.getValue());
                    return true;
                }
            };
            this.bindings = new LinkedHashMap<>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, LinkedHashSet<Bucket>> eldest) {
                    if (size() <= maxValues) return false;
                    // 丢掉绑定前先让这些条件值失效，否则这行再被修改时找不到它们
                    eldest.getValue().forEach(Bucket::invalidate);
                    return true;
                }
            };
        }

        private Field field(String name) {
            return fields.computeIfAbsent(name, ignored -> new Field(name, this));
        }

        private long lastModified(String row) {
            Long value = lastModified.get(row);
            return value == null ? modifiedFloor : value;
        }

        private void modified(String row, long sequence) {
            lastModified.put(row, sequence);
        }

        private void bind(String row, Bucket bucket) {
            LinkedHashSet<Bucket> bound = bindings.computeIfAbsent(row, ignored -> new LinkedHashSet<>());
            bound.add(bucket);
            if (bound.size() > maxValues) {
                Bucket eldest = bound.iterator().next();
                bound.remove(eldest);
                eldest.invalidate();
            }
        }

        private void release(String row) {
            LinkedHashSet<Bucket> bound = bindings.remove(row);
            if (bound != null) bound.forEach(Bucket::invalidate);
        }

        private void resetField(String name) {
            Field field = fields.get(name);
            if (field != null) field.versions.clear();
        }
    }

    private static final class Field {
        private final String name;
        private final Map<String, Long> versions;

        private Field(String name, Table table) {
            this.name = name;
            this.versions = new LinkedHashMap<>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                    return size() > table.maxValues;
                }
            };
        }

        private long version(String valueKey, Table table) {
            Long version = versions.get(valueKey);
            if (version != null) return version;
            long created = ++table.sequence;
            versions.put(valueKey, created);
            return created;
        }
    }
}
