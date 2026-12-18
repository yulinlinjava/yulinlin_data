package com.yulinlin.data.mcp.server.schema;

import com.fasterxml.classmate.ResolvedType;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.github.victools.jsonschema.generator.*;
import com.github.victools.jsonschema.module.jackson.JacksonOption;
import com.github.victools.jsonschema.module.jackson.JacksonSchemaModule;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationModule;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationOption;
import com.github.victools.jsonschema.module.swagger2.Swagger2Module;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.node.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * 从 Java 类型生成工具的 input / output JSON Schema（2020-12），基于 victools jsonschema-generator：
 * Jackson 属性名与忽略规则、Bean Validation 约束、swagger {@code @Schema} 描述 / 示例 / 默认值。
 * <p>
 * 无法准确描述的类型（Object / JsonNode、非 String 键的 Map、自定义序列化、多态 / 抽象 DTO）直接报错，
 * 这时在 {@code @McpTool} 上手写 Schema，或用 {@link SchemaCustomizer} 为该类型提供定义。
 * 生成器在启动时创建一次，可复用。
 */
public final class SchemaGenerator {
    private static final String OUTPUT_DESCRIPTION = "工具成功结果；业务返回值位于 data，失败时检查 isError 和 content。";
    private static final String WARNING_DESCRIPTION = "可选完成警告：操作可能已成功，请勿自动重试写操作。";

    private final ObjectMapper json;
    private final List<SchemaCustomizer> customizers;
    private final com.github.victools.jsonschema.generator.SchemaGenerator input;
    private final com.github.victools.jsonschema.generator.SchemaGenerator output;

    public SchemaGenerator(ObjectMapper json) { this(json, List.of()); }

    public SchemaGenerator(ObjectMapper json, List<SchemaCustomizer> customizers) {
        this.json = Objects.requireNonNull(json, "json");
        this.customizers = List.copyOf(customizers);
        this.input = new com.github.victools.jsonschema.generator.SchemaGenerator(config(false));
        // output 的根 Schema 会被包进 data 字段，所以根类型也放进 $defs，避免出现指向 "#" 的引用
        this.output = new com.github.victools.jsonschema.generator.SchemaGenerator(config(true));
    }

    /** 请求参数 Schema；{@code type == null} 表示工具没有参数。 */
    public ObjectNode input(String tool, JavaType type) {
        ObjectNode schema;
        if (type == null) {
            schema = json.createObjectNode().put("type", "object").put("description", "无参数").put("additionalProperties", false);
            schema.putObject("properties");
        } else {
            schema = generate(input, type);
            if (!"object".equals(schema.path("type").asString(""))) throw unsupported(type, "请求参数必须为一个 DTO");
        }
        for (var customizer : customizers) customizer.customize(tool, SchemaCustomizer.Direction.INPUT, schema);
        return schema;
    }

    /** 返回值 Schema，已包装为 {@code {data, warning}} 结构。 */
    public ObjectNode output(String tool, JavaType type) {
        boolean none = type.getRawClass() == void.class || type.getRawClass() == Void.class;
        ObjectNode data = none ? json.createObjectNode().put("type", "null").put("description", "无返回值。") : generate(output, type);
        for (var customizer : customizers) customizer.customize(tool, SchemaCustomizer.Direction.OUTPUT, data);
        return wrapOutput(data, !none && !type.isPrimitive());
    }

    /**
     * 把业务返回值的 Schema 包装成 MCP structuredContent 的 Schema：{@code data} 为返回值，可选 {@code warning}。
     * 返回值 Schema 根上的 {@code $defs} 提到外层；其中的引用必须写成 {@code #/$defs/...}。
     */
    public ObjectNode wrapOutput(JsonNode dataSchema, boolean nullable) {
        if (dataSchema == null || !dataSchema.isObject()) throw new IllegalArgumentException("output Schema 必须是 JSON 对象");
        ObjectNode data = (ObjectNode) dataSchema.deepCopy();
        data.remove("$schema");
        JsonNode defs = data.remove("$defs");
        JsonNode value = data;
        if (nullable && !"null".equals(data.path("type").asString(""))) {
            var wrapper = json.createObjectNode();
            wrapper.putArray("anyOf").add(data).add(json.createObjectNode().put("type", "null"));
            value = wrapper;
        }
        ObjectNode result = json.createObjectNode().put("type", "object").put("description", OUTPUT_DESCRIPTION);
        var properties = result.putObject("properties");
        properties.set("data", value);
        properties.putObject("warning").put("type", "string").put("description", WARNING_DESCRIPTION);
        result.putArray("required").add("data");
        result.put("additionalProperties", false);
        if (defs != null && !defs.isEmpty()) result.set("$defs", defs);
        return result;
    }

    private ObjectNode generate(com.github.victools.jsonschema.generator.SchemaGenerator generator, JavaType type) {
        try {
            ObjectNode schema = generator.generateSchema(javaType(type));
            schema.remove("$schema");
            allowNullInEnums(schema);
            return schema;
        } catch (UnsupportedSchemaException e) {
            throw unsupported(type, e.getMessage());
        }
    }

