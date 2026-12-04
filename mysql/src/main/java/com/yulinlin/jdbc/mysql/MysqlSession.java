package com.yulinlin.jdbc.mysql;

import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.jdbc.session.JdbcSession;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;

/** MySQL execution plus optional startup-only schema creation/validation. */
public class MysqlSession extends JdbcSession {
    /** Connector/J's forward-only row streaming; no URL changes required. */
    @Override protected int selectEachFetchSize() { return Integer.MIN_VALUE; }

    @Override
    protected String explainPrefix() { return "EXPLAIN "; }

    private final MysqlSchemaManager schemaManager = new MysqlSchemaManager();
    private volatile SchemaMode schemaMode = SchemaMode.NONE;
    private volatile boolean alterColumnType;
    private volatile int schemaLockWaitTimeout = 10;

    public MysqlSession(DataSource dataSource) {
        super(dataSource);
        setParseManager(new MysqlParseManager());
    }

    void configure(MysqlProperties properties) {
        if (properties == null || properties.getSchemaMode() == null) {
            throw new IllegalArgumentException("Invalid yulinlin.mysql configuration");
        }
        schemaMode = properties.getSchemaMode();
        alterColumnType = properties.isAlterColumnType();
        schemaLockWaitTimeout = properties.getSchemaLockWaitTimeout();
    }

    @Override
    public List<String> createTableSql(Class<?> entityClass) {
        return schemaManager.createTableSql(entityClass, isMapUnderscoreToCamelCase());
    }

    private static long sessionLockWaitTimeout(Statement statement) throws java.sql.SQLException {
        try (var rows = statement.executeQuery("SELECT @@SESSION.lock_wait_timeout")) {
            if (!rows.next()) throw new java.sql.SQLException("无法读取 MySQL lock_wait_timeout");
            return rows.getLong(1);
        }
    }

    /** Uses a dedicated startup connection, never a business transaction connection. */
    @Override
    public void initializeSchema(Collection<Class<?>> entities) {
        if (schemaMode == SchemaMode.NONE
                || entities == null || entities.isEmpty()) return;
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            // 限制 DDL 等待元数据锁的时间，结束后恢复，避免池化连接带着修改后的会话变量回到业务。
            long previousLockWait = sessionLockWaitTimeout(statement);
            statement.execute("SET SESSION lock_wait_timeout = " + schemaLockWaitTimeout);
            try {
                for (Class<?> entity : entities) {
                    schemaManager.ensureTable(connection, entity, isMapUnderscoreToCamelCase(), schemaMode, alterColumnType,
                            sql -> executeSchemaSql(statement, sql));
                }
            } finally {
                statement.execute("SET SESSION lock_wait_timeout = " + previousLockWait);
            }
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("MySQL 表结构初始化失败；请检查数据源连接、权限及下层异常原因", error);
        }
    }
}
