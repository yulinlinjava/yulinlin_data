package com.yulinlin.data.jdbc.postgresql;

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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.HexFormat;

/** Creates and validates conservative PostgreSQL tables from one schema owner per table. */
public final class PostgresqlSchemaManager extends AbstractJdbcSchemaManager<PostgresqlSchemaManager.Table> {
    private enum StorageType {
        BOOLEAN("BOOLEAN"), INTEGER("INTEGER"), BIGINT("BIGINT"), REAL("DOUBLE PRECISION"), DECIMAL("NUMERIC"),
        DATE("DATE"), TIME("TIME WITHOUT TIME ZONE"), DATETIME("TIMESTAMP WITHOUT TIME ZONE"),
        STRING("VARCHAR(255)"), TEXT("TEXT");
        private final String ddl;
        StorageType(String ddl) { this.ddl = ddl; }
    }

    /**
     * legacyText：BigDecimal、Money/Coin 以前按文本建列，已有的 VARCHAR/TEXT 列仍视为兼容；
     * 开启 alter-column-type 时才迁移成数值列。
     */
    private record Column(String name, StorageType type, boolean primary, int textLength,
                          boolean validateLength, String description, boolean fullText,
                          DecimalColumnResolver.Definition decimal, boolean legacyText) implements SchemaColumn {
        Column(String name, StorageType type, boolean primary, int textLength,
               boolean validateLength, String description, boolean fullText) {
            this(name, type, primary, textLength, validateLength, description, fullText, null, false);
        }
        @Override public Object storage() { return type; }
        String ddl() {
            if (type == StorageType.STRING && textLength > 0) return "VARCHAR(" + textLength + ")";
            if (type == StorageType.DECIMAL && decimal != null)
                return "NUMERIC(" + decimal.precision() + "," + decimal.scale() + ")";
            return type.ddl;
        }
        boolean acceptsLegacy(Column found) {
            return legacyText && found != null && found.primary() == primary
                    && (found.type() == StorageType.STRING || found.type() == StorageType.TEXT);
        }
    }

    /** 实体期望数值列、库里还是旧版文本列时，按兼容处理（只用于校验，不改库）。 */
    private static Map<String, Column> acceptLegacyText(List<Column> expected, Map<String, Column> actual) {
        Map<String, Column> result = null;
        for (Column column : expected) {
            Column found = actual.get(key(column.name()));
            if (!column.acceptsLegacy(found)) continue;
            if (result == null) result = new HashMap<>(actual);
            result.put(key(column.name()), new Column(found.name(), column.type(), found.primary(),
                    found.textLength(), false, found.description(), false, column.decimal(), true));
        }
        return result == null ? actual : result;
    }

    private static boolean isCurrency(Class<?> type) {
        return Currency.class.isAssignableFrom(type);
    }
    record Table(String schema, String name, List<Column> columns,
                 List<EntityIndexResolver.Definition> indexes) { }
    private record TableRef(String catalog, String schema, String name, String type) { }