    /** allowableValues 生成的 enum 在可空字段上要包含 null，否则 "type": [.., "null"] 形同虚设。 */
    private static void allowNullInEnums(JsonNode node) {
        if (node instanceof ObjectNode object && object.get("enum") instanceof ArrayNode values && object.get("type") instanceof ArrayNode types) {
            boolean nullable = false, present = false;
            for (JsonNode type : types) nullable |= "null".equals(type.asString(""));
            for (JsonNode value : values) present |= value.isNull();
            if (nullable && !present) values.addNull();
        }
        for (JsonNode child : node) if (child.isContainer()) allowNullInEnums(child);
    }

    private SchemaGeneratorConfig config(boolean mainDefinition) {
        var builder = new SchemaGeneratorConfigBuilder(json, SchemaVersion.DRAFT_2020_12, OptionPreset.PLAIN_JSON)
                .with(Option.FORBIDDEN_ADDITIONAL_PROPERTIES_BY_DEFAULT, Option.MAP_VALUES_AS_ADDITIONAL_PROPERTIES,
                        Option.NULLABLE_FIELDS_BY_DEFAULT, Option.NULLABLE_ARRAY_ITEMS_ALLOWED)
                .without(Option.SCHEMA_VERSION_INDICATOR);
        if (mainDefinition) builder.with(Option.DEFINITION_FOR_MAIN_SCHEMA);
        builder.with(new JacksonSchemaModule(JacksonOption.RESPECT_JSONPROPERTY_REQUIRED,
                JacksonOption.FLATTENED_ENUMS_FROM_JSONVALUE, JacksonOption.FLATTENED_ENUMS_FROM_JSONPROPERTY));
        builder.with(new JakartaValidationModule(JakartaValidationOption.NOT_NULLABLE_FIELD_IS_REQUIRED,
                JakartaValidationOption.NOT_NULLABLE_METHOD_IS_REQUIRED).forValidationGroups(jakarta.validation.groups.Default.class));
        builder.with(new McpSwaggerModule());
        // 业务方的类型定义先注册，优先于下面的兜底检查（这样可以为 Object / JsonNode 等类型自行提供定义）
        for (var customizer : customizers) customizer.configure(builder);
        builder.forTypesInGeneral().withCustomDefinitionProvider(this::rejectAmbiguousType);
        // 与旧实现兼容：引用类型的数组 / 集合元素允许 null（元素上标了 @NotNull 等时由校验模块先判定为不可空）
        builder.forFields().withNullableCheck(SchemaGenerator::nullableItem);
        builder.forMethods().withNullableCheck(SchemaGenerator::nullableItem);
        builder.forFields().withInstanceAttributeOverride((node, field, context) -> rejectCustomMember(field));
        builder.forMethods().withInstanceAttributeOverride((node, method, context) -> rejectCustomMember(method));
        return builder.build();
    }

    /** 兜底：JSON 结构不明确的类型直接报错，而不是生成一个不准确的 Schema。 */
    private CustomDefinition rejectAmbiguousType(ResolvedType type, SchemaGenerationContext context) {
        Class<?> raw = type.getErasedType();
        if (raw == Object.class || JsonNode.class.isAssignableFrom(raw))
            throw new UnsupportedSchemaException("不能推断动态 Object/JsonNode（含未确定的泛型）");
        if (raw == byte[].class) throw new UnsupportedSchemaException("byte[] 的 Base64 表示请使用 String 或手写 Schema");
        if (Map.class.isAssignableFrom(raw)) {
            var parameters = type.typeParametersFor(Map.class);
            if (parameters == null || parameters.size() != 2 || parameters.get(0).getErasedType() != String.class)
                throw new UnsupportedSchemaException("Map 必须声明 String 键和明确的值类型");
        }
        if (!dto(raw)) return null;
        if (raw.isInterface() || Modifier.isAbstract(raw.getModifiers())) throw new UnsupportedSchemaException("抽象 DTO 无法确定具体结构: " + raw.getName());
        BeanDescription bean = json._serializationContext().introspectBeanDescription(json.constructType(raw));
        if (bean.findAnyGetter() != null || bean.findJsonValueAccessor() != null
                || raw.isAnnotationPresent(JsonSerialize.class) || raw.isAnnotationPresent(JsonDeserialize.class)
                || raw.isAnnotationPresent(JsonTypeInfo.class) || reshaped(raw.getAnnotation(JsonFormat.class)))
            throw new UnsupportedSchemaException("动态属性、自定义序列化或多态 DTO 请手写 Schema: " + raw.getName());
        return null;
    }

    private static Boolean nullableItem(MemberScope<?, ?> member) {
        return member.isFakeContainerItemScope() && !member.getType().isPrimitive() ? Boolean.TRUE : null;
    }

