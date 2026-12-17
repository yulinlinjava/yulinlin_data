package com.yulinlin.data.jdbc.h2;

import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.TextTypeEnum;
import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.data.lang.util.Currency;
import com.yulinlin.data.lang.util.DateTime;
import com.yulinlin.data.jdbc.schema.AbstractJdbcSchemaManager;
import com.yulinlin.data.jdbc.schema.DecimalColumnResolver;
import com.yulinlin.data.jdbc.schema.EntityIndexResolver;
import com.yulinlin.data.jdbc.schema.SchemaSqlExecutor;
import com.yulinlin.data.jdbc.schema.SchemaColumnAlter;
import com.yulinlin.data.jdbc.schema.SchemaErrors;
import com.yulinlin.data.jdbc.schema.TextColumnResolver;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;

/** Describes simple entity tables and creates or validates them with H2 metadata. */
public final class H2SchemaManager extends AbstractJdbcSchemaManager<H2SchemaManager.Table> {
    private enum StorageType {
        BOOLEAN("BOOLEAN"), INTEGER("INTEGER"), BIGINT("BIGINT"), REAL("DOUBLE PRECISION"), DECIMAL("NUMERIC"),
        DATE("DATE"), TIME("TIME"), DATETIME("TIMESTAMP"),
        STRING("CHARACTER VARYING"), TEXT("CHARACTER LARGE OBJECT");
        private final String ddl;
        StorageType(String ddl) { this.ddl = ddl; }
    }
    /**
     * legacyText：BigDecimal、Money/Coin 以前按文本建列，已有的文本列仍视为兼容；开启 alter-column-type 时才迁移。
     */
    private record Column(String name, StorageType type, boolean primary, int textLength,
                          boolean validateLength, String description,
                          DecimalColumnResolver.Definition decimal, boolean legacyText) implements SchemaColumn {
        Column(String name, StorageType type, boolean primary, int textLength, boolean validateLength, String description) {
            this(name, type, primary, textLength, validateLength, description, null, false);
        }
        @Override public Object storage() { return type; }
        String ddl() {
            if (type == StorageType.STRING && textLength > 0) return "CHARACTER VARYING(" + textLength + ")";
            if (type == StorageType.DECIMAL && decimal != null)
                return "NUMERIC(" + decimal.precision() + "," + decimal.scale() + ")";
            return type.ddl;
        }
        boolean accepts(Column found) {
            if (found == null || found.primary() != primary) return false;
            // 以前 NUMERIC/DECIMAL 列按浮点归类，Double 字段对应已有 NUMERIC 列继续兼容
            if (type == StorageType.REAL && found.type() == StorageType.DECIMAL) return true;
            return legacyText && (found.type() == StorageType.STRING || found.type() == StorageType.TEXT);
        }
    }

    /** 已有列是兼容的旧类型时，按实体期望的类型参与校验（只用于校验，不改库）。 */
    private static Map<String, Column> acceptLegacy(List<Column> expected, Map<String, Column> actual) {
        Map<String, Column> result = null;
        for (Column column : expected) {
            Column found = actual.get(key(column.name()));
            if (!column.accepts(found)) continue;
            if (result == null) result = new HashMap<>(actual);
            result.put(key(column.name()), new Column(found.name(), column.type(), found.primary(),
                    found.textLength(), false, found.description(), column.decimal(), column.legacyText()));
        }
        return result == null ? actual : result;
    }

    private static boolean isCurrency(Class<?> type) {
        return Currency.class.isAssignableFrom(type);
    }
    record Table(String name, List<Column> columns, List<EntityIndexResolver.Definition> indexes) { }
    private record TableRef(String catalog, String schema, String name, String type) { }

    public H2SchemaManager() {
        super("h2", "H2");
    }

