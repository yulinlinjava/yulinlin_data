package com.yulinlin.data.jdbc.session;

import com.yulinlin.data.cache.CacheKey;
import com.yulinlin.data.core.coder.IDataBuffer;
import com.yulinlin.data.core.node.INode;
import com.yulinlin.data.core.parse.ParseResult;
import com.yulinlin.data.core.parse.ParseType;
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.wrapper.impl.CountWrapper;
import com.yulinlin.data.core.wrapper.impl.GroupWrapper;
import com.yulinlin.data.core.wrapper.impl.SelectWrapper;
import com.yulinlin.data.core.session.RequestType;
import com.yulinlin.data.core.session.TransactionSession;
import com.yulinlin.data.core.session.SessionExecution;
import com.yulinlin.data.jdbc.log.JdbcExecutionLog;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * 循环依赖解决
 */
@Slf4j
public class JdbcSession extends AbstractJdbcSession implements TransactionSession  {

    private volatile List<JdbcSqlGuard> sqlGuards = List.of();

    public void setSqlGuards(List<? extends JdbcSqlGuard> guards) {
        sqlGuards = guards == null ? List.of() : List.copyOf(guards);
    }

    @Override
    protected void beforeExecution(List<ParseResult> requests) {
        if (sqlGuards.isEmpty()) return;
        // Check every distinct template before a batch can open connections or submit workers.
        Set<String> templates = new LinkedHashSet<>();
        for (ParseResult request : requests) {
            if (request.getRequest() instanceof SqlNode node) templates.add(node.getSql());
        }
        for (String sql : templates) checkSql(sql);
    }

    private void checkSql(String sql) {
        for (JdbcSqlGuard guard : sqlGuards) guard.check(this, sql);
    }

    @Override
    protected void printExecution(SessionExecution execution) {
        JdbcExecutionLog.print(execution);
    }

    public JdbcSession(DataSource dataSource) {
        super(dataSource);
        setParseManager(new com.yulinlin.data.jdbc.sql.SqlParseManager());
    }

    /** Explicit dialect capability, independent of whether USE INDEX is implemented. */
    protected String explainPrefix() {
        throw new UnsupportedOperationException(getClass().getSimpleName() + " 不支持 explain");
    }

    /** Dialects opt in explicitly; unsupported backends must not silently materialize a list. */
    protected int selectEachFetchSize() {
        throw new UnsupportedOperationException(getClass().getSimpleName() + " 不支持 selectEach");
    }

    /** A driver may need a local cursor transaction. Never completes an enclosing ORM transaction. */
    protected AutoCloseable beginSelectEach(Connection connection) throws SQLException { return () -> { }; }

    @Override
    public <E> long selectEach(QueryRequest<E> request, Consumer<? super E> consumer) {
        Objects.requireNonNull(consumer, "consumer");
        Objects.requireNonNull(request, "request").validateSelectEach();
        int fetchSize = selectEachFetchSize();
        ParseResult parsed = parseQueryNode(RequestType.select, request, request.getWrapper());
        if (parsed.getType() != ParseType.select)
            throw new UnsupportedOperationException("selectEach 仅支持普通 SELECT 或原生查询 SQL");
        Consumer<IDataBuffer> deliver = row -> consumer.accept((E) bufferToBean(row, request.getEntityClass()));
        return executeOperation(() -> {
            beforeExecute(request);
            return withQueryConnection(connection -> {
                try (var cursorTransaction = beginSelectEach(connection)) {
                    return readSelectEachNode(connection, (SqlNode) parsed.getRequest(), fetchSize,
                            buffer -> consumeSelectEachRow(buffer, deliver));
                }
            });
        }, parsed);
    }

    @Override
    public List<Map<String, Object>> explain(QueryRequest<?> request) {
        return explain(request, false);
    }

    @Override
    public List<Map<String, Object>> explainCount(QueryRequest<?> request) {
        return explain(request, true);
    }

