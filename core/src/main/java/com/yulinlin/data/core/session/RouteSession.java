package com.yulinlin.data.core.session;

import com.yulinlin.data.core.anno.JoinCluster;
import com.yulinlin.data.core.anno.JoinSession;
import com.yulinlin.data.core.cache.NoOpQueryCache;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.exception.NoticeException;
import com.yulinlin.data.core.filter.IFilterManager;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.queue.WriteQueueManager;
import com.yulinlin.data.core.request.BaseRequest;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.transaction.TransactionListener;
import com.yulinlin.data.core.transaction.TransactionContext;
import com.yulinlin.data.core.transaction.TransactionContext.CacheInvalidation;
import com.yulinlin.data.lang.reflection.AnnotationUtil;
import com.yulinlin.data.lang.util.Page;
import com.yulinlin.data.lang.util.StringUtil;
import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadCounter;
import com.yulinlin.data.lang.context.ThreadCounters;
import com.yulinlin.data.lang.context.ThreadFlag;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import java.util.function.Consumer;

@Builder
@Slf4j
public class RouteSession extends RegisterSession implements TransactionSession {


    private EntityProxyService proxyService;


    @Builder.Default
    private IFilterManager filterManager = IFilterManager.NONE;

    @Builder.Default
    private List<TransactionListener> transactionListeners = List.of();

    private boolean transactionLog;

    private WriteQueueManager writeQueueManager;

    /** 路由只用它协调写后失效，不再为具体 Session 注入缓存。 */
    @Builder.Default
    private QueryCache queryCache = NoOpQueryCache.INSTANCE;

    public void setQueryCache(QueryCache queryCache) {
        this.queryCache = queryCache == null ? NoOpQueryCache.INSTANCE : queryCache;
    }

    protected QueryCache queryCache() { return queryCache; }

    /** Selected cache provider's write-clear policy; individual requests may override it. */
    @Builder.Default
    private boolean clearOnWrite = true;

    private final ThreadCounter annotatedSessionDepth = ThreadContexts.counter("RouteSession.annotatedSessionDepth");
    private final ThreadFlag consumingRows = ThreadContexts.flag("RouteSession.consumingRows");

    /** 事务协调（开启、登记、嵌套保存点、顺序提交、回滚）；只是拆出的代码位置，语义不变。 */
    private final RouteTransactionCoordinator transactions = new RouteTransactionCoordinator(this);

    void checkNotConsumingRows() {
        if (consumingRows.isSet())
            throw new IllegalStateException("selectEach 消费者内不能重入 ORM 查询、写入或事务操作；请在消费结束后执行");
    }

    private TransactionContext context() {
        return transactions.context();
    }

    List<TransactionListener> transactionListeners() { return transactionListeners; }
    boolean transactionLogEnabled() { return transactionLog; }

    public void setTransactionListeners(List<TransactionListener> listeners) { transactionListeners = List.copyOf(listeners); }
    public void setTransactionLog(boolean enabled) { transactionLog = enabled; }
    @Override public boolean isOpenTransaction() { return context() != null; }
    protected int transactionDepth() { return transactions.depth(); }
    public final Object transactionIdentity() { return context(); }
    public final boolean isOutermostTransaction() { return transactionDepth() == 1; }
    @Override public void setRollbackOnly() { transactions.setRollbackOnly(); }
    @Override public boolean isRollbackOnly() { return transactions.isRollbackOnly(); }

    @Override public void startTransaction() { transactions.start(); }

    @Override protected EntitySession enlist(EntitySession session) { return transactions.enlist(session); }

    @Override protected EntitySession resolveSession(String group, JoinCluster cluster) {
        var context = context();
        if (context != null) {
            EntitySession bound = context.session(group);
            if (bound != null) return bound;
        }
        return super.resolveSession(group, context == null ? cluster : JoinCluster.master);
    }
    @Override public void clear() { /* 活动事务的连接和节点保持固定。 */ }

    @Override public void commitTransaction() { transactions.commit(); }

    @Override public void rollbackTransaction() { transactions.rollback(); }

    public void afterCommit(Runnable action) { transactions.afterCommit(action); }

    private record PreparedRequest(EntitySession session, BaseRequest<?> request, int routeDepth) {
    }

    private void applyEntityRoute(BaseRequest request) {
        Class<?> fromClass = request.getFromClass();
        if (fromClass != null && fromClass != Object.class && StringUtil.isNull(request.getSession())
                && !hasAnnotatedSession()) {
            JoinSession joinDataSource = AnnotationUtil.findAnnotation(fromClass, JoinSession.class);
            if (joinDataSource != null) {
                request.setSession(joinDataSource.value());
                request.setCluster(joinDataSource.cluster());
            }
        }
    }

