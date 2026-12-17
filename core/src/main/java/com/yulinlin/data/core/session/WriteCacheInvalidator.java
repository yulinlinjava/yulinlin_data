package com.yulinlin.data.core.session;

import com.yulinlin.data.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CacheNamespaceResolver;
import com.yulinlin.data.core.cache.CachePartitionResolver;
import com.yulinlin.data.cache.CacheRowChange;
import com.yulinlin.data.cache.QueryCache;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.transaction.TransactionContext;
import com.yulinlin.data.core.transaction.TransactionContext.CacheInvalidation;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Set;

/**
 * {@link RouteSession} 的写后缓存失效：根据写请求计算失效范围；
 * 事务外立即失效，事务内登记到当前层，由事务提交后统一执行（嵌套层成功时合并到外层）。
 */
@Slf4j
final class WriteCacheInvalidator {

    /** 批量写入超过这个数量时不再逐条描述，直接整表分区失效。 */
    static final int MAX_ROW_CHANGES = 1000;

    private WriteCacheInvalidator() {
    }

    /** 缓存不可用或请求不需要清理时返回 null。 */
    static CacheInvalidation resolve(QueryCache cache, boolean clearOnWrite, EntitySession session, ExecuteRequest<?> request) {
        if (!cache.available() || !request.shouldClearCache(clearOnWrite)) return null;
        CacheInvalidation pending = new CacheInvalidation();
        pending.namespaces.addAll(CacheNamespaceResolver.resolve(
                session.getClass(), session.group(), request.getFromClass(),
                request.getWrappers(), request.getCacheNamespaces()));
        if (pending.namespaces.isEmpty()) {
            pending.all = true;
            log.warn("无法识别写操作的缓存命名空间，提交成功后将清理全部查询缓存");
        } else if (pending.namespaces.size() != 1 || request.getWrappers().isEmpty()
                || request.getWrappers().size() > MAX_ROW_CHANGES) {
            pending.namespaces.forEach(pending::addPartitionTable);
        } else {
            CacheNamespace namespace = pending.namespaces.iterator().next();
            for (com.yulinlin.data.core.node.INode wrapper : request.getWrappers()) {
                CacheRowChange change = session instanceof AbstractSession abstractSession
                        ? CachePartitionResolver.change(namespace, wrapper,
                                field -> abstractSession.cacheSupport().cacheColumn(request.getFromClass(), field),
                                abstractSession.cacheSupport()::cachePartitionValue).orElse(null)
                        : CachePartitionResolver.change(namespace, wrapper,
                                java.util.function.Function.identity(), java.util.function.Function.identity()).orElse(null);
                if (change == null) {
                    pending.addPartitionTable(namespace);
                    break;
                }
                pending.addRowChange(change);
            }
        }
        return pending;
    }

    /** context 为 null 表示不在事务中，立即失效。 */
    static void schedule(QueryCache cache, TransactionContext context, CacheInvalidation invalidation) {
        if (invalidation == null || invalidation.empty()) return;
        if (context == null) invalidation.apply(cache);
        else context.frame().invalidations.computeIfAbsent(cache, ignored -> new CacheInvalidation()).merge(invalidation);
    }

    /** 清理目标实体的整个命名空间，供独立维护事务提交后使用。 */
    static void invalidateEntity(QueryCache cache, EntitySession target, Class<?> entityClass) {
        if (!cache.available()) return;
        var namespaces = CacheNamespaceResolver.resolve(target.getClass(), target.group(), entityClass,
                List.of(), Set.of());
        cache.invalidate(namespaces);
    }
}