    private void rejectCustomMember(MemberScope<?, ?> member) {
        if (member.isFakeContainerItemScope()) return;
        if (member.getAnnotationConsideringFieldAndGetter(JsonSerialize.class) != null
                || member.getAnnotationConsideringFieldAndGetter(JsonDeserialize.class) != null
                || member.getAnnotationConsideringFieldAndGetter(JsonTypeInfo.class) != null
                || reshaped(member.getAnnotationConsideringFieldAndGetter(JsonFormat.class)))
            throw new UnsupportedSchemaException("字段 " + member.getSchemaPropertyName() + " 使用了自定义 JSON 结构，请手写 Schema");
    }

    private static boolean dto(Class<?> raw) {
        return !raw.isPrimitive() && !raw.isEnum() && !raw.isArray() && !raw.getName().startsWith("java.")
                && !raw.getName().startsWith("jakarta.") && !raw.getName().startsWith("org.springframework.")
                && !Collection.class.isAssignableFrom(raw) && !Map.class.isAssignableFrom(raw);
    }

    private static boolean reshaped(JsonFormat format) {
        return format != null && format.shape() != JsonFormat.Shape.ANY && format.shape() != JsonFormat.Shape.NATURAL;
    }

    /** Jackson JavaType → 反射 Type（victools 用 classmate 解析，需要保留泛型参数）。 */
    static Type javaType(JavaType type) {
        if (type.isArrayType()) {
            Type component = javaType(type.getContentType());
            return component instanceof Class<?> c ? c.arrayType() : (GenericArrayType) () -> component;
        }
        var parameters = type.getBindings().getTypeParameters();
        if (parameters.isEmpty()) return type.getRawClass();
        Type[] arguments = parameters.stream().map(SchemaGenerator::javaType).toArray(Type[]::new);
        Class<?> raw = type.getRawClass();
        return new ParameterizedType() {
            public Type[] getActualTypeArguments() { return arguments.clone(); }
            public Type getRawType() { return raw; }
            public Type getOwnerType() { return null; }
            @Override public String toString() { return raw.getName() + Arrays.toString(arguments); }
        };
    }

    private static IllegalArgumentException unsupported(JavaType type, String reason) {
        return new IllegalArgumentException(reason + "（可在 @McpTool 上手写 inputSchema / outputSchema）: " + type.toCanonical());
    }

    private static final class UnsupportedSchemaException extends RuntimeException {
        UnsupportedSchemaException(String message) { super(message); }
    }

    /**
     * swagger {@code @Schema} 支持，在 victools 原模块基础上修正两点：
     * 1. swagger-annotations 2.2.47 起 defaultValue 的缺省值是 {@code "##default"}，不能当成真实默认值；
     * 2. defaultValue / allowableValues / example(s) 按字段类型写成 JSON 值（数字字段写数字，而不是字符串）。
     */
    private final class McpSwaggerModule extends Swagger2Module {
        @Override protected String resolveDefault(MemberScope<?, ?> member) { return null; }
        @Override protected List<String> resolveEnum(MemberScope<?, ?> member) { return null; }

        /** 原模块只要有 @Schema 就按 nullable=false 处理；这里只在显式 nullable=true 时表态，其余交给默认规则（非 @NotNull 即可空）。 */
        @Override protected Boolean checkNullable(MemberScope<?, ?> member) {
            Schema schema = member.getAnnotationConsideringFieldAndGetter(Schema.class);
            return schema != null && schema.nullable() ? Boolean.TRUE : null;
        }

        @Override
        protected void overrideInstanceAttributes(ObjectNode node, MemberScope<?, ?> member, SchemaGenerationContext context) {
            super.overrideInstanceAttributes(node, member, context);
            if (member.isFakeContainerItemScope()) return;
            Schema schema = member.getAnnotationConsideringFieldAndGetter(Schema.class);
            if (schema == null) return;
            boolean text = textual(member.getType().getErasedType());
            String defaultValue = schema.defaultValue();
            if (!defaultValue.isEmpty() && !"##default".equals(defaultValue)) node.set("default", literal(text, defaultValue));
            if (schema.allowableValues().length > 0) {
                var values = node.putArray("enum");
                for (String value : schema.allowableValues()) values.add(literal(text, value));
            }
            if (!schema.example().isEmpty() || schema.examples().length > 0) {
                var examples = node.putArray("examples");
                if (!schema.example().isEmpty()) examples.add(literal(text, schema.example()));
                for (String value : schema.examples()) examples.add(literal(text, value));
            }
        }

        private JsonNode literal(boolean text, String value) {
            if (text) return StringNode.valueOf(value);
            try { return json.readTree(value); }
            catch (Exception e) { throw new UnsupportedSchemaException("@Schema 示例/默认值必须符合字段 JSON 类型: " + value); }
        }

        /** 除数字、布尔、集合 / Map / 数组和 DTO 外，其余类型（String、枚举、UUID、时间等）在 JSON 中都是字符串。 */
        private static boolean textual(Class<?> raw) {
            if (raw.isPrimitive()) return raw == char.class;
            if (Number.class.isAssignableFrom(raw) || raw == Boolean.class || raw.isArray()) return false;
            if (Collection.class.isAssignableFrom(raw) || Map.class.isAssignableFrom(raw)) return false;
            return raw.isEnum() || !dto(raw);
        }
    }
}