    boolean isTableEntity(Class<?> entity, boolean underscore) {
        return table(entity, underscore) != null;
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode,
                                            SchemaSqlExecutor executor) {
        return ensureTable(connection, entity, underscore, mode, false, executor);
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode, boolean alterColumnType,
                                            SchemaSqlExecutor executor) {
        executor = SchemaErrors.executor("h2", executor);
        SchemaSqlExecutor ddl = executor;
        Table table = table(entity, underscore);
        if (table == null || mode == SchemaMode.NONE) return false;
        try {
            TableRef actual = findObject(connection, table.name());
            if (actual == null) {
                if (mode == SchemaMode.VALIDATE) {
                    throw SchemaErrors.missing("h2", table.name(), mode);
                }
                if (connection.isReadOnly()) {
                    throw SchemaErrors.readOnly("h2", table.name());
                }
                create(table, executor);
                actual = findObject(connection, table.name());
                if (actual == null) throw SchemaErrors.missing("h2", table.name(), mode);
            }
            if (!"BASE TABLE".equalsIgnoreCase(actual.type()) && !"TABLE".equalsIgnoreCase(actual.type())) {
                throw SchemaErrors.problem("h2", table.name(), "同名对象不是可管理的普通表",
                        "请核对 schema、实体表名和现有对象类型；视图等对象应关闭 autoSchema，不能通过改列开关转换为表");
            }
            Map<String, Column> columns = ensureColumns(connection, actual, table, mode, executor);
            if (alterColumnType && mode == SchemaMode.CREATE && alterColumns(connection, actual, table, columns, executor)) {
                columns = readColumns(connection, actual);
            }
            validateColumns(table.name(), table.columns(), acceptLegacy(table.columns(), columns), mode, alterColumnType,
                    H2SchemaManager::diagnosticColumn);
            if (!table.indexes().isEmpty() && createMissingIndexes(table.name(), table.indexes(),
                    readIndexes(connection, actual), mode, !connection.isReadOnly(),
                    index -> createIndex(table.name(), index, ddl))) {
                verifyIndexes(table.name(), table.indexes(), readIndexes(connection, actual), mode);
            }
            return true;
        } catch (SQLException error) {
            throw SchemaErrors.failure("h2", table.name() + "（实体 " + entity.getName() + "）", error);
        }
    }

    /** Returns the exact initial DDL used by H2Session without touching the database. */
    public List<String> createTableSql(Class<?> entity, boolean underscore) {
        Table table = table(entity, underscore);
        return table == null ? List.of() : createTableSql(table);
    }

    @Override
    protected Table describe(Class<?> entity, JoinTable table, boolean underscore) {
        identifier(table.value());
        EntityFields fields = entityFields(entity, table.value(), underscore, H2SchemaManager::identifier);
        List<Column> columns = new ArrayList<>();
        for (EntityField field : fields.columns()) {
            TextColumnResolver.Definition text = field.text();
            StorageType type = storageType(field.field().getType(), text);
            if (field.primary() && type == StorageType.TEXT) {
                throw new IllegalArgumentException("H2 大文本列不能作为自动建表主键；请改用有界字符串或数字主键。字段："
                        + table.value() + "." + field.column());
            }
            DecimalColumnResolver.Definition decimal = DecimalColumnResolver.resolve(field.field(), field.mapping());
            boolean legacyText = type == StorageType.DECIMAL || isCurrency(field.field().getType());
            columns.add(new Column(field.column(), type, field.primary(), field.textLength(type == StorageType.STRING),
                    text.explicitLength(), text.description(), type == StorageType.DECIMAL ? decimal : null, legacyText));
        }
        List<EntityIndexResolver.Definition> indexes =
                EntityIndexResolver.resolve(entity, table.value(), fields.fieldColumns());
        rejectIndexedColumns(table.value(), indexes, byName(columns), column -> column.type() == StorageType.TEXT,
                "H2 自动 Schema 不支持 CLOB 普通索引；请移除该 @JoinIndex 字段或手动设计索引。");
        return new Table(table.value(), List.copyOf(columns), indexes);
    }

    private static StorageType storageType(Class<?> type, TextColumnResolver.Definition text) {
        type = com.yulinlin.data.jdbc.schema.JdbcScalarTypes.storageType(type);
        if (text.type() == TextTypeEnum.varchar) return StorageType.STRING;
        if (text.type() == TextTypeEnum.text) return StorageType.TEXT;
        if (type == boolean.class || type == Boolean.class) return StorageType.BOOLEAN;
        if (type == byte.class || type == Byte.class || type == short.class || type == Short.class
                || type == int.class || type == Integer.class) return StorageType.INTEGER;
        if (type == long.class || type == Long.class) return StorageType.BIGINT;
        // Money/Coin 编码成整数（分、角），按 BIGINT 存才能做数值比较、排序和求和
        if (isCurrency(type)) return StorageType.BIGINT;
        if (type == java.math.BigDecimal.class) return StorageType.DECIMAL;
        if (type == float.class || type == Float.class || type == double.class || type == Double.class) {
            return StorageType.REAL;
        }
        if (type == LocalDate.class) return StorageType.DATE;
        if (type == LocalTime.class) return StorageType.TIME;
        if (Date.class.isAssignableFrom(type) || type == DateTime.class || type == LocalDateTime.class) {
            return StorageType.DATETIME;
        }
        // Enums, BigInteger, byte[] and JSON values retain the shared text codecs.
        return StorageType.STRING;
    }

    private static List<String> createTableSql(Table table) {
        List<String> statements = new ArrayList<>(createBaseTableSql(table));
        for (EntityIndexResolver.Definition index : table.indexes()) {
            statements.add(createIndexSql(table.name(), index));
        }
        return List.copyOf(statements);
    }