    public PostgresqlSchemaManager() {
        super("postgresql", "PostgreSQL");
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode,
                                            SchemaSqlExecutor executor) {
        return ensureTable(connection, entity, underscore, mode, PostgresqlFullTextOptions.defaults(), executor);
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode,
                                            PostgresqlFullTextOptions fullText,
                                            SchemaSqlExecutor executor) {
        return ensureTable(connection, entity, underscore, mode, fullText, false, executor);
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode, PostgresqlFullTextOptions fullText,
                                            boolean alterColumnType, SchemaSqlExecutor executor) {
        executor = SchemaErrors.executor("postgresql", executor);
        Table table = table(entity, underscore);
        if (table == null || mode == SchemaMode.NONE) return false;
        try {
            if (table.columns().stream().anyMatch(Column::fullText)) {
                validateFullTextConfigurations(connection, fullText);
            }
            TableRef actual = findTable(connection, table);
            if (actual == null) {
                if (mode == SchemaMode.VALIDATE) {
                    throw SchemaErrors.missing("postgresql", displayName(table), mode);
                }
                create(table, executor);
                actual = findTable(connection, table);
                if (actual == null) {
                    throw SchemaErrors.missing("postgresql", displayName(table), mode);
                }
            }
            if (!"TABLE".equalsIgnoreCase(actual.type())
                    && !"PARTITIONED TABLE".equalsIgnoreCase(actual.type())) {
                throw SchemaErrors.problem("postgresql", displayName(table), "同名对象不是可管理的普通表",
                        "请核对 schema、实体表名和现有对象类型；视图等对象应关闭 autoSchema，不能通过改列开关转换为表");
            }
            ensureColumns(connection, actual, table, mode, executor);
            if (alterColumnType && mode == SchemaMode.CREATE) alterColumns(connection, actual, table, executor);
            validateColumns(displayName(table), table.columns(),
                    acceptLegacyText(table.columns(), readColumns(connection, actual)), mode, alterColumnType,
                    PostgresqlSchemaManager::diagnosticColumn);
            if (!table.indexes().isEmpty()) {
                SchemaSqlExecutor ddl = executor;
                if (createMissingIndexes(displayName(table), table.indexes(), readIndexes(connection, actual), mode, true,
                        index -> ddl.execute(createIndexSql(table, index)))) {
                    verifyIndexes(displayName(table), table.indexes(), readIndexes(connection, actual), mode);
                }
            }
            ensureFullTextIndexes(connection, actual, table, mode, fullText, executor);
            return true;
        } catch (SQLException error) {
            throw SchemaErrors.failure("postgresql", displayName(table) + "（实体 " + entity.getName() + "）", error);
        }
    }

    /** Returns the exact initial DDL used by PostgresqlSession without touching the database. */
    public List<String> createTableSql(Class<?> entity, boolean underscore) {
        return createTableSql(entity, underscore, PostgresqlFullTextOptions.defaults());
    }

    public List<String> createTableSql(Class<?> entity, boolean underscore,
                                       PostgresqlFullTextOptions fullText) {
        Table table = table(entity, underscore);
        return table == null ? List.of() : createTableSql(table, fullText);
    }

    @Override
    protected Table describe(Class<?> entity, JoinTable table, boolean underscore) {
        String[] tableName = tableName(table.value());
        EntityFields fields = entityFields(entity, table.value(), underscore, PostgresqlSchemaManager::identifier);
        List<Column> columns = new ArrayList<>();
        for (EntityField field : fields.columns()) {
            TextColumnResolver.Definition text = field.text();
            StorageType type = storageType(field.field().getType(), text);
            boolean fullText = field.mapping() != null && field.mapping().fullText();
            if (fullText && type != StorageType.STRING && type != StorageType.TEXT) {
                throw new IllegalArgumentException("PostgreSQL 全文索引要求文本字段；请修正字段类型或移除 fullText=true。字段："
                        + entity.getName() + "." + field.field().getName());
            }
            if (field.primary() && type == StorageType.TEXT) {
                throw new IllegalArgumentException("PostgreSQL 自动 Schema 不支持大文本主键；请改用有界字符串或数字主键。字段："
                        + table.value() + "." + field.column());
            }
            DecimalColumnResolver.Definition decimal = DecimalColumnResolver.resolve(field.field(), field.mapping());
            boolean legacyText = type == StorageType.DECIMAL || isCurrency(field.field().getType());
            columns.add(new Column(field.column(), type, field.primary(), field.textLength(type == StorageType.STRING),
                    text.explicitLength(), text.description(), fullText,
                    type == StorageType.DECIMAL ? decimal : null, legacyText));
        }
        List<EntityIndexResolver.Definition> indexes =
                EntityIndexResolver.resolve(entity, tableName[1], fields.fieldColumns());
        rejectIndexedColumns(table.value(), indexes, byName(columns), column -> column.type() == StorageType.TEXT,
                "PostgreSQL 自动 Schema 不支持 TEXT 普通索引；请移除该 @JoinIndex 字段，按用途选择全文索引或手动管理。");
        return new Table(tableName[0], tableName[1], List.copyOf(columns), indexes);
    }

