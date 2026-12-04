package com.yulinlin.jdbc.mysql;

import com.yulinlin.data.core.alias.AliasContent;
import com.yulinlin.data.core.anno.JoinAggregations;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinLazy;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinMetrics;
import com.yulinlin.data.core.anno.JoinQuery;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinTableList;
import com.yulinlin.data.core.anno.TextTypeEnum;
import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.data.lang.reflection.AnnotationUtil;
import com.yulinlin.data.lang.reflection.ReflectionUtil;
import com.yulinlin.data.lang.util.DateTime;
import com.yulinlin.jdbc.schema.EntityIndexResolver;
import com.yulinlin.jdbc.schema.SchemaSqlExecutor;
import com.yulinlin.jdbc.schema.SchemaColumnAlter;
import com.yulinlin.jdbc.schema.SchemaErrors;
import com.yulinlin.jdbc.schema.TextColumnResolver;

import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** Creates and validates conservative MySQL tables from one schema owner per table. */
public final class MysqlSchemaManager {
    private enum StorageType {
        BOOLEAN("TINYINT(1)"), INTEGER("INT"), BIGINT("BIGINT"), REAL("DOUBLE"),
        DATE("DATE"), TIME("TIME"), DATETIME("DATETIME"),
        STRING("VARCHAR(255)"), TEXT("LONGTEXT");
        private final String ddl;
        StorageType(String ddl) { this.ddl = ddl; }
    }

    private record EntityType(Class<?> type, boolean underscore) { }
    private record Column(String name, StorageType type, boolean primary, int textLength,
                          boolean validateLength, String description) { }
    private record Table(String name, List<Column> columns, List<EntityIndexResolver.Definition> indexes) { }
    private record TableRef(String catalog, String schema, String name) { }
    private record ActualIndex(List<String> columns, boolean unique, boolean ascending) { }
    private record TableMeta(TableRef ref, Map<String, Column> columns, Map<String, ActualIndex> indexes) { }

    /** 一次启动结构初始化的耗时统计：管理表数、元数据预读耗时及最慢的几张表。 */
    public record InitStats(int tables, long metadataMillis, List<TableTime> slowest) { }
    public record TableTime(String table, long millis) { }

