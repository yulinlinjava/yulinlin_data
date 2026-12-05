package com.yulinlin.data.core.cache;

/**
 * 分区查询的作用域：缓存 Key 加上回源前取得的登记凭据。
 * 回源后必须先调用 {@link QueryCache#registerRows(RowScope, java.util.Set)}，返回 true 才能写入缓存。
 */
public record RowScope(CacheKey key, Object token) {
}
