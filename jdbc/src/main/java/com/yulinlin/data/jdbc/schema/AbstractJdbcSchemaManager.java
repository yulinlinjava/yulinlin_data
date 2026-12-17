package com.yulinlin.data.jdbc.schema;

import com.yulinlin.data.core.alias.AliasContent;
import com.yulinlin.data.core.anno.JoinAggregations;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinLazy;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinMetrics;
import com.yulinlin.data.core.anno.JoinQuery;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinTableList;
import com.yulinlin.data.core.schema.SchemaMode;
import com.yulinlin.data.lang.reflection.AnnotationUtil;
import com.yulinlin.data.lang.reflection.ReflectionUtil;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 各 JDBC 数据库 SchemaManager 的公共部分：实体映射缓存、持久化字段扫描、列比对和索引比对。
 * 子类只负责方言相关内容：存储类型映射、DDL 写法、元数据读取和数据库特有的限制。
 *
 * @param <T> 子类自己的表结构描述（列类型等方言信息保存在其中）
 */
public abstract class AbstractJdbcSchemaManager<T> {

    /** 子类的列描述需要实现此接口，以复用公共的列比对逻辑。 */
    public interface SchemaColumn {
        String name();

        boolean primary();

        /** 方言存储类别，用 equals 比较；null 表示数据库中的类型无法归类（校验时视为不兼容）。 */
        Object storage();

        /** 声明的字符容量，仅当 {@link #validateLength()} 为 true 时参与比较。 */
        int textLength();

        /** 是否要求已有列容量不小于 {@link #textLength()}。 */
        boolean validateLength();
    }

    /** 实体中一个映射到物理列的字段，已完成公共校验。 */
    public record EntityField(Field field, String column, JoinField mapping,
                              TextColumnResolver.Definition text, boolean primary) {
        /** 主键为有界字符串且未声明长度时使用默认长度。 */
        public int textLength(boolean boundedString) {
            return primary && boundedString && text.length() == 0
                    ? TextColumnResolver.DEFAULT_PRIMARY_KEY_LENGTH : text.length();
        }
    }

    /** 实体字段扫描结果：列按名称（不区分大小写）排序，fieldColumns 供索引解析使用。 */
    public record EntityFields(List<EntityField> columns, Map<String, String> fieldColumns) { }

    /** 数据库中已有索引；ascending 表示普通升序索引（SQLite 还要求非部分索引）。 */
    public record ActualIndex(List<String> columns, boolean unique, boolean ascending) { }

    @FunctionalInterface
    protected interface IndexCreator {
        void create(EntityIndexResolver.Definition index) throws SQLException;
    }

    private record EntityKey(Class<?> type, boolean underscore) { }

    private final Map<EntityKey, Optional<T>> mappings = new ConcurrentHashMap<>();

    /** 小写数据库标识，用于诊断信息，例如 mysql、postgresql。 */
    protected final String database;

    /** 展示名，用于异常文案，例如 MySQL、PostgreSQL。 */
    protected final String label;

    protected AbstractJdbcSchemaManager(String database, String label) {
        this.database = Objects.requireNonNull(database, "database");
        this.label = Objects.requireNonNull(label, "label");
    }

    /** 返回实体的表结构描述；非自动建表实体返回 null。结果按实体和命名规则缓存。 */
    protected final T table(Class<?> entity, boolean underscore) {
        if (entity == null) return null;
        return mappings.computeIfAbsent(new EntityKey(entity, underscore), key -> {
            JoinTable annotation = AnnotationUtil.findAnnotation(key.type(), JoinTable.class);
            return isSimpleTable(key.type(), annotation)
                    ? Optional.of(describe(key.type(), annotation, key.underscore())) : Optional.empty();
        }).orElse(null);
    }

    /** 把实体转换为子类的表结构描述，通常先调用 {@link #entityFields}。 */
    protected abstract T describe(Class<?> entity, JoinTable table, boolean underscore);

    /** 只处理显式 autoSchema=true 的普通单表实体；JOIN、聚合、统计模型和抽象类型不参与。 */
    public static boolean isSimpleTable(Class<?> type, JoinTable table) {
        return table != null && table.autoSchema() && !table.value().isBlank()
                && table.left().isEmpty() && table.right().isEmpty() && table.on().isEmpty()
                && AnnotationUtil.findAnnotation(type, JoinTableList.class) == null
                && !type.isInterface() && !Modifier.isAbstract(type.getModifiers())
                && ReflectionUtil.getAllDeclaredFields(type).stream().noneMatch(field ->
                AnnotationUtil.findAnnotation(field, JoinAggregations.class) != null
                        || AnnotationUtil.findAnnotation(field, JoinMetrics.class) != null);
    }

