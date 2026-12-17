package com.yulinlin.data.jdbc.sqlite;

import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.TextTypeEnum;
import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.data.jdbc.schema.AbstractJdbcSchemaManager;
import com.yulinlin.data.jdbc.schema.EntityIndexResolver;
import com.yulinlin.data.jdbc.schema.SchemaSqlExecutor;
import com.yulinlin.data.jdbc.schema.SchemaErrors;
import com.yulinlin.data.jdbc.schema.TextColumnResolver;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

/** Builds entity mappings once and ensures tables using a caller-owned connection. No scans or commits. */
public final class SqliteSchemaManager extends AbstractJdbcSchemaManager<SqliteSchemaManager.Table> {
    /** SQLite 只比较类型亲和性（affinity），不校验声明长度。 */
    private record Column(String name, String type, String ddl, boolean primary,
                          boolean largeText, int textLength, boolean legacyText) implements SchemaColumn {
        Column(String name, String type, String ddl, boolean primary, boolean largeText, int textLength) {
            this(name, type, ddl, primary, largeText, textLength, false);
        }
        @Override public Object storage() { return type; }
        @Override public boolean validateLength() { return false; }
        /** Money/Coin 以前按 TEXT 建列；SQLite 不能改列类型，已有 TEXT 列继续兼容。 */
        boolean acceptsLegacy(Column found) {
            return legacyText && found != null && found.primary() == primary && "TEXT".equals(found.type());
        }
    }

    private static Map<String, Column> acceptLegacyText(List<Column> expected, Map<String, Column> actual) {
        Map<String, Column> result = null;
        for (Column column : expected) {
            Column found = actual.get(column.name().toLowerCase(Locale.ROOT));
            if (!column.acceptsLegacy(found)) continue;
            if (result == null) result = new java.util.HashMap<>(actual);
            result.put(column.name().toLowerCase(Locale.ROOT), new Column(found.name(), column.type(), found.ddl(),
                    found.primary(), found.largeText(), found.textLength(), true));
        }
        return result == null ? actual : result;
    }
    record Table(String name, List<Column> columns, List<EntityIndexResolver.Definition> indexes) { }

    public SqliteSchemaManager() {
        super("sqlite", "SQLite");
    }

    boolean isTableEntity(Class<?> entity, boolean underscore) {
        return table(entity, underscore) != null;
    }