    private static String[] tableName(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length == 1) {
            identifier(parts[0]);
            return new String[]{null, parts[0]};
        }
        if (parts.length == 2) {
            identifier(parts[0]);
            identifier(parts[1]);
            return new String[]{parts[0], parts[1]};
        }
        throw new IllegalArgumentException("PostgreSQL 表名格式不合法；请使用 table 或 schema.table。当前值：" + value);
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
        if (type == BigDecimal.class) return StorageType.DECIMAL;
        if (type == float.class || type == Float.class || type == double.class || type == Double.class) {
            return StorageType.REAL;
        }
        if (type == LocalDate.class) return StorageType.DATE;
        if (type == LocalTime.class) return StorageType.TIME;
        if (java.util.Date.class.isAssignableFrom(type) || type == DateTime.class || type == LocalDateTime.class) {
            return StorageType.DATETIME;
        }
        if (type == String.class || type == char.class || type == Character.class || type.isEnum()
                || type == BigInteger.class) return StorageType.STRING;
        return StorageType.TEXT;
    }

    private static List<String> createTableSql(Table table, PostgresqlFullTextOptions fullText) {
        List<String> statements = new ArrayList<>(createBaseTableSql(table));
        for (EntityIndexResolver.Definition index : table.indexes()) {
            statements.add(createIndexSql(table, index));
        }
        for (Column column : table.columns()) {
            if (column.fullText()) statements.add(createFullTextIndexSql(table, column, fullText));
        }
        return List.copyOf(statements);
    }

    private static List<String> createBaseTableSql(Table table) {
        StringJoiner columns = new StringJoiner(", ");
        for (Column column : table.columns()) columns.add(columnDefinition(column));
        List<String> statements = new ArrayList<>();
        statements.add("CREATE TABLE IF NOT EXISTS " + qualified(table) + " (" + columns + ")");
        for (Column column : table.columns()) {
            if (!column.description().isBlank()) statements.add(commentSql(table, column));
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

    private static String addColumnSql(Table table, Column column) {
        return "ALTER TABLE " + qualified(table) + " ADD COLUMN IF NOT EXISTS " + columnDefinition(column);
    }

    private static String commentSql(Table table, Column column) {
        return "COMMENT ON COLUMN " + qualified(table) + "." + quote(column.name())
                + " IS " + stringLiteral(column.description());
    }

    private static TableRef findTable(Connection connection, Table table) throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        String schema = table.schema() == null ? connection.getSchema() : table.schema();
        try (var rows = metadata.getTables(connection.getCatalog(), schema, "%", null)) {
            while (rows.next()) {
                if (table.name().equalsIgnoreCase(rows.getString("TABLE_NAME"))) {
                    return new TableRef(rows.getString("TABLE_CAT"), rows.getString("TABLE_SCHEM"),
                            rows.getString("TABLE_NAME"), rows.getString("TABLE_TYPE"));
                }
            }
        }
        return null;
    }

    /** PostgreSQL 加列只改目录（无默认值时不重写表），逐列执行；IF NOT EXISTS 兼容多实例并发。 */
    private void ensureColumns(Connection connection, TableRef reference, Table table,
                               SchemaMode mode,
                               SchemaSqlExecutor executor) throws SQLException {
        List<Column> missing = missingColumns(displayName(table), table.columns(), readColumns(connection, reference),
                mode, PostgresqlSchemaManager::diagnosticColumn);
        if (missing.isEmpty()) return;
        for (Column column : missing) {
            executor.execute(addColumnSql(table, column));
            if (!column.description().isBlank()) executor.execute(commentSql(table, column));
        }
        requireColumns(displayName(table), table.columns(), readColumns(connection, reference), mode);
    }

    private void alterColumns(Connection connection, TableRef reference, Table table,
                              SchemaSqlExecutor executor) throws SQLException {
        Map<String, Column> actual = readColumns(connection, reference);
        requirePrimaryCount(displayName(table), table.columns(), actual);
        List<String> statements = new ArrayList<>();
        for (Column expected : table.columns()) {
            Column found = actual.get(key(expected.name()));
            if (found == null || found.primary() != expected.primary())
                throw incompatibleColumn(displayName(table), expected, found, SchemaMode.CREATE, true,
                        PostgresqlSchemaManager::diagnosticColumn);
            if (!needsAlter(expected, found)) continue;
            SchemaColumnAlter.check("postgresql", connection, reference.catalog(), reference.schema(), reference.name(), found.name());
            String type = expected.ddl();
            // 使用元数据解析后的 schema，避免 search_path 导致修改另一张同名表。
            String sql = "ALTER TABLE " + quote(reference.schema()) + "." + quote(reference.name())
                    + " ALTER COLUMN " + quote(found.name()) + " TYPE " + type
                    + " USING CAST(" + quote(found.name()) + " AS " + type + ")";
            statements.add(sql);
        }
        // 不删除默认值/约束；数据库无法自动适配它们时直接失败，由用户手动迁移。
        for (String sql : statements) SchemaColumnAlter.execute(executor, sql);
    }

    private static Set<String> readPrimaryKeys(Connection connection, TableRef reference) throws SQLException {
        Set<String> primary = new HashSet<>();
        try (var rows = connection.getMetaData().getPrimaryKeys(
                reference.catalog(), reference.schema(), reference.name())) {
            while (rows.next()) primary.add(rows.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
        }
        return primary;
    }

    private static Map<String, Column> readColumns(Connection connection, TableRef reference) throws SQLException {
        return readColumns(connection, reference, readPrimaryKeys(connection, reference));
    }

    private static Map<String, Column> readColumns(Connection connection, TableRef reference,
                                                    Set<String> primary) throws SQLException {
        Map<String, Column> actual = new HashMap<>();
        try (var rows = connection.getMetaData().getColumns(
                reference.catalog(), reference.schema(), reference.name(), "%")) {
            while (rows.next()) {
                if (!reference.name().equals(rows.getString("TABLE_NAME"))
                        || !reference.schema().equals(rows.getString("TABLE_SCHEM"))) continue;
                String name = rows.getString("COLUMN_NAME");
                actual.put(name.toLowerCase(Locale.ROOT), new Column(name,
                        jdbcStorageType(rows.getInt("DATA_TYPE"), rows.getString("TYPE_NAME")),
                        primary.contains(name.toLowerCase(Locale.ROOT)), rows.getInt("COLUMN_SIZE"), false, "", false));
            }
        }
        return actual;
    }

    private static SchemaErrors.Column diagnosticColumn(Column column) {
        return new SchemaErrors.Column(column.name(), column.type().name(),
                SchemaErrors.textType(column.type().ddl, column.textLength()), column.primary(), column.textLength());
    }

    private static void ensureFullTextIndexes(Connection connection, TableRef reference, Table table,
                                              SchemaMode mode,
                                              PostgresqlFullTextOptions fullText,
                                              SchemaSqlExecutor executor) throws SQLException {
        List<Column> columns = table.columns().stream().filter(Column::fullText).toList();
        if (columns.isEmpty()) return;
        Map<String, ActualIndex> actual = readIndexes(connection, reference);
        boolean changed = false;
        for (Column column : columns) {
            String name = fullTextIndexName(table, column, fullText);
            if (actual.containsKey(name.toLowerCase(Locale.ROOT))) continue;
            if (mode == SchemaMode.VALIDATE) {
                throw SchemaErrors.missing("postgresql", displayName(table) + " 全文索引 " + name, mode);
            }
            executor.execute(createFullTextIndexSql(table, column, fullText));
            changed = true;
        }
        if (!changed) return;
        actual = readIndexes(connection, reference);
        for (Column column : columns) {
            String name = fullTextIndexName(table, column, fullText);
            if (!actual.containsKey(name.toLowerCase(Locale.ROOT))) {
                throw SchemaErrors.missing("postgresql", displayName(table) + " 全文索引 " + name, mode);
            }
        }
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

    private static String createIndexSql(Table table, EntityIndexResolver.Definition index) {
        String columns = index.columns().stream().map(PostgresqlSchemaManager::quote)
                .collect(java.util.stream.Collectors.joining(", "));
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX IF NOT EXISTS "
                + quote(index.name()) + " ON " + qualified(table) + " (" + columns + ")";
    }

    private static String createFullTextIndexSql(Table table, Column column,
                                                 PostgresqlFullTextOptions fullText) {
        return "CREATE INDEX IF NOT EXISTS " + quote(fullTextIndexName(table, column, fullText))
                + " ON " + qualified(table) + " USING GIN (to_tsvector("
                + fullText.indexConfigLiteral() + "::regconfig, COALESCE("
                + quote(column.name()) + ", '')))";
    }

    private static String fullTextIndexName(Table table, Column column,
                                            PostgresqlFullTextOptions fullText) {
        String raw = ("idx_" + table.name() + "_" + column.name() + "_fts_"
                + sha256(fullText.indexConfig()).substring(0, 8)).toLowerCase(Locale.ROOT);
        if (raw.length() <= 63) return raw;
        String suffix = "_" + sha256(raw).substring(0, 8);
        return raw.substring(0, 63 - suffix.length()) + suffix;
    }

    private static void validateFullTextConfigurations(Connection connection,
                                                       PostgresqlFullTextOptions fullText) throws SQLException {
        Set<String> configs = new java.util.LinkedHashSet<>();
        configs.add(fullText.indexConfig());
        configs.add(fullText.queryConfig());
        try (PreparedStatement statement = connection.prepareStatement("SELECT to_regconfig(?)")) {
            for (String config : configs) {
                statement.clearParameters();
                statement.setString(1, config);
                try (var rows = statement.executeQuery()) {
                    if (!rows.next() || rows.getString(1) == null) {
                        throw SchemaErrors.problem("postgresql", "全文检索配置 " + config, "数据库中不存在指定的分词配置",
                                "请核对 yulinlin.postgresql.full-text 配置；如使用 jieba，请先在服务器安装 pg_jieba，"
                                        + "并由有权限的管理员在目标数据库执行 CREATE EXTENSION pg_jieba");
                    }
                }
            }
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("运行环境缺少 SHA-256 算法，无法生成稳定索引名；请检查 JDK 安装及安全提供者", error);
        }
    }

    private static StorageType jdbcStorageType(int type, String typeName) {
        String normalized = typeName == null ? "" : typeName.toLowerCase(Locale.ROOT);
        if (normalized.equals("text") || normalized.equals("json") || normalized.equals("jsonb")) {
            return StorageType.TEXT;
        }
        return switch (type) {
            case Types.BOOLEAN, Types.BIT -> StorageType.BOOLEAN;
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER -> StorageType.INTEGER;
            case Types.BIGINT -> StorageType.BIGINT;
            case Types.NUMERIC, Types.DECIMAL -> StorageType.DECIMAL;
            case Types.REAL, Types.FLOAT, Types.DOUBLE -> StorageType.REAL;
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
                || name.toLowerCase(Locale.ROOT).startsWith("pg_")
                || name.equalsIgnoreCase("information_schema")) {
            throw new IllegalArgumentException("PostgreSQL 标识符不合法或属于受限系统名称；请使用受支持的普通名称。当前值：" + name);
        }
    }

    private static String qualified(Table table) {
        return table.schema() == null ? quote(table.name()) : quote(table.schema()) + "." + quote(table.name());
    }

    private static String displayName(Table table) {
        return table.schema() == null ? table.name() : table.schema() + "." + table.name();
    }

    private static String quote(String name) { return "\"" + name.replace("\"", "\"\"") + "\""; }
    private static String stringLiteral(String value) { return "'" + value.replace("'", "''") + "'"; }
}
