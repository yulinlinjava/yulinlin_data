package com.yulinlin.data.core.session;

import com.yulinlin.data.core.anno.JoinCluster;
import com.yulinlin.data.core.exception.OrmException;
import com.yulinlin.data.core.transaction.TransactionContext;
import com.yulinlin.data.core.transaction.TransactionContext.Frame;
import com.yulinlin.data.core.transaction.TransactionLog;

import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Predicate;

/**
 * {@link RouteSession} 的事务协调：简单多数据源事务，不是两阶段提交。
 * <ul>
 *     <li>每个数据源组在一个事务中只登记一个 master 节点，按首次访问顺序登记；</li>
 *     <li>嵌套范围用各会话的保存点实现；</li>
 *     <li>提交按登记顺序依次进行，某个失败时其后未提交的会话回滚，已提交的无法撤销；</li>
 *     <li>不支持事务的会话（Elasticsearch 等）不登记，请求立即执行；</li>
 *     <li>afterCommit 回调和写后缓存失效在提交之后执行。</li>
 * </ul>
 * 只从 RouteSession 拆出代码位置，事务状态仍保存在 {@link TransactionContext}；
 * 可覆盖的公开方法（开启、提交、回滚、isRollbackOnly）仍经由 RouteSession 调用。
 */
final class RouteTransactionCoordinator {

    private final RouteSession route;

    RouteTransactionCoordinator(RouteSession route) {
        this.route = route;
    }

    TransactionContext context() {
        TransactionContext context = TransactionContext.current();
        if (context != null && context.route != route) throw new OrmException("同一事务不能混用不同 RouteSession");
        return context;
    }

    int depth() { var context = context(); return context == null ? 0 : context.depth(); }

    void setRollbackOnly() { var context = context(); if (context != null) context.frame().rollbackOnly = true; }

    boolean isRollbackOnly() {
        var context = context();
        return context != null && (context.rollbackOnly || context.frame().rollbackOnly
                || context.sessions.stream().anyMatch(EntitySession::isRollbackOnly));
    }

    void start() {
        route.checkNotConsumingRows();
        TransactionContext context = context();
        if (context == null) {
            context = new TransactionContext(route, route.transactionLogEnabled());
            TransactionContext.bind(context);
            txLog(context, "事务开启");
            try { for (var listener : route.transactionListeners()) listener.startTransaction(); }
            catch (Throwable error) {
                context.fail(error);
                finish(context, true);
            }
            return;
        }
        if (context.closing || route.isRollbackOnly()) throw new OrmException("当前事务不能再开启嵌套范围");
        // 外层待写数据先落到保存点之前；创建失败不进入内层。
        if (context.proxyChanges() != null) context.proxyChanges().flush();
        Frame frame = new Frame();
        if (context.proxyChanges() != null) frame.proxySnapshot = context.proxyChanges().snapshot();
        for (EntitySession session : context.sessions) frame.savepoints.put(session, session.createSavepoint());
        context.frames.addLast(frame);
        txLog(context, "嵌套事务开启");
    }

    EntitySession enlist(EntitySession session) {
        TransactionContext context = context();
        if (context == null) return session;
        // Elasticsearch 等没有事务：不登记，请求立即执行，事务回滚时不会撤销
        if (!session.supportsTransactions()) return session;
        if (context.sessions.contains(session)) return session;
        EntitySession bound = context.session(session.group());
        if (bound != null) throw new OrmException("同一事务中数据源组 " + session.group() + " 只能使用一个节点");
        if (session.cluster() != JoinCluster.master) throw new OrmException("ORM 事务只能绑定 master 节点");
        if (session.isOpenTransaction()) throw new OrmException("Session 已有独立资源事务，请统一使用 RouteSession.transaction");
        if (context.closing) throw new OrmException("事务正在结束，不能再登记数据源：" + session.group());
        context.sessions.add(session);
        try {
            session.startTransaction();
            boolean first = true;
            for (Frame frame : context.frames) {
                if (first) first = false;
                else frame.savepoints.put(session, session.createSavepoint());
            }
            txLog(context, "事务登记数据源 " + TransactionLog.token(session.group()));
            return session;
        } catch (Throwable error) {
            context.rollbackOnly = true;
            throw error;
        }
    }

