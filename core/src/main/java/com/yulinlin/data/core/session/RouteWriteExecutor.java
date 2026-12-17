package com.yulinlin.data.core.session;

import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.transaction.TransactionContext;
import com.yulinlin.data.core.transaction.TransactionContext.CacheInvalidation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link RouteSession} 的写入路径：事务内写、独立写、延迟队列写和重放，以及写后缓存失效的登记。
 * 路由、过滤器的 before 阶段和事务协调仍由 RouteSession 负责；这里只是拆出的代码位置，语义不变。
 */
final class RouteWriteExecutor {

    /** 沿用 RouteSession 的日志名，已有的日志级别配置保持有效。 */
    private static final Logger log = LoggerFactory.getLogger(RouteSession.class);

    private final RouteSession owner;

    RouteWriteExecutor(RouteSession owner) {
        this.owner = owner;
    }

    Integer executeNow(EntitySession session, ExecuteRequest<?> request, boolean delayed) {
        return executeNow(session, request, delayed, false);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    Integer executeNow(EntitySession session, ExecuteRequest<?> request, boolean delayed, boolean replay) {
        if (!owner.isOpenTransaction()) {
            if (session.supportsTransactions() && !request.isBatch())
                return owner.transaction(() -> executeNow(session, request, delayed, replay));
            return executeIndependent(session, request, delayed, replay);
        }
        TransactionContext context = TransactionContext.current();
        boolean executing = false;
        try {
            owner.enlist(session);
            CacheInvalidation invalidation = resolveInvalidation(session, request);
            // 失败的批次也可能已有部分写入；业务捕获异常后提交时仍需失效缓存。
            scheduleInvalidation(invalidation);
            executing = true;
            Integer affected = switch (request.getRequestType()) {
                case insert -> session.insert((ExecuteRequest) request);
                case delete -> session.delete((ExecuteRequest) request);
                case update -> session.update((ExecuteRequest) request);
                default -> throw new IllegalArgumentException("Not a write request: " + request.getRequestType());
            };
            executing = false;
            if (affected == null) return null;
            if (replay) {
                return affected;
            }
            if (!delayed) {
                owner.filterManager().afterWrite(session.group(), request, affected);
                return affected;
            }
            try {
                owner.filterManager().afterWrite(session.group(), request, affected);
                return affected;
            } catch (RuntimeException error) {
                // 不能仅因通知失败而重试已经执行的 Node，避免计数、自增等业务重复写入。
                log.error("延迟写执行成功，但写后过滤器执行失败", error);
                return affected;
            }
        } catch (RuntimeException | Error error) {
            // 执行错误由 Session 判断资源是否仍可提交，不覆盖 JDBC 的语句级错误策略。
            if (!executing && TransactionContext.current() == context) {
                try { owner.setRollbackOnly(); }
                catch (Throwable cleanup) { if (cleanup != error) error.addSuppressed(cleanup); }
            }
            throw error;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private Integer executeIndependent(EntitySession session, ExecuteRequest<?> request, boolean delayed, boolean replay) {
        CacheInvalidation invalidation = resolveInvalidation(session, request);
        try {
            Integer affected = switch (request.getRequestType()) {
                case insert -> session.insert((ExecuteRequest) request);
                case update -> session.update((ExecuteRequest) request);
                case delete -> session.delete((ExecuteRequest) request);
                default -> throw new IllegalArgumentException("Not a write request: " + request.getRequestType());
            };
            if (affected == null || replay) return affected;
            try {
                owner.filterManager().afterWrite(session.group(), request, affected);
                return affected;
            }
            catch (RuntimeException error) {
                if (!delayed) throw error;
                log.error("独立写入已完成，但写后过滤器失败", error);
                return affected;
            }
        } finally {
            // 各任务已经全部收尾；即使部分失败，已成功的独立写入也需要失效缓存。
            try { scheduleInvalidation(invalidation); }
            catch (RuntimeException error) { log.error("独立写入完成后缓存失效失败", error); }
        }
    }

    /** 延迟写队列的执行入口：在后台线程重新压入目标 Session 后按普通写入执行。 */
    int executeQueued(EntitySession session, ExecuteRequest<?> request) {
        owner.pushSession(session);
        try {
            return executeNow(session, request, true);
        } finally {
            owner.popSession();
        }
    }

    private CacheInvalidation resolveInvalidation(EntitySession session, ExecuteRequest<?> request) {
        return WriteCacheInvalidator.resolve(owner.queryCache(), owner.clearOnWrite(), session, request);
    }

    private void scheduleInvalidation(CacheInvalidation invalidation) {
        if (invalidation == null || invalidation.empty()) return;
        WriteCacheInvalidator.schedule(owner.queryCache(), owner.currentTransaction(), invalidation);
    }
}