    /** Does not close the connection, change autoCommit, or complete the caller's transaction. */
    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode, SchemaSqlExecutor executor) {
        return ensureTable(connection, entity, underscore, mode, false, executor);
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode, boolean alterColumnType, SchemaSqlExecutor executor) {
        executor = SchemaErrors.executor("sqlite", executor);
        Table table = table(entity, underscore);
        if (table == null || mode == SchemaMode.NONE) return false;
        Objects.requireNonNull(connection, "connection");
        try {
            if (!exists(connection, table.name())) {
                if (mode == SchemaMode.VALIDATE) {
                    throw SchemaErrors.missing("sqlite", table.name(), mode);
                }
                if (connection.isReadOnly()) {
                    throw SchemaErrors.readOnly("sqlite", table.name());
                }
                executor.execute(createBaseTableSql(table));
            }
            Map<String, Column> actual = readColumns(connection, table);
            if (alterColumnType && mode == SchemaMode.CREATE) {
                for (Column expected : table.columns()) {
                    Column found = actual.get(expected.name().toLowerCase(Locale.ROOT));
                    if (found != null && !found.type().equals(expected.type()) && !expected.acceptsLegacy(found)) {
                        throw incompatibleColumn(table.name(), expected, found, mode, true,
                                SqliteSchemaManager::diagnosticColumn);
                    }
                }
            }
            actual = ensureColumns(connection, table, actual, mode, executor);
            validateColumns(table.name(), table.columns(), acceptLegacyText(table.columns(), actual), mode, alterColumnType,
                    SqliteSchemaManager::diagnosticColumn);
            if (!table.indexes().isEmpty()) {
                SchemaSqlExecutor ddl = executor;
                if (createMissingIndexes(table.name(), table.indexes(), readIndexes(connection, table.name()), mode,
                        !connection.isReadOnly(), index -> ddl.execute(createIndexSql(table.name(), index)))) {
                    verifyIndexes(table.name(), table.indexes(), readIndexes(connection, table.name()), mode);
                }
            }
            return true;
        } catch (SQLException e) {
            throw SchemaErrors.failure("sqlite", table.name() + "（实体 " + entity.getName() + "）", e);
        }
    }

    /** Returns the exact initial DDL used by SqliteSession without touching the database. */
    public List<String> createTableSql(Class<?> entity, boolean underscore) {
        Table table = table(entity, underscore);
        return table == null ? List.of() : createTableSql(table);
    }

    private static List<String> createTableSql(Table table) {
        List<String> statements = new ArrayList<>();
        statements.add(createBaseTableSql(table));
        for (EntityIndexResolver.Definition index : table.indexes()) {
            statements.add(createIndexSql(table.name(), index));
        }
        return List.copyOf(statements);
    }

    private static String createBaseTableSql(Table table) {
        StringJoiner columns = new StringJoiner(", ");
        for (Column column : table.columns()) {
            columns.add(columnDefinition(column));
        }
        return "CREATE TABLE IF NOT EXISTS " + quote(table.name()) + " (" + columns + ")";
    }

    private static String columnDefinition(Column column) {
        return quote(column.name()) + " " + column.ddl()
                + (column.primary() ? " NOT NULL PRIMARY KEY" : "");
    }

    private static String addColumnSql(String table, Column column) {
        return "ALTER TABLE " + quote(table) + " ADD COLUMN " + columnDefinition(column);
    }

    @Override
    protected Table describe(Class<?> entity, JoinTable table, boolean underscore) {
        identifier(table.value());
        EntityFields fields = entityFields(entity, table.value(), underscore, SqliteSchemaManager::identifier);
        List<Column> columns = new ArrayList<>();
        for (EntityField field : fields.columns()) {
            TextColumnResolver.Definition text = field.text();
            String type = storageType(field.field().getType());
            if (field.primary() && text.type() == TextTypeEnum.text) {
                throw new IllegalArgumentException("SQLite 自动 Schema 不支持大文本主键；请改用字符串或数字主键。字段："
                        + table.value() + "." + field.column());
            }
            int textLength = field.textLength("TEXT".equals(type));
            String ddl = "TEXT".equals(type) && textLength > 0 && text.type() != TextTypeEnum.text
                    ? "VARCHAR(" + textLength + ")" : type;
            // precision/scale 在 SQLite 不生效（BigDecimal 仍按 TEXT 存），但配置错误同样在启动时报出来
            com.yulinlin.data.jdbc.schema.DecimalColumnResolver.resolve(field.field(), field.mapping());
            boolean currency = com.yulinlin.data.lang.util.Currency.class.isAssignableFrom(field.field().getType());
            columns.add(new Column(field.column(), type, ddl, field.primary(),
                    text.type() == TextTypeEnum.text, textLength, currency));
        }
        List<EntityIndexResolver.Definition> indexes =
                EntityIndexResolver.resolve(entity, table.value(), fields.fieldColumns());
        rejectIndexedColumns(table.value(), indexes, byName(columns), Column::largeText,
                "SQLite 自动 Schema 不支持声明的大文本索引；请移除该 @JoinIndex 字段或手动设计索引。");
        return new Table(table.value(), List.copyOf(columns), indexes);
    }

    private static String storageType(Class<?> type) {
        type = com.yulinlin.data.jdbc.schema.JdbcScalarTypes.storageType(type);
        // ByteArrayCoder also emits Base64 text, so byte[] follows the TEXT fallback.
        if (type == boolean.class || type == Boolean.class || type == byte.class || type == Byte.class
                || type == short.class || type == Short.class || type == int.class || type == Integer.class
                || type == long.class || type == Long.class) return "INTEGER";
        if (type == float.class || type == Float.class || type == double.class || type == Double.class) return "REAL";
        // Money/Coin 编码成整数（分、角），按 INTEGER 存才能做数值比较、排序和求和
        if (com.yulinlin.data.lang.util.Currency.class.isAssignableFrom(type)) return "INTEGER";
        // BigDecimal 保持 TEXT：SQLite 没有精确定点数，NUMERIC 亲和会转成 8 字节浮点，丢精度也丢小数位。
        // Dates, enums, BigDecimal/BigInteger, strings and JSON values retain their existing codecs.
        return "TEXT";
    }

    private static boolean exists(Connection connection, String name) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT type FROM sqlite_schema WHERE name = ? COLLATE NOCASE")) {
            statement.setString(1, name);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return false;
                if (!"table".equals(rows.getString(1))) throw SchemaErrors.problem("sqlite", name,
                        "同名对象不是普通表", "请核对实体表名与数据库对象；视图等对象应关闭 autoSchema，不能通过开关转换为表");
                return true;
            }
        }
    }

    private Map<String, Column> ensureColumns(Connection connection, Table table,
                                              Map<String, Column> actual,
                                              SchemaMode mode,
                                              SchemaSqlExecutor executor) throws SQLException {
        List<Column> missing = missingColumns(table.name(), table.columns(), actual, mode,
                SqliteSchemaManager::diagnosticColumn);
        if (missing.isEmpty()) return actual;
        if (connection.isReadOnly()) {
            throw SchemaErrors.readOnly("sqlite", table.name() + "." + missing.get(0).name());
        }
        // SQLite 每条 ALTER TABLE 只能加一列；加列只改表定义，不重写数据。
        for (Column expected : missing) {
            try {
                executor.execute(addColumnSql(table.name(), expected));
            } catch (SQLException error) {
                // Another application instance may have added the same column after our metadata read.
                if (!readColumns(connection, table).containsKey(expected.name().toLowerCase(Locale.ROOT))) {
                    throw error;
                }
            }
        }
        Map<String, Column> updated = readColumns(connection, table);
        requireColumns(table.name(), table.columns(), updated, mode);
        return updated;
    }

    private static Map<String, Column> readColumns(Connection connection, Table table) throws SQLException {
        Map<String, Column> actual = new HashMap<>();
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("PRAGMA table_xinfo(" + quote(table.name()) + ")")) {
            while (rows.next()) {
                String name = rows.getString("name");
                if (rows.getInt("hidden") != 0) {
                    if (table.columns().stream().anyMatch(c -> c.name().equalsIgnoreCase(name))) {
                        throw SchemaErrors.problem("sqlite", table.name() + "." + name, "映射字段对应生成列或隐藏列",
                                "请核对实体映射并手动迁移；自动 Schema 不管理生成列或隐藏列，改列开关不能解除限制");
                    }
                    continue;
                }
                String declared = rows.getString("type");
                actual.put(name.toLowerCase(Locale.ROOT), new Column(name, affinity(declared), declared,
                        rows.getInt("pk") != 0, false, 0));
            }
        }
        return actual;
    }

    private static SchemaErrors.Column diagnosticColumn(Column column) {
        return new SchemaErrors.Column(column.name(), column.type(), column.ddl(),
                column.primary(), column.textLength());
    }

    private static Map<String, ActualIndex> readIndexes(Connection connection, String table) throws SQLException {
        record IndexHeader(String name, boolean unique, boolean partial) { }
        List<IndexHeader> headers = new ArrayList<>();
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("PRAGMA index_list(" + quote(table) + ")")) {
            while (rows.next()) {
                headers.add(new IndexHeader(rows.getString("name"), rows.getInt("unique") != 0,
                        rows.getInt("partial") != 0));
            }
        }

        Map<String, ActualIndex> indexes = new HashMap<>();
        for (IndexHeader header : headers) {
            TreeMap<Integer, String> columns = new TreeMap<>();
            boolean plain = !header.partial();
            try (var statement = connection.createStatement();
                 var rows = statement.executeQuery("PRAGMA index_xinfo(" + quote(header.name()) + ")")) {
                while (rows.next()) {
                    if (rows.getInt("key") == 0) continue;
                    String column = rows.getString("name");
                    columns.put(rows.getInt("seqno"), column == null ? "<expression>" : column);
                    if (rows.getInt("desc") != 0) plain = false;
                }
            }
            indexes.put(header.name().toLowerCase(Locale.ROOT),
                    new ActualIndex(List.copyOf(columns.values()), header.unique(), plain));
        }
        return indexes;
    }

    private static String createIndexSql(String table, EntityIndexResolver.Definition index) {
        String columns = index.columns().stream().map(SqliteSchemaManager::quote)
                .collect(java.util.stream.Collectors.joining(", "));
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX IF NOT EXISTS "
                + quote(index.name()) + " ON " + quote(table) + " (" + columns + ")";
    }

    private static String affinity(String declared) {
        String type = declared.toUpperCase(Locale.ROOT);
        if (type.contains("INT")) return "INTEGER";
        if (type.contains("CHAR") || type.contains("CLOB") || type.contains("TEXT")) return "TEXT";
        if (type.isEmpty() || type.contains("BLOB")) return "BLOB";
        if (type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB")) return "REAL";
        return "NUMERIC";
    }

    private static void identifier(String name) {
        if (!name.matches("[\\p{L}_][\\p{L}\\p{N}_]*") || name.toLowerCase(Locale.ROOT).startsWith("sqlite_")) {
            throw new IllegalArgumentException("SQLite 表名或列名不合法；请使用受支持的普通标识符，不要传入 SQL 表达式。当前值：" + name);
        }
    }
    private static String quote(String name) { return "\"" + name.replace("\"", "\"\"") + "\""; }
}
