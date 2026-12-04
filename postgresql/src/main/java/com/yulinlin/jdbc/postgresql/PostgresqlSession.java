package com.yulinlin.jdbc.postgresql;

import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.jdbc.session.JdbcSession;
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


    @Override protected Object readColumn(ResultSet rows, String label, int jdbcType) throws SQLException {
        if (jdbcType == Types.BOOLEAN || jdbcType == Types.BIT) {
            boolean value = rows.getBoolean(label);
            return rows.wasNull() ? null : value;
        }
        return rows.getString(label);
    }
}