    void commit() {
        route.checkNotConsumingRows();
        TransactionContext context = context();
        if (context == null) throw new OrmException("没有可提交的 ORM 事务");
        if (context.depth() == 1) { finish(context, false); return; }
        Frame frame = context.frame();
        try {
            if (route.isRollbackOnly()) throw new OrmException("当前嵌套范围只能回滚");
            if (context.proxyChanges() != null) context.proxyChanges().flush();
            if (route.isRollbackOnly()) throw new OrmException("当前嵌套范围只能回滚");
            for (var e : frame.savepoints.entrySet()) e.getKey().releaseSavepoint(e.getValue());
        } catch (Throwable error) {
            try { rollbackNested(context, frame); }
            catch (Throwable cleanup) { if (cleanup != error) error.addSuppressed(cleanup); }
            throw error;
        }
        context.frames.removeLast();
        context.frame().merge(frame);
        txLog(context, "嵌套事务成功，等待外层提交");
    }

    void rollback() {
        route.checkNotConsumingRows();
        TransactionContext context = context();
        if (context == null) throw new OrmException("没有可回滚的 ORM 事务");
        if (context.depth() == 1) finish(context, true);
        else rollbackNested(context, context.frame());
    }

    /** 原样抛出回滚过程中的首个失败（驱动异常或业务异常），保持调用方看到的异常类型不变。 */
    @lombok.SneakyThrows
    private void rollbackNested(TransactionContext context, Frame frame) {
        Throwable failure = null;
        try {
            var entries = new ArrayList<>(frame.savepoints.entrySet());
            for (int i = entries.size() - 1; i >= 0; i--) {
                try { entries.get(i).getKey().rollbackToSavepoint(entries.get(i).getValue()); }
                catch (Throwable error) {
                    context.rollbackOnly = true;
                    if (failure == null) failure = error; else if (failure != error) failure.addSuppressed(error);
                }
            }
        } catch (Throwable error) { if (failure == null) failure = error; context.rollbackOnly = true; }
        try {
            if (context.proxyChanges() != null) context.proxyChanges().restore(frame.proxySnapshot);
        } catch (Throwable error) {
            context.rollbackOnly = true;
            if (failure == null) failure = error; else if (failure != error) failure.addSuppressed(error);
        } finally {
            context.frames.removeLast();
        }
        if (failure != null) {
            context.transactionLog().error("嵌套事务回滚失败", "depth=" + context.depth(), failure);
            context.fail(failure);
            throw failure;
        }
        txLog(context, "嵌套事务已回滚");
    }

    private void finish(TransactionContext context, boolean requestedRollback) {
        context.closing = true;
        Frame frame = context.frame();
        try {
            if (!requestedRollback && !route.isRollbackOnly()) {
                for (var listener : route.transactionListeners()) listener.commitTransaction();
                if (context.proxyChanges() != null) context.proxyChanges().flush();
                context.beforeCommitDone = true;
            }
            if (requestedRollback || route.isRollbackOnly()) {
                if (!requestedRollback) context.fail(new OrmException("事务已失效或标记回滚，不能提交"));
                rollbackResources(context);
            } else {
                context.commitAttempted = true;
                // 按登记顺序依次提交；某个提交失败时，之后未提交的会话由 rollbackResources 回滚
                var committedGroups = new ArrayList<String>();
                for (EntitySession session : context.sessions) {
                    try {
                        session.commitTransaction();
                        committedGroups.add(session.group());
                    } catch (Throwable error) {
                        if (!committedGroups.isEmpty())
                            error.addSuppressed(new OrmException("数据源 " + committedGroups + " 已提交，无法撤销；"
                                    + session.group() + " 及之后登记的数据源将回滚"));
                        throw error;
                    }
                }
                context.committed = true;
                txLog(context, "事务提交完成");
            }
        } catch (Throwable error) {
            context.fail(error);
            rollbackResources(context);
        } finally {
            if (context.proxyChanges() != null) context.attempt(context.proxyChanges()::close);
            context.completed = true;
            context.frames.clear();
            TransactionContext.unbind(context);
            for (var listener : route.transactionListeners()) context.attempt(listener::afterCompletion);
        }
        // 提交结果未知时也失效缓存，但只在确定提交成功时发成功通知。
        if (context.commitAttempted) frame.invalidations.forEach((cache, changes) -> context.attempt(() -> changes.apply(cache)));
        if (context.committed) {
            for (var listener : route.transactionListeners()) context.attempt(listener::afterCommit);
            frame.afterCommitTasks.forEach(context::attempt);
        }
        context.throwIfFailed();
    }

