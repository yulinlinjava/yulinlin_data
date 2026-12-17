package com.yulinlin.data.core.session;

import com.yulinlin.data.core.alias.AliasContent;
import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadValue;
import com.yulinlin.data.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheMissException;
import com.yulinlin.data.core.cache.CacheMode;
import com.yulinlin.data.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CacheNamespaceResolver;
import com.yulinlin.data.cache.CachePartition;
import com.yulinlin.data.core.cache.CachePartitionResolver;
import com.yulinlin.data.cache.CacheLookup;
import com.yulinlin.data.cache.CacheValueType;
import com.yulinlin.data.cache.NoOpQueryCache;
import com.yulinlin.data.core.cache.OrmCacheKeyFactory;
import com.yulinlin.data.cache.QueryCache;
import com.yulinlin.data.cache.RowScope;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.coder.ICoderManager;
import com.yulinlin.data.core.coder.IDataBuffer;
import com.yulinlin.data.core.node.INode;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.core.parse.ParseResult;
import com.yulinlin.data.core.parse.ParseType;
import com.yulinlin.data.core.parse.SimpParamsContext;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.transaction.TransactionLog;
import com.yulinlin.data.core.request.BaseRequest;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.wrapper.ICountWrapper;
import com.yulinlin.data.core.wrapper.impl.CountWrapper;
import com.yulinlin.data.core.wrapper.impl.AbstractSelectWrapper;
import com.yulinlin.data.lang.util.Page;
import com.yulinlin.data.lang.util.SegmentLock;
import com.yulinlin.data.lang.reflection.ReflectionUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public abstract class AbstractSession extends LoadBalanceSession implements EntitySession {


    private EntitySessionProperties sessionProperties = new EntitySessionProperties();

    /** 查询缓存与执行上报分别见 QueryCacheSupport、SessionExecutionReporter。 */
    private final QueryCacheSupport cacheSupport = new QueryCacheSupport(this);
    private final SessionExecutionReporter executionReporter = new SessionExecutionReporter(this);

    private IParseManager parseManager;

    private ICoderManager coderManager;

    private QueryCache cacheManager = NoOpQueryCache.INSTANCE;



    private EntityProxyService proxyService;


    /** 非 JDBC 后端的资源参与标记，不是业务事务上下文，也不表示具备服务端回滚能力。 */
    /** 非 JDBC 后端的事务参与标记：null 未参与，false 参与中，true 只能回滚。 */
    private final ThreadValue<Boolean> resourceRollbackOnly = ThreadContexts.value("AbstractSession.resourceRollbackOnly");

    /** Non-relational or externally managed sessions have no automatic table DDL by default. */
    @Override
    public List<String> createTableSql(Class<?> entityClass) {
        return List.of();
    }

    /** Non-relational or externally managed sessions require no relational schema initialization. */
    @Override
    public void initializeSchema(Collection<Class<?>> entityClasses) {
    }



    int core =  Runtime.getRuntime().availableProcessors();

    private ExecutorService threadPoolExecutor = new ThreadPoolExecutor(core,core*2,5,TimeUnit.MINUTES,new LinkedBlockingDeque<>());



    protected List bufferToBean(List<IDataBuffer> bufferList, Class clazz){



        List<Object> objects = coderManager.decodeObject(bufferList, clazz);


        return objects;
    }

    protected Object bufferToBean(IDataBuffer bufferList,Class clazz){
        return coderManager.decodeObject(bufferList,clazz);
    }







    protected   CompletableFuture<Integer> executeUpdateAsync( List<ParseResult> results,RequestType requestType){

        return CompletableFuture.supplyAsync(() -> executeUpdate(results,requestType),getThreadPoolExecutor());


    }

    protected abstract  Integer executeUpdate( List<ParseResult> list,RequestType requestType);

    protected  abstract  List<IDataBuffer> executeSelect(ParseResult request);

    protected  abstract  List<IDataBuffer> executeGroup(ParseResult request);


    protected  abstract  IDataBuffer executeCount(ParseResult request);

    /** 仅在请求实际访问后端时运行；是否开启事务由 RouteSession 决定。 */
    protected void beforeExecute(BaseRequest<?> request) { }

    protected int parallelWriteGroupCount() {
        return 4;
    }

    protected  List<List<ParseResult>> parseNodesAndGroup(
            RequestType requestType,
            Object root, List<INode> nodes, Class clazz){

        List<ParseResult> results = parseNodes(requestType, root, nodes, clazz);
        if (!supportsParallelWrites() || results.isEmpty()) return List.of(results);
        int groups = Math.min(results.size(), Math.max(1, parallelWriteGroupCount()));
        List<List<ParseResult>> value = new ArrayList<>(groups);
        int baseSize = results.size() / groups;
        int remainder = results.size() % groups;
        int offset = 0;
        for (int i = 0; i < groups; i++) {
            int end = offset + baseSize + (i < remainder ? 1 : 0);
            value.add(results.subList(offset, end));
            offset = end;
        }
        return value;
    }


    protected boolean isMapUnderscoreToCamelCase() {
        return sessionProperties.isMapUnderscoreToCamelCase();
    }

    public void setSessionProperties(EntitySessionProperties sessionProperties) {
        this.sessionProperties = java.util.Objects.requireNonNull(sessionProperties, "sessionProperties");
    }

    public EntitySessionProperties getSessionProperties() {
        return sessionProperties;
    }

    /** 写后失效需要与查询使用同一套列名和参数编码，由 WriteCacheInvalidator 通过它取得。 */
    QueryCacheSupport cacheSupport() {
        return cacheSupport;
    }

    public static int batchSize = 5*512*1024;

    protected   <T extends CacheKey> List<ParseResult> parseNodes(

            RequestType requestType,
            Object root, List<INode> nodes, Class clazz){

        if(nodes.size() < batchSize){
            return nodes.stream().map(node -> {
                ParseResult result =parseNode(requestType,root,node,clazz);
                return result;
            }).collect(Collectors.toList());
        }else {
            return nodes.parallelStream().map(node -> {
                ParseResult result =parseNode(requestType,root,node,clazz);
                return result;
            }).collect(Collectors.toList());
        }



    }

    protected   ParseResult parseNode(

            RequestType requestType,
            Object root, INode node, Class clazz){
        SimpParamsContext context = createParamsContext(requestType, root, clazz);

        ParseResult result = (ParseResult) parseManager.parse(node,context);

        return result;
    }



    protected SimpParamsContext createParamsContext(RequestType type, Object root, Class<?> sourceClass) {
        return new SimpParamsContext(type, root, coderManager.createEncoderBuffer(),
                sourceClass, isMapUnderscoreToCamelCase());
    }

    protected ParseResult parseQueryNode(RequestType type, QueryRequest<?> request, INode node) {
        if (request.getIndexHint() == null) {
            // Preserve existing parser/session extension paths for every unhinted query.
            return parseNode(type, request.getRoot(), node, request.getFromClass());
        }
        request.getIndexHint().target(node);
        var context = createParamsContext(type, request.getRoot(), request.getFromClass());
        return (ParseResult) parseManager.parse(node, context, request.getIndexHint());
    }

    protected boolean isOpenAsync(ExecuteRequest request, List<ParseResult> results){
        // The threshold is checked against the whole request, not each worker's share.
        return threadPoolExecutor != null && request.isBatch() && !results.isEmpty()
                && supportsParallelWrites();
    }

    protected <E> E executeOperation(Callable<E> callable,ParseResult result){
        // Guards run before database work and are not execution-result observers.
        // Rejections still follow this session's normal transaction failure handling.
        if (result != null) executeOperation(() -> {
            beforeExecution(List.of(result));
            return null;
        });
        if (result != null) result.setTransactionId(TransactionLog.current().id());
        long started = System.nanoTime();

        E val;
        try {
            val = executeOperation(callable);
        }catch (Throwable e){
            completedExecution(result == null ? List.of() : List.of(result), started, null, e, false);
            throw e;
        }
        completedExecution(result == null ? List.of() : List.of(result), started, null, null, false);
        return val;

    }


    /** 执行链透明传播：驱动异常（如 SQLException）原样交给事务边界和调用方，不在此包装。 */
    @lombok.SneakyThrows
    protected <E> E executeOperation(Callable<E> callable){
        try {
            return callable.call();
        }catch (Throwable e){
            try { onExecutionFailure(e); }
            catch (Throwable cleanup) { if (e != cleanup) e.addSuppressed(cleanup); }
            throw e;
        }

    }

    /** 各存储实现决定执行错误是否使资源失效；异常始终交给业务事务边界处理。 */
    protected void onExecutionFailure(Throwable error) { setRollbackOnly(); }

    /** Optional preflight of a complete operation, before any physical execution or worker submission. */
    protected void beforeExecution(List<ParseResult> requests) { }

    @Override
    public <E> Integer count(QueryRequest<E> request) {
        ICountWrapper countWrapper = null;

        if(request.getWrapper() instanceof  ICountWrapper){
            countWrapper = (ICountWrapper)request.getWrapper();
        }else {
            countWrapper = new CountWrapper(request.getWrapper());
        }

        ParseResult result = parseQueryNode(RequestType.count, request, countWrapper);


        Supplier<Integer> dataLoader = () -> {
            try {

                return executeOperation(() -> {
                    beforeExecute(request);
                    IDataBuffer buffer = executeCount(result);
                    String value = buffer.getObject("total");
                    return Integer.parseInt(value);
                },result);

            } catch (Exception e) {
                throw e;
            }
        };


        Integer val = getCacheValue(request, result,dataLoader);

        return val;
    }




    public <E> Integer  execute(ExecuteRequest<E> request,RequestType requestType) {

        Integer val = executeOperation(() -> {
            // Decide on the owner thread, inside the framework transaction context.
            boolean parallel = request.isBatch() && threadPoolExecutor != null && supportsParallelWrites();
            List<List<ParseResult>> lists = parallel
                    ? parseNodesAndGroup(requestType, request.getRoot(), request.getWrappers(), request.getFromClass())
                    : List.of(parseNodes(requestType, request.getRoot(), request.getWrappers(), request.getFromClass()));
            int rows = lists.stream().mapToInt(List::size).sum();
            if (rows > 0) beforeExecution(lists.stream().flatMap(List::stream).toList());
            if (rows > 0) beforeExecute(request);
            int total = 0;
            Throwable failure = null;
            List<CompletableFuture<Integer>> futures = new ArrayList<>();
            String transactionId = TransactionLog.current().id();
            try {
                for (List<ParseResult> results : lists) {
                    if (results.isEmpty()) continue;
                    // 解析可能运行在 parallelStream，完成日志也可能在工作线程；统一由所属线程赋值。
                    for (ParseResult result : results) result.setTransactionId(transactionId);
                    long started = System.nanoTime();
                    if (parallel && isOpenAsync(request, results)) {
                        CompletableFuture<Integer> future = executeUpdateAsync(results, requestType)
                                .whenComplete((count, error) -> logBatch(
                                        results, started, count == null ? 0 : count, unwrapCompletion(error)));
                        futures.add(future);
                    } else {
                        try {
                            int affected = executeUpdate(results, requestType);
                            total += affected;
                            logBatch(results, started, affected, null);
                        } catch (Throwable error) {
                            logBatch(results, started, 0, error);
                            throw error;
                        }
                    }
                }
            } catch (Throwable error) {
                failure = error;
            }

            // Even after a synchronous/submission/task failure, drain EVERY submitted task.
            // join() deliberately does not abandon workers when the calling thread is interrupted.
            CompletableFuture.allOf(futures.stream()
                    .map(future -> future.handle((count, error) -> null))
                    .toArray(CompletableFuture[]::new)).join();
            for (CompletableFuture<Integer> future : futures) {
                try {
                    total += future.join();
                } catch (CompletionException error) {
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    if (failure == null) failure = cause;
                    else if (failure != cause) failure.addSuppressed(cause);
                }
            }
            if (failure != null) {
                if (failure instanceof Error error) throw error;
                if (failure instanceof Exception error) throw error;
                throw new IllegalStateException(failure);
            }
            return total;
        });

        return val;
    }

    protected final <E> E getCacheValue(QueryRequest<?> request, ParseResult result, Supplier<E> callable) {
        return cacheSupport.getCacheValue(request, result, callable);
    }

    @Override
    public <E> List<E> select(QueryRequest<E> request) {




            ParseResult result = parseQueryNode(RequestType.select, request, request.getWrapper());



        Supplier<List<E>> dataLoader = () -> {

                List<IDataBuffer> buffers = executeOperation(() -> {
                    beforeExecute(request);
                    return executeSelect(result);
                }, result);
                List<E>  data = bufferToBean(buffers, request.getEntityClass());


                return data;
        };

// 使用缓存封装方法
        return enhanceQueryResults(request, getCacheValue(request, result, dataLoader));


    }

    @Override
    public <E> Page<E> page(QueryRequest<E> request) {
        Integer count = count(request);
        List<E> select = select(request);
        return Page.of(select,count);
    }

    @Override
    public <E> Integer  insert(ExecuteRequest<E> request) {
        return execute(request,RequestType.insert);
    }

    @Override
    public <E> Integer  update(ExecuteRequest<E> request) {
        return execute(request,RequestType.update);
    }

    @Override
    public <E> Integer  delete(ExecuteRequest<E> request) {
        return execute(request,RequestType.delete);
    }

    @Override
    public <E> List<E> group(QueryRequest<E> request) {
        ParseResult result = parseQueryNode(RequestType.group, request, request.getWrapper());


        Supplier<List<E>> dataLoader = () -> {
            List<IDataBuffer> buffers  =    executeOperation(() -> {
                beforeExecute(request);
                return executeGroup(result);
            },result);
            List<E>  data = bufferToBean(buffers, request.getEntityClass());
            return data;

        };


       return enhanceQueryResults(request, getCacheValue(request, result, dataLoader));
    }

    private <E> List<E> enhanceQueryResults(QueryRequest<E> request, List<E> data) {
        // Never cache transaction-bound proxies, loaded relations, or caller-owned mutable entities.
        if (request.isCache()) data = ReflectionUtil.deepClone(data);
        data = proxyService.enhance(group(), request, data);
        return data;
    }

    public ICoderManager getCoderManager() {
        return coderManager;
    }

    protected IDataBuffer createDecoderBuffer(){
        return coderManager.createDecoderBuffer();
    }

    // 具体 Session 只处理自己的资源，不创建业务上下文，也不调用事务管理器。
    // 非 JDBC 后端仅维护参与标记，确保事务内绕过查询缓存；不承诺服务端回滚能力。
    @Override public void startTransaction() {
        if (resourceRollbackOnly.get() == null) resourceRollbackOnly.set(false);
    }
    @Override public void commitTransaction() { resourceRollbackOnly.clear(); }
    @Override public void rollbackTransaction() { resourceRollbackOnly.clear(); }
    @Override public boolean isOpenTransaction() { return resourceRollbackOnly.get() != null; }
    @Override public void setRollbackOnly() {
        if (isOpenTransaction()) resourceRollbackOnly.set(true);
    }
    @Override public boolean isRollbackOnly() { return Boolean.TRUE.equals(resourceRollbackOnly.get()); }

    private void logBatch(List<ParseResult> results, long started, int affected, Throwable error) {
        executionReporter.batch(results, started, affected, error);
    }

    /** 数据库模块直接打印自己的请求格式；无需注册日志 Bean。 */
    protected void printExecution(SessionExecution execution) {
    }

    private void completedExecution(List<ParseResult> results, long started, Integer affected,
                                    Throwable error, boolean batch) {
        executionReporter.completed(results, started, affected, error, batch);
    }

    /** 工厂初始化时传入可选监听器；空列表表示不启用监听。 */
    public void setExecutionListeners(List<? extends SessionExecutionListener> listeners) {
        executionReporter.setListeners(listeners);
    }

    private static Throwable unwrapCompletion(Throwable error) {
        return SessionExecutionReporter.unwrapCompletion(error);
    }

    public void setCoderManager(ICoderManager coderManager) {
        this.coderManager = coderManager;
    }





    public void setParseManager(IParseManager parseManager) {
        this.parseManager = parseManager;
    }

    public void setThreadPoolExecutor(ThreadPoolExecutor threadPoolExecutor) {
        this.threadPoolExecutor = threadPoolExecutor;
    }


    /** 仅由工厂初始化缓存提供者，不属于 EntitySession 的执行协议。 */
    public void setQueryCache(QueryCache cacheManager) {
        this.cacheManager = cacheManager == null ? NoOpQueryCache.INSTANCE : cacheManager;
    }

    public QueryCache getCacheManager() {
        return cacheManager;
    }

    public ExecutorService getThreadPoolExecutor() {
        return threadPoolExecutor;
    }

    public IParseManager getParseManager() {
        return parseManager;
    }

    public EntityProxyService getProxyService() {
        return proxyService;
    }

    public void setProxyService(EntityProxyService proxyService) {
        this.proxyService = proxyService;
    }

    public void setCore(int core) {
        this.core = core;
    }



}