    /** 在调用线程固定后台写入的数据源组；复用实体注解、选库作用域和默认组规则。 */
    public String resolveWriteGroup(Class<?> fromClass, String group) {
        ExecuteRequest<?> request = ExecuteRequest.ofInsert(fromClass);
        request.setSession(group);
        applyEntityRoute(request);
        return session(request).group();
    }


    /** SQL、缓存 Key 和失效范围都只读取过滤后的请求；不通过 Request 标记猜测入栈次数。 */
    private PreparedRequest before(BaseRequest<?> original) {
        checkNotConsumingRows();
        Objects.requireNonNull(original, "request");
        applyEntityRoute(original);
        EntitySession session = session(original);
        pushSession(session);
        int routeDepth = 1;
        try {
            BaseRequest<?> request = Objects.requireNonNull(original instanceof QueryRequest<?> query
                            ? filterManager.beforeQuery(session.group(), query)
                            : filterManager.beforeWrite(session.group(), (ExecuteRequest<?>) original),
                    "before 过滤器不能返回 null 请求");
            if (original instanceof ExecuteRequest<?> write) {
                if (!(request instanceof ExecuteRequest<?> replacement))
                    throw new IllegalStateException("写入过滤器必须返回 ExecuteRequest");
                replacement.inheritExecutionOptions(write);
            } else if (original instanceof QueryRequest<?> query) {
                if (!(request instanceof QueryRequest<?> replacement))
                    throw new IllegalStateException("查询过滤器必须返回 QueryRequest");
                replacement.inheritExecutionOptions(query);
            } else {
                throw new IllegalArgumentException("不支持的请求类型: " + original.getClass().getName());
            }
            if (request.getSession() == null || request.getSession().isBlank()) request.setSession(session.group());
            if (request.getCluster() == null) request.setCluster(session.cluster());
            if (!Objects.equals(session.group(), request.getSession()) || session.cluster() != request.getCluster()) {
                session = session(request);
                pushSession(session);
                routeDepth++;
            }
            // 初选节点可能被租户/路由过滤器替换，只登记最终执行的节点。
            return new PreparedRequest(enlist(session), request, routeDepth);
        } catch (RuntimeException | Error error) {
            while (routeDepth-- > 0) popSession();
            throw error;
        }
    }

    private void release(PreparedRequest prepared) {
        for (int i = 0; i < prepared.routeDepth(); i++) popSession();
    }

    /** 只增强实体行，不替换 List/Page 或改写 count、分页 total。 */
    private void afterRows(EntitySession session, QueryRequest<?> request, Object result) {
        if (result instanceof Page<?> page) result = page.getList();
        if (result instanceof List<?> rows) {
            for (Object row : rows) {
                if (row != null) filterManager.afterRow(session.group(), request, row);
            }
        }
    }