    /**
     * 扫描实体的持久化字段并做公共校验：跳过 static/transient/合成字段、exist=false、函数字段和关联字段；
     * 列名不得带表限定、须通过方言的标识符校验；拒绝重复列、无列和复合主键。
     *
     * @param tableName  用于异常文案的表名
     * @param identifier 方言的标识符校验，不合法时抛出异常
     */
    protected final EntityFields entityFields(Class<?> entity, String tableName, boolean underscore,
                                              Consumer<String> identifier) {
        AliasContent aliases = AliasContent.newInstance(entity, underscore);
        Map<String, EntityField> columns = new TreeMap<>();
        Map<String, String> fieldColumns = new LinkedHashMap<>();
        for (Field field : ReflectionUtil.getAllDeclaredFields(entity)) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())
                    || field.isSynthetic()) continue;
            JoinField mapping = AnnotationUtil.findAnnotation(field, JoinField.class);
            if (mapping != null && (!mapping.exist() || !mapping.function().isEmpty())) continue;
            if (AnnotationUtil.findAnnotation(field, JoinQuery.class) != null
                    || AnnotationUtil.findAnnotation(field, JoinLazy.class) != null) continue;
            String name = aliases.toColumn(field.getName());
            // 带表限定的列名属于关联或查询模型，不是本表的物理列。
            if (name.contains(".")) throw new IllegalArgumentException(label
                    + " 字段映射包含表限定名；请使用普通列名并检查 @JoinField。实体：" + entity.getName() + ": " + name);
            identifier.accept(name);
            JoinMeta meta = AnnotationUtil.findAnnotation(field, JoinMeta.class);
            EntityField column = new EntityField(field, name, mapping,
                    TextColumnResolver.resolve(field, mapping), meta != null && meta.primaryKey());
            if (columns.putIfAbsent(key(name), column) != null) {
                throw new IllegalArgumentException(label + " 存在重复列映射；请修正实体字段或 @JoinField(name)。列："
                        + tableName + "." + name);
            }
            fieldColumns.putIfAbsent(field.getName(), name);
        }
        if (columns.isEmpty()) throw new IllegalArgumentException(
                "未找到持久化字段；请检查实体字段及 @JoinField(exist=false) 配置。实体：" + entity.getName());
        if (columns.values().stream().filter(EntityField::primary).count() > 1) {
            throw new IllegalArgumentException(
                    "ORM 模型操作不支持复合主键；请仅保留一个主键字段，或使用自定义 SQL 管理复合主键表。实体：" + entity.getName());
        }
        return new EntityFields(List.copyOf(columns.values()), Collections.unmodifiableMap(fieldColumns));
    }

    /** 列、索引名统一按小写比较。 */
    protected static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /** 按小写列名建立索引。 */
    protected static <C extends SchemaColumn> Map<String, C> byName(List<C> columns) {
        Map<String, C> result = new LinkedHashMap<>();
        for (C column : columns) result.put(key(column.name()), column);
        return result;
    }

    // ---------------------------------------------------------------- 列

    /**
     * 找出数据库中缺少的列。主键缺失或 VALIDATE 模式下直接报错，其余返回给子类生成 ADD COLUMN。
     */
    protected final <C extends SchemaColumn> List<C> missingColumns(String table, List<C> expected,
                                                                    Map<String, C> actual, SchemaMode mode,
                                                                    Function<C, SchemaErrors.Column> diagnostic) {
        List<C> missing = new ArrayList<>();
        for (C column : expected) {
            if (actual.containsKey(key(column.name()))) continue;
            if (column.primary() || mode == SchemaMode.VALIDATE) {
                throw incompatibleColumn(table, column, null, mode, false, diagnostic);
            }
            missing.add(column);
        }
        return missing;
    }

    /** DDL 后复核：所有实体列都必须已存在。 */
    protected final <C extends SchemaColumn> void requireColumns(String table, List<C> expected,
                                                                 Map<String, C> actual, SchemaMode mode) {
        for (C column : expected) {
            if (!actual.containsKey(key(column.name()))) {
                throw SchemaErrors.missing(database, table + "." + column.name(), mode);
            }
        }
    }

    /** 列是否需要改类型或扩容（用于 alter-column-type）。 */
    protected static boolean needsAlter(SchemaColumn expected, SchemaColumn found) {
        return !Objects.equals(found.storage(), expected.storage())
                || expected.validateLength() && found.textLength() < expected.textLength();
    }

    /**
     * 校验已有结构与实体一致：类型、主键标记一致，显式长度时容量不小于声明；主键列数量一致。
     * 已有列更长可以兼容，不会自动缩短或扩容。
     */
    protected final <C extends SchemaColumn> void validateColumns(String table, List<C> expected,
                                                                  Map<String, C> actual, SchemaMode mode,
                                                                  boolean alterColumnType,
                                                                  Function<C, SchemaErrors.Column> diagnostic) {
        for (C column : expected) {
            C found = actual.get(key(column.name()));
            if (found == null || found.primary() != column.primary() || needsAlter(column, found)) {
                throw incompatibleColumn(table, column, found, mode, alterColumnType, diagnostic);
            }
        }
        requirePrimaryCount(table, expected, actual);
    }

    /** 实体与数据库的主键列数量必须一致。 */
    protected final <C extends SchemaColumn> void requirePrimaryCount(String table, List<C> expected,
                                                                      Map<String, C> actual) {
        long expectedPrimary = expected.stream().filter(SchemaColumn::primary).count();
        if (actual.values().stream().filter(SchemaColumn::primary).count() != expectedPrimary) {
            throw SchemaErrors.primary(database, table);
        }
    }

    protected final <C extends SchemaColumn> IllegalStateException incompatibleColumn(
            String table, C expected, C actual, SchemaMode mode, boolean alterColumnType,
            Function<C, SchemaErrors.Column> diagnostic) {
        return SchemaErrors.column(database, table, diagnostic.apply(expected),
                actual == null ? null : diagnostic.apply(actual), mode, alterColumnType);
    }

    // ---------------------------------------------------------------- 索引

    /**
     * 创建缺失的声明索引并校验已有索引，返回是否尝试过 DDL；尝试过时调用方应重读索引并调用 {@link #verifyIndexes}。
     *
     * @param writable 为 false 时需要建索引会直接报只读错误（H2、SQLite 初始化连接可能只读）
     */
    protected final boolean createMissingIndexes(String table, List<EntityIndexResolver.Definition> expected,
                                                 Map<String, ActualIndex> actual, SchemaMode mode,
                                                 boolean writable, IndexCreator creator) throws SQLException {
        boolean attempted = false;
        for (EntityIndexResolver.Definition index : expected) {
            ActualIndex found = actual.get(key(index.name()));
            if (found != null) {
                validateIndex(table, index, found);
                continue;
            }
            if (mode == SchemaMode.VALIDATE) {
                throw SchemaErrors.missing(database, table + " 索引 " + index.name(), mode);
            }
            if (!writable) throw SchemaErrors.readOnly(database, table + " 索引 " + index.name());
            creator.create(index);
            attempted = true;
        }
        return attempted;
    }

    /** 建索引后复核：每个声明索引都存在且定义一致。 */
    protected final void verifyIndexes(String table, List<EntityIndexResolver.Definition> expected,
                                       Map<String, ActualIndex> actual, SchemaMode mode) {
        for (EntityIndexResolver.Definition index : expected) {
            ActualIndex found = actual.get(key(index.name()));
            if (found == null) throw SchemaErrors.missing(database, table + " 索引 " + index.name(), mode);
            validateIndex(table, index, found);
        }
    }

    /** 字段、顺序、唯一性一致，且为普通升序索引；不一致时不自动删除或替换已有索引。 */
    protected final void validateIndex(String table, EntityIndexResolver.Definition expected, ActualIndex actual) {
        if (expected.unique() != actual.unique() || !actual.ascending()
                || !sameColumns(expected.columns(), actual.columns())) {
            throw SchemaErrors.index(database, table + "." + expected.name(), expected.columns(), expected.unique(),
                    actual.columns(), actual.unique(), actual.ascending());
        }
    }

    protected static boolean sameColumns(List<String> left, List<String> right) {
        if (left.size() != right.size()) return false;
        for (int index = 0; index < left.size(); index++) {
            if (!left.get(index).equalsIgnoreCase(right.get(index))) return false;
        }
        return true;
    }

    /** 声明索引不能包含方言不支持建普通索引的列（如大文本）。 */
    protected final <C extends SchemaColumn> void rejectIndexedColumns(String table,
                                                                       List<EntityIndexResolver.Definition> indexes,
                                                                       Map<String, C> columns,
                                                                       java.util.function.Predicate<C> unsupported,
                                                                       String message) {
        for (EntityIndexResolver.Definition index : indexes) {
            for (String name : index.columns()) {
                C column = columns.get(key(name));
                if (column != null && unsupported.test(column)) {
                    throw new IllegalArgumentException(message + "字段：" + table + "." + column.name());
                }
            }
        }
    }
}