    private static List<String> createBaseTableSql(Table table) {
        StringJoiner columns = new StringJoiner(", ");
        for (Column column : table.columns()) {
            columns.add(columnDefinition(column));
        }
        List<String> statements = new ArrayList<>();
        statements.add("CREATE TABLE IF NOT EXISTS " + quote(table.name()) + " (" + columns + ")");
        for (Column column : table.columns()) {
            if (!column.description().isBlank()) {
                statements.add(commentSql(table.name(), column));
            }
        }
        return List.copyOf(statements);
    }

    private static void create(Table table, SchemaSqlExecutor executor) throws SQLException {
        for (String sql : createBaseTableSql(table)) executor.execute(sql);
    }

    private static String columnDefinition(Column column) {
        return quote(column.name()) + " " + column.ddl()
                + (column.primary() ? " NOT NULL PRIMARY KEY" : "");
    }

    /** H2 加列会复制整表数据，多个缺失列合并为一条 ALTER 只复制一次。 */
    private static String addColumnsSql(String table, List<Column> columns) {
        StringJoiner definitions = new StringJoiner(", ");
        for (Column column : columns) definitions.add(columnDefinition(column));
        return "ALTER TABLE " + quote(table) + " ADD (" + definitions + ")";
    }

    private static String commentSql(String table, Column column) {
        return "COMMENT ON COLUMN " + quote(table) + "." + quote(column.name())
                + " IS " + stringLiteral(column.description());
    }