    private final Map<EntityType, Optional<Table>> mappings = new ConcurrentHashMap<>();

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode,
                                            SchemaSqlExecutor executor) {
        return ensureTable(connection, entity, underscore, mode, false, executor);
    }

    public synchronized boolean ensureTable(Connection connection, Class<?> entity, boolean underscore,
                                            SchemaMode mode, boolean alterColumnType,
                                            SchemaSqlExecutor executor) {
        Table table = table(entity, underscore);
        if (table == null || mode == SchemaMode.NONE) return false;
        return ensure(connection, entity, table, mode, alterColumnType, SchemaErrors.executor("mysql", executor), null);
    }

    /**
     * 启动批量初始化：先用 3 条 information_schema 查询预读整个库的表、列和索引，再逐个实体在内存中比对；
     * 只有执行过 DDL 的表才单独重读。往返次数与表数量无关，适合表多或网络延迟高的场景。
     */
    public synchronized InitStats ensureTables(Connection connection, Collection<Class<?>> entities, boolean underscore,
                                               SchemaMode mode, boolean alterColumnType,
                                               SchemaSqlExecutor executor) {
        List<Map.Entry<Class<?>, Table>> targets = new ArrayList<>();
        if (entities != null && mode != SchemaMode.NONE) {
            for (Class<?> entity : entities) {
                Table table = table(entity, underscore);
                if (table != null) targets.add(Map.entry(entity, table));
            }
        }
        if (targets.isEmpty()) return new InitStats(0, 0, List.of());
        executor = SchemaErrors.executor("mysql", executor);
        long started = System.nanoTime();
        Snapshot snapshot;
        try {
            snapshot = Snapshot.load(connection, null);
        } catch (SQLException error) {
            throw SchemaErrors.failure("mysql", "information_schema 元数据预读", error);
        }
        long metadataMillis = millisSince(started);
        List<TableTime> times = new ArrayList<>();
        for (Map.Entry<Class<?>, Table> target : targets) {
            long tableStarted = System.nanoTime();
            ensure(connection, target.getKey(), target.getValue(), mode, alterColumnType, executor, snapshot);
            times.add(new TableTime(target.getValue().name(), millisSince(tableStarted)));
        }
        times.sort(Comparator.comparingLong(TableTime::millis).reversed());
        return new InitStats(targets.size(), metadataMillis, List.copyOf(times.subList(0, Math.min(5, times.size()))));
    }

    private static long millisSince(long nanoStart) {
        return (System.nanoTime() - nanoStart) / 1_000_000;
    }

    /** snapshot 为 null 时只读取这一张表的元数据（3 次往返）。 */
    private static boolean ensure(Connection connection, Class<?> entity, Table table, SchemaMode mode,
                                  boolean alterColumnType, SchemaSqlExecutor executor, Snapshot snapshot) {
        try {
            if (snapshot == null) snapshot = Snapshot.load(connection, table.name());
            TableMeta meta = snapshot.find(table.name());
            if (meta == null) {
                if (mode == SchemaMode.VALIDATE) {
                    throw SchemaErrors.missing("mysql", table.name(), mode);
                }
                create(table, executor);
                meta = reload(connection, snapshot, table.name());
                if (meta == null) throw SchemaErrors.missing("mysql", table.name(), mode);
            }
            if (ensureColumns(connection, meta, table, mode, executor)) {
                meta = reload(connection, snapshot, meta.ref().name());
                if (meta == null) throw SchemaErrors.missing("mysql", table.name(), mode);
                for (Column expected : table.columns()) {
                    if (!meta.columns().containsKey(expected.name().toLowerCase(Locale.ROOT))) {
                        throw SchemaErrors.missing("mysql", table.name() + "." + expected.name(), mode);
                    }
                }
            }
            if (alterColumnType && mode == SchemaMode.CREATE
                    && alterColumns(connection, meta.ref(), table, meta.columns(), executor)) {
                meta = reload(connection, snapshot, meta.ref().name());
                if (meta == null) throw SchemaErrors.missing("mysql", table.name(), mode);
            }
            validate(meta.columns(), table, mode, alterColumnType);
            if (ensureIndexes(meta, table, mode, executor)) {
                meta = reload(connection, snapshot, meta.ref().name());
                if (meta == null) throw SchemaErrors.missing("mysql", table.name(), mode);
                verifyIndexes(meta.indexes(), table, mode);
            }
            return true;
        } catch (SQLException error) {
            if (isLockWaitTimeout(error)) {
                throw new IllegalStateException(SchemaErrors.message("mysql", table.name() + "（实体 " + entity.getName() + "）",
                        "等待表元数据锁超时：其他连接正在使用该表（未结束的事务、长查询、旧应用实例或数据库客户端），DDL 无法执行\n数据库原始原因："
                                + error.getMessage(),
                        "执行 SHOW PROCESSLIST 查找状态为 Waiting for table metadata lock 之外、仍持有该表的会话，"
                                + "结束对应事务或停止旧实例后重启；如需更长等待，调大 yulinlin.mysql.schema-lock-wait-timeout"), error);
            }
            throw SchemaErrors.failure("mysql", table.name() + "（实体 " + entity.getName() + "）", error);
        }
    }

    /** DDL 后单独重读该表，并回写快照，后续映射到同一张表的实体看到最新结构。 */
    private static TableMeta reload(Connection connection, Snapshot snapshot, String name) throws SQLException {
        TableMeta fresh = Snapshot.load(connection, name).find(name);
        if (fresh != null) snapshot.put(fresh);
        return fresh;
    }

    /** MySQL ER_LOCK_WAIT_TIMEOUT；包装后的 SQLException 保留原错误码。 */
    private static boolean isLockWaitTimeout(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof SQLException sql && sql.getErrorCode() == 1205) return true;
        }
        return false;
    }

    /** Returns the exact initial DDL used by MysqlSession without touching the database. */
    public List<String> createTableSql(Class<?> entity, boolean underscore) {
        Table table = table(entity, underscore);
        return table == null ? List.of() : createTableSql(table);
    }

    private Table table(Class<?> entity, boolean underscore) {
        if (entity == null) return null;
        return mappings.computeIfAbsent(new EntityType(entity, underscore), key -> {
            JoinTable annotation = AnnotationUtil.findAnnotation(key.type(), JoinTable.class);
            return isSimpleTable(key.type(), annotation)
                    ? Optional.of(describe(key.type(), annotation, key.underscore())) : Optional.empty();
        }).orElse(null);
    }

    private static boolean isSimpleTable(Class<?> type, JoinTable table) {
        return table != null && table.autoSchema() && !table.value().isBlank()
                && table.left().isEmpty() && table.right().isEmpty() && table.on().isEmpty()
                && AnnotationUtil.findAnnotation(type, JoinTableList.class) == null
                && !type.isInterface() && !Modifier.isAbstract(type.getModifiers())
                && ReflectionUtil.getAllDeclaredFields(type).stream().noneMatch(field ->
                AnnotationUtil.findAnnotation(field, JoinAggregations.class) != null
                        || AnnotationUtil.findAnnotation(field, JoinMetrics.class) != null);
    }

    private static Table describe(Class<?> entity, JoinTable table, boolean underscore) {
        identifier(table.value());
        AliasContent aliases = AliasContent.newInstance(entity, underscore);
        Map<String, Column> columns = new TreeMap<>();
        Map<String, String> persistentFields = new HashMap<>();
        for (var field : ReflectionUtil.getAllDeclaredFields(entity)) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())
                    || field.isSynthetic()) continue;
            JoinField mapping = AnnotationUtil.findAnnotation(field, JoinField.class);
            if (mapping != null && (!mapping.exist() || !mapping.function().isEmpty())) continue;
            if (AnnotationUtil.findAnnotation(field, JoinQuery.class) != null
                    || AnnotationUtil.findAnnotation(field, JoinLazy.class) != null) continue;
            String name = aliases.toColumn(field.getName());
            if (name.contains(".")) throw new IllegalArgumentException(
                    "MySQL 字段映射包含表限定名；请使用普通列名并检查 @JoinField。实体：" + entity.getName() + ": " + name);
            identifier(name);
            JoinMeta meta = AnnotationUtil.findAnnotation(field, JoinMeta.class);
            TextColumnResolver.Definition text = TextColumnResolver.resolve(field, mapping);
            if (text.type() == TextTypeEnum.varchar && text.length() > 16_383) {
                throw new IllegalArgumentException("MySQL utf8mb4 下声明的 VARCHAR 长度超过 16383；请减小 textLength 或改用 textType=text（不能用于主键）。字段："
                        + entity.getName() + "." + field.getName());
            }
            boolean primary = meta != null && meta.primaryKey();
            StorageType type = storageType(field.getType(), text);
            if (primary && type == StorageType.TEXT) {
                throw new IllegalArgumentException("MySQL 大文本列不能作为自动建表主键；请改用有界字符串或数字主键。字段："
                        + table.value() + "." + name);
            }
            int textLength = primary && type == StorageType.STRING && text.length() == 0
                    ? TextColumnResolver.DEFAULT_PRIMARY_KEY_LENGTH : text.length();
            Column column = new Column(name, type, primary, textLength,
                    text.explicitLength(), text.description());
            if (columns.putIfAbsent(name.toLowerCase(Locale.ROOT), column) != null) {
                throw new IllegalArgumentException("MySQL 存在重复列映射；请修正实体字段或 @JoinField(name)。列：" + table.value() + "." + name);
            }
            persistentFields.putIfAbsent(field.getName(), name);
        }
        if (columns.isEmpty()) throw new IllegalArgumentException("未找到持久化字段；请检查实体字段及 @JoinField(exist=false) 配置。实体：" + entity.getName());
        if (columns.values().stream().filter(Column::primary).count() > 1) {
            throw new IllegalArgumentException(
                    "ORM 模型操作不支持复合主键；请仅保留一个主键字段，或使用自定义 SQL 管理复合主键表。实体：" + entity.getName());
        }
        List<EntityIndexResolver.Definition> indexes =
                EntityIndexResolver.resolve(entity, table.value(), persistentFields);
        Map<String, Column> byName = new HashMap<>();
        columns.values().forEach(column -> byName.put(column.name().toLowerCase(Locale.ROOT), column));
        for (EntityIndexResolver.Definition index : indexes) {
            for (String name : index.columns()) {
                Column column = byName.get(name.toLowerCase(Locale.ROOT));
                if (column != null && column.type() == StorageType.TEXT) {
                    throw new IllegalArgumentException("MySQL 自动 Schema 不支持 LONGTEXT 普通索引；请移除该 @JoinIndex 字段或手动设计索引。字段："
                            + table.value() + "." + column.name());
                }
            }
        }
        return new Table(table.value(), List.copyOf(columns.values()), indexes);
    }

    private static StorageType storageType(Class<?> type, TextColumnResolver.Definition text) {
        type = com.yulinlin.jdbc.schema.JdbcScalarTypes.storageType(type);
        if (text.type() == TextTypeEnum.varchar) return StorageType.STRING;
        if (text.type() == TextTypeEnum.text) return StorageType.TEXT;
        if (type == boolean.class || type == Boolean.class) return StorageType.BOOLEAN;
        if (type == byte.class || type == Byte.class || type == short.class || type == Short.class
                || type == int.class || type == Integer.class) return StorageType.INTEGER;
        if (type == long.class || type == Long.class) return StorageType.BIGINT;
        if (type == float.class || type == Float.class || type == double.class || type == Double.class) {
            return StorageType.REAL;
        }
        if (type == LocalDate.class) return StorageType.DATE;
        if (type == LocalTime.class) return StorageType.TIME;
        if (Date.class.isAssignableFrom(type) || type == DateTime.class || type == LocalDateTime.class) {
            return StorageType.DATETIME;
        }
        if (type == String.class || type == char.class || type == Character.class
                || type.isEnum() || type == BigDecimal.class || type == BigInteger.class) return StorageType.STRING;
        return StorageType.TEXT;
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
        return "CREATE TABLE IF NOT EXISTS " + quote(table.name()) + " (" + columns
                + ") ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4";
    }

    private static void create(Table table, SchemaSqlExecutor executor) throws SQLException {
        executor.execute(createBaseTableSql(table));
    }

    private static String columnDefinition(Column column) {
        String ddl = column.type() == StorageType.STRING && column.textLength() > 0
                ? "VARCHAR(" + column.textLength() + ")" : column.type().ddl;
        return quote(column.name()) + " " + ddl
                + (column.primary() ? " NOT NULL PRIMARY KEY" : "")
                + (column.description().isBlank() ? "" : " COMMENT " + stringLiteral(column.description()));
    }

    private static String addColumnsSql(String table, List<Column> columns) {
        StringJoiner clauses = new StringJoiner(", ");
        for (Column column : columns) clauses.add("ADD COLUMN " + columnDefinition(column));
        return "ALTER TABLE " + quote(table) + " " + clauses;
    }

    /**
     * information_schema 结构快照。表、列、索引各一条查询；name 为 null 时读取整个当前库，
     * 否则只读该表（名称大小写不敏感，同名时优先精确匹配）。主键取自 PRIMARY 索引，与 JDBC getPrimaryKeys 一致。
     */
    private static final class Snapshot {
        private static final String SCHEMA = "TABLE_SCHEMA = COALESCE(?, DATABASE())";
        private static final String NAME = " AND LOWER(TABLE_NAME) = LOWER(?)";
        private final Map<String, List<TableMeta>> tables = new HashMap<>();

        static Snapshot load(Connection connection, String name) throws SQLException {
            String catalog = connection.getCatalog();
            String filter = name == null ? "" : NAME;
            Map<String, TableRef> refs = new HashMap<>();
            try (var statement = connection.prepareStatement("SELECT TABLE_SCHEMA, TABLE_NAME FROM information_schema.TABLES WHERE "
                    + SCHEMA + " AND TABLE_TYPE = 'BASE TABLE'" + filter)) {
                bind(statement, catalog, name);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) refs.put(rows.getString(2), new TableRef(rows.getString(1), null, rows.getString(2)));
                }
            }
            Map<String, Map<String, ActualIndex>> indexes = new HashMap<>();
            Map<String, Set<String>> primaries = new HashMap<>();
            try (var statement = connection.prepareStatement("SELECT TABLE_NAME, INDEX_NAME, NON_UNIQUE, SEQ_IN_INDEX, COLUMN_NAME, COLLATION "
                    + "FROM information_schema.STATISTICS WHERE " + SCHEMA + filter
                    + " ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX")) {
                bind(statement, catalog, name);
                Map<String, Map<String, List<String>>> columns = new HashMap<>();
                Map<String, Map<String, Boolean>> unique = new HashMap<>();
                Map<String, Map<String, Boolean>> ascending = new HashMap<>();
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        String table = rows.getString(1);
                        if (!refs.containsKey(table)) continue;
                        String index = rows.getString(2);
                        String key = index.toLowerCase(Locale.ROOT);
                        String column = rows.getString(5);
                        columns.computeIfAbsent(table, ignored -> new HashMap<>())
                                .computeIfAbsent(key, ignored -> new ArrayList<>())
                                .add(column == null ? "<expression>" : column);
                        unique.computeIfAbsent(table, ignored -> new HashMap<>()).put(key, rows.getInt(3) == 0);
                        if ("D".equalsIgnoreCase(rows.getString(6))) {
                            ascending.computeIfAbsent(table, ignored -> new HashMap<>()).put(key, false);
                        }
                        if ("PRIMARY".equals(index) && column != null) {
                            primaries.computeIfAbsent(table, ignored -> new HashSet<>()).add(column.toLowerCase(Locale.ROOT));
                        }
                    }
                }
                columns.forEach((table, byIndex) -> byIndex.forEach((key, list) ->
                        indexes.computeIfAbsent(table, ignored -> new HashMap<>()).put(key, new ActualIndex(List.copyOf(list),
                                unique.get(table).get(key),
                                ascending.getOrDefault(table, Map.of()).getOrDefault(key, true)))));
            }
            Map<String, Map<String, Column>> columns = new HashMap<>();
            try (var statement = connection.prepareStatement("SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, "
                    + "CHARACTER_MAXIMUM_LENGTH, NUMERIC_PRECISION FROM information_schema.COLUMNS WHERE "
                    + SCHEMA + filter + " ORDER BY TABLE_NAME, ORDINAL_POSITION")) {
                bind(statement, catalog, name);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        String table = rows.getString(1);
                        if (!refs.containsKey(table)) continue;
                        String column = rows.getString(2);
                        long size = rows.getLong(4);
                        if (rows.wasNull()) size = rows.getLong(5);
                        columns.computeIfAbsent(table, ignored -> new HashMap<>()).put(column.toLowerCase(Locale.ROOT),
                                new Column(column, dataTypeStorage(rows.getString(3)),
                                        primaries.getOrDefault(table, Set.of()).contains(column.toLowerCase(Locale.ROOT)),
                                        (int) Math.min(Integer.MAX_VALUE, Math.max(0, size)), false, ""));
                    }
                }
            }
            Snapshot snapshot = new Snapshot();
            refs.forEach((table, ref) -> snapshot.put(new TableMeta(ref,
                    columns.getOrDefault(table, Map.of()), indexes.getOrDefault(table, Map.of()))));
            return snapshot;
        }

        private static void bind(java.sql.PreparedStatement statement, String catalog, String name) throws SQLException {
            statement.setString(1, catalog);
            if (name != null) statement.setString(2, name);
        }

        TableMeta find(String name) {
            TableMeta found = null;
            for (TableMeta candidate : tables.getOrDefault(name.toLowerCase(Locale.ROOT), List.of())) {
                if (found == null || name.equals(candidate.ref().name())) found = candidate;
            }
            return found;
        }

        void put(TableMeta meta) {
            List<TableMeta> list = tables.computeIfAbsent(meta.ref().name().toLowerCase(Locale.ROOT), ignored -> new ArrayList<>());
            list.removeIf(existing -> existing.ref().name().equals(meta.ref().name()));
            list.add(meta);
        }
    }

    /**
     * 补齐缺失列，返回是否执行了 DDL（调用方据此重读该表）。
     * 多个缺失列合并为一条 ALTER，避免不能 INSTANT 加列时每列重建一次整表。
     */
    private static boolean ensureColumns(Connection connection, TableMeta meta, Table table,
                                         SchemaMode mode,
                                         SchemaSqlExecutor executor) throws SQLException {
        Map<String, Column> actual = meta.columns();
        List<Column> missing = new ArrayList<>();
        for (Column expected : table.columns()) {
            if (actual.containsKey(expected.name().toLowerCase(Locale.ROOT))) continue;
            if (expected.primary()) {
                throw incompatibleColumn(table, expected, null, mode, false);
            }
            if (mode == SchemaMode.VALIDATE) {
                throw incompatibleColumn(table, expected, null, mode, false);
            }
            missing.add(expected);
        }
        if (missing.isEmpty()) return false;
        try {
            executor.execute(addColumnsSql(table.name(), missing));
        } catch (SQLException error) {
            // Another application instance may have added the same columns after our metadata read.
            TableMeta current = Snapshot.load(connection, meta.ref().name()).find(meta.ref().name());
            if (current == null || !missing.stream().allMatch(column ->
                    current.columns().containsKey(column.name().toLowerCase(Locale.ROOT)))) {
                throw error;
            }
        }
        return true;
    }

    private static boolean alterColumns(Connection connection, TableRef reference, Table table,
                                        Map<String, Column> actual,
                                        SchemaSqlExecutor executor) throws SQLException {
        if (actual.values().stream().filter(Column::primary).count()
                != table.columns().stream().filter(Column::primary).count())
            throw SchemaErrors.primary("mysql", table.name());
        List<String> statements = new ArrayList<>();
        for (Column expected : table.columns()) {
            Column found = actual.get(expected.name().toLowerCase(Locale.ROOT));
            if (found == null || found.primary() != expected.primary())
                throw incompatibleColumn(table, expected, found, SchemaMode.CREATE, true);
            if (found.type() == expected.type()
                    && (!expected.validateLength() || found.textLength() >= expected.textLength())) continue;
            SchemaColumnAlter.check("mysql", connection, reference.catalog(), reference.schema(), reference.name(), found.name());
            statements.add(alterColumnSql(connection, reference, expected, found));
        }
        for (String sql : statements) SchemaColumnAlter.execute(executor, sql);
        return !statements.isEmpty();
    }

    private static String alterColumnSql(Connection connection, TableRef reference,
                                         Column expected, Column found) throws SQLException {
        String mode;
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT @@SESSION.sql_mode")) {
            if (!rows.next()) throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(), "无法读取 SQL 模式");
            mode = rows.getString(1).toUpperCase(Locale.ROOT);
        }
        if (!mode.contains("STRICT_ALL_TABLES") && !mode.contains("STRICT_TRANS_TABLES"))
            throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(), "MySQL 必须启用严格模式，避免静默转换或截断；请由管理员核对连接的 sql_mode");
        boolean backslashEscapes = !mode.contains("NO_BACKSLASH_ESCAPES");
        String query = "SELECT IS_NULLABLE, COLUMN_DEFAULT, COLUMN_COMMENT, EXTRA, COLUMN_TYPE, DATA_TYPE, "
                + "CHARACTER_SET_NAME, COLLATION_NAME FROM information_schema.COLUMNS "
                + "WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND COLUMN_NAME = ?";
        try (var statement = connection.prepareStatement(query)) {
            statement.setString(1, reference.catalog());
            statement.setString(2, reference.name());
            statement.setString(3, found.name());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(), "无法读取完整列属性");
                String extra = rows.getString("EXTRA");
                // 表达式默认值、ON UPDATE、不可见列等不可当普通字面量重建。
                if (extra != null && !extra.isBlank())
                    throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(), "特殊列属性需手动迁移：" + extra);
                String oldType = rows.getString("COLUMN_TYPE").toLowerCase(Locale.ROOT);
                String dataType = rows.getString("DATA_TYPE").toLowerCase(Locale.ROOT);
                if (oldType.contains("unsigned") || oldType.contains("zerofill")
                        || !Set.of("char", "varchar", "tinytext", "text", "mediumtext", "longtext",
                        "tinyint", "smallint", "mediumint", "int", "bigint", "float", "double",
                        "decimal", "date", "datetime", "timestamp", "time").contains(dataType))
                    throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(),
                            "无法按普通列安全保留现有类型属性：" + oldType);
                String type = expected.type() == StorageType.STRING && expected.textLength() > 0
                        ? "VARCHAR(" + expected.textLength() + ")" : expected.type().ddl;
                StringBuilder sql = new StringBuilder("ALTER TABLE ").append(quote(reference.catalog()))
                        .append(".").append(quote(reference.name())).append(" MODIFY COLUMN ")
                        .append(quote(found.name())).append(" ").append(type);
                if (expected.type() == StorageType.STRING || expected.type() == StorageType.TEXT) {
                    String charset = rows.getString("CHARACTER_SET_NAME");
                    String collation = rows.getString("COLLATION_NAME");
                    if (charset != null) sql.append(" CHARACTER SET ").append(quote(charset));
                    if (collation != null) sql.append(" COLLATE ").append(quote(collation));
                }
                boolean nullable = "YES".equalsIgnoreCase(rows.getString("IS_NULLABLE"));
                sql.append(nullable ? " NULL" : " NOT NULL");
                String defaultValue = rows.getString("COLUMN_DEFAULT");
                if (defaultValue != null && (found.type() == StorageType.DATE || found.type() == StorageType.TIME
                        || found.type() == StorageType.DATETIME)
                        && defaultValue.toUpperCase(Locale.ROOT).startsWith("CURRENT_"))
                    throw SchemaColumnAlter.unsupported("mysql", reference.name(), found.name(), "时间表达式默认值需手动迁移");
                if (defaultValue != null)
                    sql.append(" DEFAULT ").append(alterLiteral(defaultValue, backslashEscapes));
                else if (nullable) sql.append(" DEFAULT NULL");
                sql.append(" COMMENT ").append(alterLiteral(rows.getString("COLUMN_COMMENT"), backslashEscapes));
                return sql.toString();
            }
        }
    }

    private static String alterLiteral(String value, boolean backslashEscapes) {
        String text = value == null ? "" : value;
        if (backslashEscapes) text = text.replace("\\", "\\\\");
        return "'" + text.replace("'", "''") + "'";
    }

    private static void validate(Map<String, Column> actual, Table expected,
                                 SchemaMode mode, boolean alterColumnType) {
        for (Column column : expected.columns()) {
            Column found = actual.get(column.name().toLowerCase(Locale.ROOT));
            // 显式长度是所需容量：已有列更长可兼容，不自动缩短或扩容。
            if (found == null || found.type() != column.type() || found.primary() != column.primary()
                    || column.validateLength() && found.textLength() < column.textLength()) {
                throw incompatibleColumn(expected, column, found, mode, alterColumnType);
            }
        }
        long expectedPrimary = expected.columns().stream().filter(Column::primary).count();
        if (actual.values().stream().filter(Column::primary).count() != expectedPrimary) {
            throw SchemaErrors.primary("mysql", expected.name());
        }
    }

    private static IllegalStateException incompatibleColumn(Table table, Column expected, Column actual,
                                                            SchemaMode mode, boolean alterColumnType) {
        return SchemaErrors.column("mysql", table.name(), diagnosticColumn(expected),
                actual == null ? null : diagnosticColumn(actual), mode, alterColumnType);
    }

    private static SchemaErrors.Column diagnosticColumn(Column column) {
        return new SchemaErrors.Column(column.name(), column.type().name(),
                SchemaErrors.textType(column.type().ddl, column.textLength()), column.primary(), column.textLength());
    }

    /** 创建缺失索引，返回是否尝试过 DDL（调用方重读后用 verifyIndexes 复核）。 */
    private static boolean ensureIndexes(TableMeta meta, Table table, SchemaMode mode,
                                         SchemaSqlExecutor executor) throws SQLException {
        if (table.indexes().isEmpty()) return false;
        boolean attempted = false;
        for (EntityIndexResolver.Definition expected : table.indexes()) {
            ActualIndex found = meta.indexes().get(expected.name().toLowerCase(Locale.ROOT));
            if (found == null) {
                if (mode == SchemaMode.VALIDATE) {
                    throw SchemaErrors.missing("mysql", table.name() + " 索引 " + expected.name(), mode);
                }
                createIndex(table.name(), expected, executor);
                attempted = true;
            } else {
                validateIndex(table.name(), expected, found);
            }
        }
        return attempted;
    }

    private static void verifyIndexes(Map<String, ActualIndex> actual, Table table, SchemaMode mode) {
        for (EntityIndexResolver.Definition expected : table.indexes()) {
            ActualIndex found = actual.get(expected.name().toLowerCase(Locale.ROOT));
            if (found == null) throw SchemaErrors.missing("mysql", table.name() + " 索引 " + expected.name(), mode);
            validateIndex(table.name(), expected, found);
        }
    }

    private static void createIndex(String table, EntityIndexResolver.Definition index,
                                    SchemaSqlExecutor executor) throws SQLException {
        String sql = createIndexSql(table, index);
        try {
            executor.execute(sql);
        } catch (SQLException error) {
            // Multiple application instances may race after the metadata check. Re-read and validate below.
            if (error.getErrorCode() != 1061) throw error;
        }
    }

    private static String createIndexSql(String table, EntityIndexResolver.Definition index) {
        String columns = index.columns().stream().map(MysqlSchemaManager::quote)
                .collect(java.util.stream.Collectors.joining(", "));
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX " + quote(index.name())
                + " ON " + quote(table) + " (" + columns + ")";
    }

    private static void validateIndex(String table, EntityIndexResolver.Definition expected, ActualIndex actual) {
        if (expected.unique() != actual.unique() || !actual.ascending()
                || !sameColumns(expected.columns(), actual.columns())) {
            throw SchemaErrors.index("mysql", table + "." + expected.name(), expected.columns(), expected.unique(),
                    actual.columns(), actual.unique(), actual.ascending());
        }
    }

    private static boolean sameColumns(List<String> left, List<String> right) {
        if (left.size() != right.size()) return false;
        for (int index = 0; index < left.size(); index++) {
            if (!left.get(index).equalsIgnoreCase(right.get(index))) return false;
        }
        return true;
    }

    /**
     * information_schema.COLUMNS.DATA_TYPE 到存储类别的映射，与原先按 Connector/J JDBC 类型的归类一致：
     * TINYINT/BIT 视为布尔，YEAR 按 DATE，ENUM/SET 按字符串；DECIMAL、二进制等返回 null（校验时视为不兼容）。
     */
    private static StorageType dataTypeStorage(String dataType) {
        String normalized = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
        if (normalized.contains("text") || normalized.equals("json")) return StorageType.TEXT;
        return switch (normalized) {
            case "bit", "tinyint", "bool", "boolean" -> StorageType.BOOLEAN;
            case "smallint", "mediumint", "int", "integer" -> StorageType.INTEGER;
            case "bigint" -> StorageType.BIGINT;
            case "float", "double", "real" -> StorageType.REAL;
            case "date", "year" -> StorageType.DATE;
            case "time" -> StorageType.TIME;
            case "datetime", "timestamp" -> StorageType.DATETIME;
            case "char", "varchar", "enum", "set" -> StorageType.STRING;
            default -> null;
        };
    }

    private static void identifier(String name) {
        if (!name.matches("[\\p{L}_][\\p{L}\\p{N}_]*")
                || name.toLowerCase(Locale.ROOT).startsWith("information_schema")) {
            throw new IllegalArgumentException("MySQL 表名或列名不合法；请使用受支持的普通标识符，不要传入 SQL 表达式。当前值：" + name);
        }
    }

    private static String quote(String name) { return "`" + name.replace("`", "``") + "`"; }

    private static String stringLiteral(String value) {
        return "'" + value.replace("\\", "\\\\").replace("'", "''") + "'";
    }
}
