package com.yulinlin.data.jdbc.postgresql;

import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.data.jdbc.session.JdbcSession;
import org.postgresql.core.BaseConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Collection;
import java.util.List;

/** Shared JDBC execution with PostgreSQL parsers and driver-specific value handling. */
public class PostgresqlSession extends JdbcSession {
    private static final Logger log = LoggerFactory.getLogger(PostgresqlSession.class);

    @Override protected int selectEachFetchSize() { return 1000; }

    @Override protected AutoCloseable beginSelectEach(Connection connection) throws SQLException {
        if (isOpenTransaction()) return () -> { };
        boolean autoCommit = connection.getAutoCommit();
        if (autoCommit) connection.setAutoCommit(false);
        return () -> {
            // End this local read transaction on success and failure. Do not implicitly commit if rollback fails.
            connection.rollback();
            if (autoCommit) connection.setAutoCommit(true);
        };
    }

    @Override
    protected String explainPrefix() { return "EXPLAIN "; }

    private final PostgresqlSchemaManager schemaManager = new PostgresqlSchemaManager();
    private volatile SchemaMode schemaMode = SchemaMode.NONE;
    private volatile boolean alterColumnType;
    private volatile PostgresqlFullTextOptions fullText = PostgresqlFullTextOptions.defaults();

    public PostgresqlSession(DataSource dataSource) {
        super(dataSource);
        setParseManager(new PostgresqlParseManager());
    }

    void configure(PostgresqlProperties properties) {
        if (properties == null || properties.getSchemaMode() == null) {
            throw new IllegalArgumentException("Invalid yulinlin.postgresql configuration");
        }
        schemaMode = properties.getSchemaMode();
        alterColumnType = properties.isAlterColumnType();
        fullText = PostgresqlFullTextOptions.from(properties);
        setParseManager(new PostgresqlParseManager(fullText));
    }

    @Override
    public List<String> createTableSql(Class<?> entityClass) {
        return schemaManager.createTableSql(entityClass, isMapUnderscoreToCamelCase(), fullText);
    }

    /** Uses a dedicated startup connection, never a business transaction connection. */
    @Override
    public void initializeSchema(Collection<Class<?>> entities) {
        if (schemaMode == SchemaMode.NONE
                || entities == null || entities.isEmpty()) return;
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            warnIfStringsBoundAsVarchar(connection);
            SchemaInitTimer timer = new SchemaInitTimer();
            boolean success = false;
            try {
                var executor = timer.executor(statement);
                for (Class<?> entity : entities) {
                    long tableStarted = timer.start();
                    boolean handled = schemaManager.ensureTable(connection, entity, isMapUnderscoreToCamelCase(), schemaMode, fullText, alterColumnType,
                            executor);
                    timer.table(entityTableName(entity), tableStarted, handled);
                }
                success = true;
            } finally {
                timer.finish(entities.size(), success);
            }
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("PostgreSQL 表结构初始化失败；请检查数据源连接、权限及下层异常原因", error);
        }
    }


    /**
     * 驱动默认把字符串参数按 varchar 绑定，Map/对象字段写入 json、jsonb 列会失败。
     * 启动时用建表连接顺带检查一次，只记日志，不改连接参数。
     */
    static boolean warnIfStringsBoundAsVarchar(Connection connection) {
        try {
            if (!connection.isWrapperFor(BaseConnection.class)) return false;
            if (!connection.unwrap(BaseConnection.class).getStringVarcharFlag()) return false;
        } catch (SQLException error) {
            log.debug("无法读取 PostgreSQL 连接的 stringtype 设置", error);
            return false;
        }
        log.warn("PostgreSQL 连接未设置 stringtype=unspecified：Map/对象字段写入 json、jsonb 列会报类型不匹配。"
                + "请在 JDBC URL 末尾加上 ?stringtype=unspecified（或数据源属性 stringtype=unspecified），见 doc/datasources/postgresql.md");
        return true;
    }

    @Override protected Object readColumn(ResultSet rows, String label, int jdbcType) throws SQLException {
        if (jdbcType == Types.BOOLEAN || jdbcType == Types.BIT) {
            boolean value = rows.getBoolean(label);
            return rows.wasNull() ? null : value;
        }
        return rows.getString(label);
    }
}