    /** 只按名称查询当前 schema 的对象，不再为每个实体列出全部对象；名称比较保持大小写不敏感，同名时优先精确匹配。 */
    private static TableRef findObject(Connection connection, String name) throws SQLException {
        String sql = "SELECT TABLE_CATALOG, TABLE_SCHEMA, TABLE_NAME, TABLE_TYPE FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = ? AND LOWER(TABLE_NAME) = LOWER(?)";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, connection.getSchema());
            statement.setString(2, name);
            try (var rows = statement.executeQuery()) {
                TableRef found = null;
                while (rows.next()) {
                    TableRef candidate = new TableRef(rows.getString(1), rows.getString(2),
                            rows.getString(3), rows.getString(4));
                    if (found == null || name.equals(candidate.name())) found = candidate;
                }
                return found;
            }
        }
    }

    /** 补齐缺失列并返回最新列元数据，供改列和校验复用。 */
    private Map<String, Column> ensureColumns(Connection connection, TableRef reference, Table table,
                                              SchemaMode mode,
                                              SchemaSqlExecutor executor) throws SQLException {
        Map<String, Column> actual = readColumns(connection, reference);
        List<Column> missing = missingColumns(table.name(), table.columns(), actual, mode,
                H2SchemaManager::diagnosticColumn);
        if (missing.isEmpty()) return actual;
        if (connection.isReadOnly()) {
            throw SchemaErrors.readOnly("h2", table.name() + "." + missing.get(0).name());
        }
        try {
            executor.execute(addColumnsSql(table.name(), missing));
        } catch (SQLException error) {
            // 合并语句不能带 IF NOT EXISTS；其他连接已补齐全部列时视为成功。
            Map<String, Column> current = readColumns(connection, reference);
            if (!missing.stream().allMatch(column -> current.containsKey(column.name().toLowerCase(Locale.ROOT)))) {
                throw error;
            }
        }
        for (Column column : missing) {
            if (!column.description().isBlank()) executor.execute(commentSql(table.name(), column));
        }
        actual = readColumns(connection, reference);
        requireColumns(table.name(), table.columns(), actual, mode);
        return actual;
    }

    private boolean alterColumns(Connection connection, TableRef reference, Table table,
                                 Map<String, Column> actual,
                                 SchemaSqlExecutor executor) throws SQLException {
        requirePrimaryCount(table.name(), table.columns(), actual);
        List<String> statements = new ArrayList<>();
        for (Column expected : table.columns()) {
            Column found = actual.get(key(expected.name()));
            if (found == null || found.primary() != expected.primary())
                throw incompatibleColumn(table.name(), expected, found, SchemaMode.CREATE, true,
                        H2SchemaManager::diagnosticColumn);
            if (!needsAlter(expected, found)
                    || expected.type() == StorageType.REAL && found.type() == StorageType.DECIMAL) continue;
            SchemaColumnAlter.check("h2", connection, reference.catalog(), reference.schema(), reference.name(), found.name());
            String type = expected.ddl();
            statements.add("ALTER TABLE " + quote(reference.schema()) + "." + quote(reference.name())
                    + " ALTER COLUMN " + quote(found.name()) + " SET DATA TYPE " + type);
        }
        for (String sql : statements) SchemaColumnAlter.execute(executor, sql);
        return !statements.isEmpty();
    }

    private static Map<String, Column> readColumns(Connection connection, TableRef reference) throws SQLException {
        Set<String> primary = new HashSet<>();
        try (var rows = connection.getMetaData().getPrimaryKeys(
                reference.catalog(), reference.schema(), reference.name())) {
            while (rows.next()) primary.add(rows.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
        }
        return readColumns(connection, reference, primary);
    }

    private static Map<String, Column> readColumns(Connection connection, TableRef reference,
                                                    Set<String> primary) throws SQLException {
        Map<String, Column> actual = new HashMap<>();
        DatabaseMetaData metadata = connection.getMetaData();
        try (var rows = metadata.getColumns(reference.catalog(), reference.schema(), reference.name(), "%")) {
            while (rows.next()) {
                if (!reference.name().equals(rows.getString("TABLE_NAME"))
                        || !reference.schema().equals(rows.getString("TABLE_SCHEM"))) continue;
                String name = rows.getString("COLUMN_NAME");
                StorageType type = jdbcStorageType(rows.getInt("DATA_TYPE"));
                actual.put(name.toLowerCase(Locale.ROOT),
                        new Column(name, type, primary.contains(name.toLowerCase(Locale.ROOT)),
                                rows.getInt("COLUMN_SIZE"), false, ""));
            }
        }
        return actual;
    }

    private static SchemaErrors.Column diagnosticColumn(Column column) {
        return new SchemaErrors.Column(column.name(), column.type().name(),
                SchemaErrors.textType(column.type().ddl, column.textLength()), column.primary(), column.textLength());
    }

    private static Map<String, ActualIndex> readIndexes(Connection connection, TableRef table) throws SQLException {
        final class Builder {
            final TreeMap<Short, String> columns = new TreeMap<>();
            boolean unique;
            boolean ascending = true;
        }
        Map<String, Builder> builders = new HashMap<>();
        try (var rows = connection.getMetaData().getIndexInfo(
                table.catalog(), table.schema(), table.name(), false, false)) {
            while (rows.next()) {
                String name = rows.getString("INDEX_NAME");
                if (name == null) continue;
                Builder builder = builders.computeIfAbsent(name.toLowerCase(Locale.ROOT), ignored -> new Builder());
                builder.unique = !rows.getBoolean("NON_UNIQUE");
                short position = rows.getShort("ORDINAL_POSITION");
                if (position > 0) {
                    String column = rows.getString("COLUMN_NAME");
                    builder.columns.put(position, column == null ? "<expression>" : column);
                    if ("D".equalsIgnoreCase(rows.getString("ASC_OR_DESC"))) builder.ascending = false;
                }
            }
        }
        Map<String, ActualIndex> indexes = new HashMap<>();
        builders.forEach((name, builder) -> indexes.put(name,
                new ActualIndex(List.copyOf(builder.columns.values()), builder.unique, builder.ascending)));
        return indexes;
    }

    private static void createIndex(String table, EntityIndexResolver.Definition index,
                                    SchemaSqlExecutor executor) throws SQLException {
        executor.execute(createIndexSql(table, index));
    }

    private static String createIndexSql(String table, EntityIndexResolver.Definition index) {
        String columns = index.columns().stream().map(H2SchemaManager::quote)
                .collect(java.util.stream.Collectors.joining(", "));
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX IF NOT EXISTS "
                + quote(index.name()) + " ON " + quote(table) + " (" + columns + ")";
    }

    private static StorageType jdbcStorageType(int type) {
        return switch (type) {
            case Types.BOOLEAN, Types.BIT -> StorageType.BOOLEAN;
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER -> StorageType.INTEGER;
            case Types.BIGINT -> StorageType.BIGINT;
            case Types.REAL, Types.FLOAT, Types.DOUBLE -> StorageType.REAL;
            case Types.NUMERIC, Types.DECIMAL -> StorageType.DECIMAL;
            case Types.DATE -> StorageType.DATE;
            case Types.TIME -> StorageType.TIME;
            case Types.TIMESTAMP -> StorageType.DATETIME;
            case Types.CHAR, Types.VARCHAR, Types.LONGVARCHAR, Types.NCHAR, Types.NVARCHAR,
                    Types.LONGNVARCHAR -> StorageType.STRING;
            case Types.CLOB, Types.NCLOB -> StorageType.TEXT;
            default -> null;
        };
    }

    private static void identifier(String name) {
        if (!name.matches("[\\p{L}_][\\p{L}\\p{N}_]*")
                || name.toLowerCase(Locale.ROOT).startsWith("information_schema")) {
            throw new IllegalArgumentException("H2 表名或列名不合法；请使用受支持的普通标识符，不要传入 SQL 表达式。当前值：" + name);
        }
    }

    private static String quote(String name) { return "\"" + name.replace("\"", "\"\"") + "\""; }

    private static String stringLiteral(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}