    private void rollbackResources(TransactionContext context) {
        for (var listener : route.transactionListeners()) context.attempt(listener::rollbackTransaction);
        if (context.proxyChanges() != null) context.attempt(context.proxyChanges()::rollback);
        for (int i = context.sessions.size() - 1; i >= 0; i--) {
            EntitySession session = context.sessions.get(i);
            if (session.isOpenTransaction()) context.attempt(session::rollbackTransaction);
        }
        txLog(context, "事务回滚处理结束");
    }

    void afterCommit(Runnable action) {
        var context = context();
        if (context == null || context.beforeCommitDone || context.completed) throw new OrmException("afterCommit 需要活动 ORM 事务");
        context.frame().afterCommitTasks.add(Objects.requireNonNull(action, "action"));
    }

    private static void txLog(TransactionContext context, String message) {
        context.transactionLog().info(message, "depth=" + context.depth() + " group="
                + (context.sessions.isEmpty() ? "unbound" : String.join(",", context.sessions.stream()
                        .map(s -> TransactionLog.token(s.group())).toList()))
                + " rollbackOnly=" + context.rollbackOnly);
    }

    /** 事务模板：业务受检异常原样抛出，回滚规则按原始异常类型判定，不能包装。 */
    @lombok.SneakyThrows
    <V> V run(Callable<V> callable, Predicate<Throwable> rollbackRule, java.time.Duration timeout) {
        Objects.requireNonNull(callable, "callable");
        Objects.requireNonNull(rollbackRule, "rollbackRule");
        if (timeout != null && (timeout.isNegative() || timeout.isZero()))
            throw new IllegalArgumentException("事务超时必须大于 0");
        route.startTransaction();
        TransactionContext context = context();
        Frame frame = context.frame();
        if (timeout != null) {
            frame.timed = true;
            frame.deadlineNanos = System.nanoTime() + timeout.toNanos();
        }
        int depth = context.depth();
        V value;
        try {
            value = callable.call();
            if (context() != context || context.frame() != frame)
                throw new OrmException("transaction 回调内的手动事务未按嵌套顺序配对");
        } catch (Throwable error) {
            try {
                if (context() == context && context.depth() >= depth) {
                    if (context.frame() != frame) {
                        context.rollbackOnly = true;
                        while (context() == context && context.depth() >= depth) {
                            try { route.rollbackTransaction(); }
                            catch (Throwable cleanup) { if (cleanup != error) error.addSuppressed(cleanup); }
                        }
                    } else {
                        boolean rollback = true;
                        try { rollback = rollbackRule.test(error); }
                        catch (Throwable ruleFailure) { if (ruleFailure != error) error.addSuppressed(ruleFailure); }
                        if (rollback) route.rollbackTransaction();
                        else route.commitTransaction();
                    }
                }
            } catch (Throwable cleanup) {
                if (cleanup != error) error.addSuppressed(cleanup);
            }
            throw error;
        }
        // 提交后回调失败不能再次回滚已结束的范围或外层事务。
        route.commitTransaction();
        return value;
    }
}
