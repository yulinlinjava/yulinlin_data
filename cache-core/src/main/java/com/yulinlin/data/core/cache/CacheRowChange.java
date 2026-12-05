package com.yulinlin.data.core.cache;

import java.util.Objects;
import java.util.Set;

/**
 * 一次写入对某张表分区缓存的影响，供“按主键行失效”使用。
 *
 * <p>受影响的主键行由缓存实现根据表的主键字段推导，写入方不直接给出：
 * 条件字段或插入字段恰好是主键时，对应的值就是被修改的行。这样查询和写入即使来自不同的实体类，
 * 主键字段对不上时也会自动退回保守处理，不会因为行标识不一致而漏失效。</p>
 *
 * @param namespace      写入的表
 * @param buckets        需要精确失效的条件值：update/delete 的 where 条件，或 insert 提供的字段值
 * @param fields         所有条件值都要失效的字段，例如 update 的 SET 字段
 * @param keyField       update/delete 的 where 字段。它是主键时只失效包含这些行的缓存；
 *                       否则受影响的行无法确定，除它之外的字段全部失效。insert 时为 null
 * @param insertedFields 非 null 表示插入，值为提供了值的字段。未提供值的字段：主键只让空结果失效，其他字段整体失效
 */
public record CacheRowChange(CacheNamespace namespace,
                             Set<CachePartition> buckets,
                             Set<String> fields,
                             String keyField,
                             Set<String> insertedFields) {

    public CacheRowChange {
        Objects.requireNonNull(namespace, "namespace");
        buckets = Set.copyOf(buckets);
        fields = Set.copyOf(fields);
        insertedFields = insertedFields == null ? null : Set.copyOf(insertedFields);
        if ((keyField == null) == (insertedFields == null)) {
            throw new IllegalArgumentException("exactly one of keyField and insertedFields must be set");
        }
        for (CachePartition bucket : buckets) {
            if (!bucket.namespace().equals(namespace)) throw new IllegalArgumentException("bucket belongs to another table");
        }
    }

    /** update/delete where keyField = value，setFields 为 update 的 SET 字段（delete 为空）。 */
    public static CacheRowChange write(CachePartition condition, Set<String> setFields) {
        return new CacheRowChange(condition.namespace(), Set.of(condition), setFields, condition.field(), null);
    }

    /** insert：buckets 为提供了值的字段及其值；insertedFields 为提供了值的全部字段（含值无法编码的）。 */
    public static CacheRowChange insert(CacheNamespace namespace, Set<CachePartition> buckets, Set<String> insertedFields) {
        return new CacheRowChange(namespace, buckets, Set.of(), null, insertedFields);
    }

    /** 只知道某个条件值被写入时的描述，例如直接调用 invalidatePartitions。 */
    public static CacheRowChange bucketOnly(CachePartition bucket) {
        return write(bucket, Set.of());
    }

    public boolean isInsert() {
        return insertedFields != null;
    }
}