    private List<Map<String, Object>> explain(QueryRequest<?> request, boolean count) {
        String prefix = explainPrefix();
        INode node = request.getWrapper();
        INode source = node instanceof CountWrapper wrapper ? wrapper.getWrapper() : node;
        if (source == null || (source.getClass() != SelectWrapper.class && source.getClass() != GroupWrapper.class)) {
            throw new UnsupportedOperationException("explain 仅支持内置 SELECT/GROUP 查询及其 count；原生 SQL 请显式编写 EXPLAIN");
        }
        if (count && !(node instanceof CountWrapper)) node = new CountWrapper(node);
        RequestType type = node instanceof CountWrapper ? RequestType.count
                : node instanceof GroupWrapper ? RequestType.group : RequestType.select;
        ParseResult query = parseQueryNode(type, request, node);
        SqlNode querySql = (SqlNode) query.getRequest();
        SqlNode planSql = new SqlNode(prefix + querySql.getSql(), querySql.getList());
        ParseResult plan = new ParseResult(ParseType.explain, planSql, query.getContext());
        return executeOperation(() -> {
            beforeExecute(request);
            return withQueryConnection(connection -> executeExplainNode(connection, planSql));
        }, plan);
    }

    /** Preserve JDBC values, nulls, labels and row order without entity mapping or decoding. */
    protected List<Map<String, Object>> executeExplainNode(Connection connection, SqlNode node) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(node.getSql())) {
            applyTransactionTimeout(statement);
            for (int i = 0; i < node.getList().size(); i++) bindValue(statement, i + 1, node.getList().get(i));
            try (ResultSet rows = statement.executeQuery()) {
                ResultSetMetaData metadata = rows.getMetaData();
                int columns = metadata.getColumnCount();
                List<Map<String, Object>> result = new ArrayList<>();
                while (rows.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= columns; i++) row.put(metadata.getColumnLabel(i), rows.getObject(i));
                    result.add(row);
                }
                return result;
            }
        }
    }

    /** Framework schema maintenance only: retain DDL logging, but bypass business SQL guards.
     * Business DDL submitted through ExecuteRequest still goes through beforeExecution. */
    protected int executeSchemaSql(Statement statement, String sql) throws SQLException {
        log.info("[{}][表结构]\n{}", group(), sql);
        try {
            return statement.executeUpdate(sql);
        } catch (SQLException error) {
            log.error("[{}][表结构]执行失败\n{}", group(), sql, error);
            throw error;
        }
    }

    /** 计时日志使用的表名：@JoinTable 的 value，未声明时用类名。 */
    protected static String entityTableName(Class<?> entity) {
        var table = com.yulinlin.data.lang.reflection.AnnotationUtil.findAnnotation(
                entity, com.yulinlin.data.core.anno.JoinTable.class);
        return table != null && !table.value().isBlank() ? table.value() : entity.getSimpleName();
    }

    /**
     * 启动表结构初始化计时：统计 DDL 条数、管理表数和各表耗时，结束时打印一行汇总，
     * 用于判断启动慢是否来自表结构检查。失败时同样打印已耗时间。
     */
    protected final class SchemaInitTimer {
        private final long started = System.nanoTime();
        private final Map<String, Long> tables = new HashMap<>();
        private int managed;
        private int ddl;
        private long metadataMillis = -1;

        /** 子类位于其他包，构造器须显式 public（protected 内部类的默认构造器不可从子类 new）。 */
        public SchemaInitTimer() { }

        /** 包装 DDL 执行并计数，保留原有表结构日志。 */
        public com.yulinlin.data.jdbc.schema.SchemaSqlExecutor executor(Statement statement) {
            return sql -> {
                ddl++;
                executeSchemaSql(statement, sql);
            };
        }

        public long start() { return System.nanoTime(); }

        /** 记录一张表的处理耗时；ensureTable 返回 false（非自动建表实体）时不计入。 */
        public void table(String name, long nanoStart, boolean handled) {
            if (!handled) return;
            managed++;
            tables.merge(name, (System.nanoTime() - nanoStart) / 1_000_000, Long::sum);
        }

        public void metadata(long millis) { metadataMillis = millis; }

        public void managed(int count) { managed = count; }

        public void tableMillis(String name, long millis) { tables.merge(name, millis, Long::sum); }

        public void finish(int entities, boolean success) {
            long total = (System.nanoTime() - started) / 1_000_000;
            String slowest = tables.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(5)
                    .map(entry -> entry.getKey() + "=" + entry.getValue() + "ms")
                    .collect(java.util.stream.Collectors.joining(", "));
            String metadata = metadataMillis >= 0 ? "元数据预读 " + metadataMillis + " ms，" : "";
            if (success) {
                log.info("[{}][表结构] 初始化完成：扫描实体 {} 个，管理表 {} 张，执行 DDL {} 条，{}总耗时 {} ms；最慢：{}",
                        group(), entities, managed, ddl, metadata, total, slowest.isEmpty() ? "无" : slowest);
            } else {
                log.warn("[{}][表结构] 初始化失败：已处理表 {} 张，执行 DDL {} 条，{}已耗时 {} ms",
                        group(), managed, ddl, metadata, total);
            }
        }
    }




    // 执行链透明传播：驱动/客户端受检异常原样交给事务边界和调用方，不在此包装。
    @SneakyThrows

    protected Integer executeUpdateNode(Connection connection, List<ParseResult> list) {

        SqlNodeList nodeList = SqlNodeList.newUpdate();

        try {
            for (ParseResult result : list) nodeList.add((SqlNode) result.getRequest());
            return syncExecuteUpdateNode(connection,nodeList);
        }finally {
            nodeList.close();
        }




    }




    private int syncExecuteUpdateNode (Connection connection, SqlNodeList nodeList) throws SQLException {

        int total = 0;

        for (Map.Entry<String, List<SqlNode>> entry : nodeList.getBatch().entrySet()) {
            total+=syncExecuteUpdateNode(connection,entry.getKey(),entry.getValue());
        }
        return total;

        }
        //同步
    private int syncExecuteUpdateNode (Connection connection, String sql , List<SqlNode> nodeList) throws SQLException {

        int total = 0;
        int pending = 0;
        int batchSize = getExecuteBatchSize();
        try (  PreparedStatement preparedStatement =  connection.prepareStatement(sql)){
            applyTransactionTimeout(preparedStatement);


            for (SqlNode node : nodeList) {
                int index = 1;
                preparedStatement.clearParameters();
                if (node.getList() != null) for (Object row : node.getList()) {
                    bindValue(preparedStatement, index, row);
                    index++;
                }
                preparedStatement.addBatch();
                if (++pending == batchSize) {
                    total += executeBatch(preparedStatement);
                    pending = 0;
                }
            }
            if (pending > 0) total += executeBatch(preparedStatement);

        }


            return total;

    }

    private int executeBatch(PreparedStatement statement) throws SQLException {
        int[] counts = statement.executeBatch();
        statement.clearBatch();
        int total = 0;
        for (int count : counts) {
            if (count == Statement.EXECUTE_FAILED) {
                throw new BatchUpdateException("JDBC batch reported a failed command", counts);
            }
            // Some drivers cannot report affected rows: count one successful command, not a negative row count.
            total += count == Statement.SUCCESS_NO_INFO ? 1 : count;
        }
        return total;
    }

    /**
     * 事务设置了超时（RouteSession.transaction(callable, timeout)）时，按剩余时间设置语句的查询超时；
     * 时间已经用完则直接抛出 SQLTimeoutException，由事务资源标记为只能回滚。不在事务中或未设置超时时不做任何事。
     */
    protected void applyTransactionTimeout(Statement statement) throws SQLException {
        var context = com.yulinlin.data.core.transaction.TransactionContext.current();
        if (context == null) return;
        long remaining = context.remainingMillis();
        if (remaining == Long.MAX_VALUE) return;
        if (remaining <= 0) throw new java.sql.SQLTimeoutException("ORM 事务已超过设置的超时时间");
        statement.setQueryTimeout((int) Math.min(Integer.MAX_VALUE, Math.max(1, (remaining + 999) / 1000)));
    }

    /** Database modules may preserve a different physical representation for encoded values. */
    protected void bindValue(PreparedStatement statement, int index, Object value) throws SQLException {
        // 原生 SQL 的 null 参数：用 setNull，避免 PostgreSQL 等驱动无法推断 setObject(null) 的类型
        if (value == null) statement.setNull(index, java.sql.Types.NULL);
        else statement.setObject(index, value);
    }

    @FunctionalInterface
    public interface MaintenanceWork<T> {
        T apply(Connection connection) throws Exception;
    }

    /**
     * 数据迁移等基础设施专用独立连接，不参加业务事务。回调自行确定批次提交边界；
     * 退出时回滚未提交内容并恢复连接状态，不向业务暴露 DataSource。
     */
    public <T> T withMaintenanceConnection(MaintenanceWork<T> work) throws Exception {
        if (isOpenTransaction()
                || com.yulinlin.data.core.transaction.TransactionContext.current() != null
                || org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("数据维护操作不能在业务事务中执行");
        try (Connection connection = dataSource.getConnection()) {
            boolean auto = connection.getAutoCommit();
            Throwable failure = null;
            try {
                return work.apply(connection);
            } catch (Exception | Error error) {
                failure = error;
                throw error;
            } finally {
                try {
                    if (!connection.isClosed()) {
                        if (!connection.getAutoCommit()) connection.rollback();
                        if (connection.getAutoCommit() != auto) connection.setAutoCommit(auto);
                    }
                } catch (SQLException cleanup) {
                    // 回滚失败后禁止切换自动提交，避免意外提交未完成批次。
                    try { connection.abort(Runnable::run); }
                    catch (SQLException abort) { cleanup.addSuppressed(abort); }
                    if (failure != null) failure.addSuppressed(cleanup);
                    else throw cleanup;
                }
            }
        }
    }

    /** 维护工具复用数据库专属读取/绑定策略，避免绕过时间和布尔值适配。 */
    public Object readMaintenanceValue(ResultSet rows, String label, int type) throws SQLException {
        return readColumn(rows, label, type);
    }

    public void bindMaintenanceValue(PreparedStatement statement, int index, Object value) throws SQLException {
        bindValue(statement, index, value);
    }

    public String maintenanceColumnName(java.lang.reflect.Field field) {
        var mapping = com.yulinlin.data.lang.reflection.AnnotationUtil.findAnnotation(
                field, com.yulinlin.data.core.anno.JoinField.class);
        String name = mapping != null && !mapping.name().isEmpty() ? mapping.name() : field.getName();
        return isMapUnderscoreToCamelCase()
                ? com.yulinlin.data.lang.util.StringUtil.javaToColumn(name) : name;
    }





    // 执行链透明传播：驱动/客户端受检异常原样交给事务边界和调用方，不在此包装。
    @SneakyThrows
    public List<IDataBuffer> executeSelectNode(Connection connection, SqlNode node) {
        try (PreparedStatement statement = connection.prepareStatement(node.getSql())) {
            applyTransactionTimeout(statement);
            if (node.getMaxRows() > 0) statement.setMaxRows(node.getMaxRows());
            bindSelectParameters(statement, node);
            try (ResultSet rows = statement.executeQuery()) {
                return resultSetToBuffer(rows, node.isTypedRow());
            }
        }
    }

    /** Lists and callbacks share parameter binding, metadata reading and row decoding. */
    private long readSelectEachNode(Connection connection, SqlNode node, int fetchSize,
                                Consumer<IDataBuffer> consumer) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(node.getSql(),
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            statement.setFetchSize(fetchSize);
            applyTransactionTimeout(statement);
            if (node.getMaxRows() > 0) statement.setMaxRows(node.getMaxRows());
            bindSelectParameters(statement, node);
            try (ResultSet rows = statement.executeQuery()) {
                return consumeResultSet(rows, consumer, node.isTypedRow());
            }
        }
    }

    private void bindSelectParameters(PreparedStatement statement, SqlNode node) throws SQLException {
        if (node.getList() != null) {
            for (int i = 0; i < node.getList().size(); i++) bindValue(statement, i + 1, node.getList().get(i));
        }
    }





    @Override
    public boolean ping() {

        return true;

    }



    @Override
    public void shutdown() {
        log.info("会话关闭 group={}", group());


    }



}