    private  <E> E execute(BaseRequest request){
        checkNotConsumingRows();
        ExecuteRequest<?> original = (ExecuteRequest<?>) request;
        if (original.isQueued() && isOpenTransaction()) {
            throw new NoticeException("Delayed write queue cannot be used inside an active transaction. 请在事务外调用 queue()。");
        }

        PreparedRequest prepared = before(original);

        try {
            ExecuteRequest<?> req = (ExecuteRequest<?>) prepared.request();
            if (req.isQueued()) {
                if (isOpenTransaction())
                    throw new NoticeException("延迟写队列必须在事务外调用，请在事务外调用 queue()。");
                if (prepared.session().isOpenTransaction()) {
                    throw new NoticeException("Delayed write queue cannot use a session with an active transaction. 请在事务外调用 queue()。");
                }
                if (writeQueueManager == null) {
                    throw new IllegalStateException("Write queue is not configured");
                }
                return (E) Integer.valueOf(writeQueueManager.submit(prepared.session(), req));
            }
            return (E) executeNow(prepared.session(), req, false);

        }finally {
            release(prepared);
        }

    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private Integer executeNow(EntitySession session, ExecuteRequest<?> request, boolean delayed) {
        return executeNow(session, request, delayed, false);
    }

    /**
     * 重放已完成业务加工的写节点。仅供内部数据同步等适配器使用：
     * 不执行 before/after，不补充业务默认值；仍参与路由事务、缓存失效及数据源日志。
     * 调用方必须持有独立节点快照，明确指定目标组；不能传入延迟队列请求。
     */
    public Integer replayWrite(String targetGroup, ExecuteRequest<?> request) {
        Objects.requireNonNull(request, "request");
        if (targetGroup == null || targetGroup.isBlank())
            throw new IllegalArgumentException("重放请求必须指定目标数据源");
        if (request.isQueued()) throw new IllegalArgumentException("重放请求不能再次进入延迟队列");
        if (request.getRequestType() != RequestType.insert && request.getRequestType() != RequestType.update
                && request.getRequestType() != RequestType.delete)
            throw new IllegalArgumentException("重放入口仅支持写请求");
        request.setSession(targetGroup);
        request.setCluster(JoinCluster.master);
        EntitySession target = session(targetGroup, JoinCluster.master);
        pushSession(target);
        try {
            return executeNow(target, request, false, true);
        } finally {
            popSession();
        }
    }

    /** 独立维护事务已经提交后，清理目标实体命名空间；不用于代替普通写请求失效流程。 */
    public void invalidateMaintenanceCache(EntitySession target, Class<?> entityClass) {
        WriteCacheInvalidator.invalidateEntity(queryCache(), target, entityClass);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private Integer executeNow(EntitySession session, ExecuteRequest<?> request, boolean delayed, boolean replay) {
        if (!isOpenTransaction()) {
            if (session.supportsTransactions() && !request.isBatch())
                return transaction(() -> executeNow(session, request, delayed, replay));
            return executeIndependent(session, request, delayed, replay);
        }
        TransactionContext context = TransactionContext.current();
        boolean executing = false;
        try {
            enlist(session);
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
                filterManager.afterWrite(session.group(), request, affected);
                return affected;
            }
            try {
                filterManager.afterWrite(session.group(), request, affected);
                return affected;
            } catch (RuntimeException error) {
                // 不能仅因通知失败而重试已经执行的 Node，避免计数、自增等业务重复写入。
                log.error("延迟写执行成功，但写后过滤器执行失败", error);
                return affected;
            }
        } catch (RuntimeException | Error error) {
            // 执行错误由 Session 判断资源是否仍可提交，不覆盖 JDBC 的语句级错误策略。
            if (!executing && TransactionContext.current() == context) {
                try { setRollbackOnly(); }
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
                filterManager.afterWrite(session.group(), request, affected);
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

    private int executeQueued(EntitySession session, ExecuteRequest<?> request) {
        pushSession(session);
        try {
            return executeNow(session, request, true);
        } finally {
            popSession();
        }
    }

    public void setWriteQueueManager(WriteQueueManager writeQueueManager) {
        this.writeQueueManager = writeQueueManager;
        if (writeQueueManager != null) writeQueueManager.setExecutor(this::executeQueued);
    }

    public void setClearOnWrite(boolean clearOnWrite) {
        this.clearOnWrite = clearOnWrite;
    }

    private CacheInvalidation resolveInvalidation(EntitySession session, ExecuteRequest<?> request) {
        return WriteCacheInvalidator.resolve(queryCache(), clearOnWrite, session, request);
    }

    private void scheduleInvalidation(CacheInvalidation invalidation) {
        if (invalidation == null || invalidation.empty()) return;
        WriteCacheInvalidator.schedule(queryCache(), context(), invalidation);
    }


    /** 按实体类型统计的查询重入深度，防止关联加载无限递归。 */
    private static final ThreadCounters<Class<?>> queryDepth = ThreadContexts.counters("RouteSession.queryDepth");

    public static int deep = 6;

    @SuppressWarnings("unchecked")
    private <E> E executeList(QueryRequest<?> req, RequestType requestType) {
        // Keep the recursion guard for raw SQL, without requiring an entity or changing the request.
        Class<?> depthKey = req.getFromClass() == null ? Object.class : req.getFromClass();
        if (queryDepth.get(depthKey) >= deep)
            throw new NoticeException("递归查询深度超过" + deep + ",请使用懒加载:"
                    + (depthKey == Object.class ? "自定义SQL" : depthKey.getName()));
        queryDepth.increment(depthKey);
        PreparedRequest prepared = null;
        try {
            prepared = before(req);
            QueryRequest<?> request = (QueryRequest<?>) prepared.request();
            boolean diagnostic = requestType == RequestType.explain || requestType == RequestType.explainCount;
            if (!diagnostic && requestType != RequestType.count && proxyService != null
                    && proxyService.requiresTransaction(request) && !isOpenTransaction())
                throw new NoticeException("Entity auto-update query requires an active transaction. 请开启事务。");
            EntitySession session = prepared.session();
            Object data = switch (requestType) {
                case select -> session.select((QueryRequest) request);
                case page -> session.page((QueryRequest) request);
                case group -> session.group((QueryRequest) request);
                case count -> session.count((QueryRequest) request);
                case explain -> session.explain(request);
                case explainCount -> session.explainCount(request);
                default -> throw new IllegalArgumentException("Not a query: " + requestType);
            };
            // Plans retain native rows; entity-result filters and proxies do not apply to diagnostics.
            if (diagnostic) return (E) data;
            afterRows(session, request, data);
            return (E) data;
        } finally {
            queryDepth.decrement(depthKey);
            if (prepared != null) release(prepared);
        }
    }

    public <E> Integer insert(ExecuteRequest<E> request) {
        return execute(request);



    }


    public <E> Integer update(ExecuteRequest<E> request) {
        return execute(request);


    }


    public <E> Integer delete(ExecuteRequest<E> request) {
        return execute(request);


    }

    public <E> Page<E> page(QueryRequest<E> request) {
        return executeList(request,RequestType.page);
    }

    public List<Map<String, Object>> explain(QueryRequest<?> request) {
        return executeList(request, RequestType.explain);
    }

    public List<Map<String, Object>> explainCount(QueryRequest<?> request) {
        return executeList(request, RequestType.explainCount);
    }

    public <E> List<E> select(QueryRequest<E> request) {
        return executeList(request,RequestType.select);
    }

    /** Plain-row consumption retains request filters/routing but never runs whole-result after filters. */
    public <E> long selectEach(QueryRequest<E> request, Consumer<? super E> consumer) {
        checkNotConsumingRows();
        Objects.requireNonNull(consumer, "consumer");
        Objects.requireNonNull(request, "request").validateSelectEach();
        PreparedRequest prepared = before(request);
        try {
            var actual = (QueryRequest<E>) prepared.request();
            actual.validateSelectEach();
            filterManager.checkSelectEach(prepared.session().group(), actual);
            return prepared.session().selectEach(actual, row -> {
                try (var ignored = consumingRows.open()) {
                    filterManager.afterRow(prepared.session().group(), actual, row);
                    consumer.accept(row);
                }
            });
        } finally { release(prepared); }
    }


    public <E> Integer count(QueryRequest<E> request) {
        return executeList(request, RequestType.count);
    }


    public <E> List<E> group(QueryRequest<E> request) {
        return executeList(request,RequestType.group);


    }

    public  <E> E getLazyProxy(E data){
        return (E)proxyService.getLazyProxy(data);
   }


  public   <E>  List<E> getLazyProxy(List<E> data) {
      return (List<E>)proxyService.getLazyProxyList(data);
  }

    public  <E> E getSyncProxy(E data){
        return (E) proxyService.getSyncProxy(data);

    }

    /** 透明转发 callable 抛出的受检异常，不包装。 */
    @lombok.SneakyThrows
    public <E> E callable(String code, Callable<E> callable){
        pushSession(code);
        try {
            E val =  callable.call();
            return val;
        }finally {
            popSession();
        }

    }


    private EntitySession session(BaseRequest request){
        EntitySession session = selectSession(request.getSession(),request.getCluster());
        request.setSession(session.group());
        request.setCluster(session.cluster());
        return session;
    }

    public   <E> List<E> getSyncProxy(List<E> data){
        return (List<E>) proxyService.getSyncProxyList(data);
    }


    public <V> V transaction(Callable<V> callable){
        return transaction(callable, error -> true);
    }

    /**
     * 带超时的事务。事务内每条 JDBC 语句执行前按剩余时间设置查询超时；时间用完后的语句直接失败，事务回滚。
     * 嵌套使用时取所有层中最早的截止时间，内层结束后恢复外层的截止时间。
     */
    public <V> V transaction(Callable<V> callable, java.time.Duration timeout){
        return transaction(callable, error -> true, timeout);
    }

    /** 注解兼容层复用同一事务执行器，仅传入显式异常回滚规则。 */
    public <V> V transaction(Callable<V> callable, Predicate<Throwable> rollbackRule) {
        return transaction(callable, rollbackRule, null);
    }

    /** 事务模板：业务受检异常原样抛出，回滚规则按原始异常类型判定，不能包装。 */
    public <V> V transaction(Callable<V> callable, Predicate<Throwable> rollbackRule, java.time.Duration timeout) {
        return transactions.run(callable, rollbackRule, timeout);
    }

    /** Enters a route selected by {@link JoinSession}; method-level routing outranks entity metadata. */
    public void pushAnnotatedSession(String code, JoinCluster cluster) {
        pushSession(code, cluster);
        annotatedSessionDepth.increment();
    }

    /** Leaves the most recent annotation-selected route and restores the enclosing route. */
    public void popAnnotatedSession() {
        if (annotatedSessionDepth.get() <= 0) throw new IllegalStateException("No @JoinSession route to leave");
        try {
            popSession();
        } finally {
            annotatedSessionDepth.decrement();
        }
    }

    private boolean hasAnnotatedSession() {
        return annotatedSessionDepth.get() > 0;
    }



}
