package com.yulinlin.data.mcp.boot.annotation;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.*;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.annotation.McpAudit;
import com.yulinlin.data.mcp.api.annotation.McpPermission;
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.mcp.api.error.FieldError;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolHints;
import com.yulinlin.data.mcp.server.schema.SchemaCustomizer;
import com.yulinlin.data.mcp.server.schema.SchemaGenerator;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ReflectionUtils;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 把 {@link McpTool} 方法转换成 {@link ToolDefinition}：从方法签名推导 Schema，参数经 Jackson 绑定 + Bean Validation
 * （字段路径），按 {@link McpPermission} 生成参数相关权限、按 {@link McpAudit} 生成审计字段。
 * 方法参数：至多一个请求 DTO，另可声明一个 {@link McpCallContext}。
 */
public final class AnnotatedToolFactory {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(/[^{}]*)}");
    private final ObjectMapper json;
    private final Validator validator;
    private final List<SchemaCustomizer> customizers;
    private SchemaGenerator schemas;

    public AnnotatedToolFactory(ObjectMapper json, Validator validator) {
        this(json, validator, List.of());
    }

    public AnnotatedToolFactory(ObjectMapper json, Validator validator, List<SchemaCustomizer> customizers) {
        this.json = json;
        this.validator = validator;
        this.customizers = List.copyOf(customizers);
    }

    /** 生成器创建成本较高，首次用到时建一次，所有工具共用。 */
    private synchronized SchemaGenerator schemas() {
        if (schemas == null) schemas = new SchemaGenerator(json, customizers);
        return schemas;
    }

    public ToolDefinition create(Object bean, Class<?> target, Method method, McpTool annotation) {
        int contextIndex = -1, inputIndex = -1;
        for (int i = 0; i < method.getParameterCount(); i++) {
            if (method.getParameterTypes()[i] == McpCallContext.class) {
                if (contextIndex >= 0) inputIndex = -2;
                contextIndex = i;
            } else if (inputIndex != -1) inputIndex = -2;
            else inputIndex = i;
        }
        if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers()) || method.getParameterCount() > 2 || inputIndex == -2)
            throw new IllegalArgumentException("@McpTool requires a public instance method with at most one DTO and one McpCallContext: " + method);
        if (annotation.description().isBlank()) throw new IllegalArgumentException("@McpTool description is required: " + method);
        Method callable = AopUtils.selectInvocableMethod(method, bean.getClass());
        ReflectionUtils.makeAccessible(callable);
        final int dtoIndex = inputIndex, ctxIndex = contextIndex, count = method.getParameterCount();
        JsonNode inputSchema = handwritten(annotation.inputSchema(), target, method, "inputSchema");
        JsonNode outputSchema = handwritten(annotation.outputSchema(), target, method, "outputSchema");
        JavaType input = dtoIndex < 0 ? null : inputSchema != null
                ? lenient(ResolvableType.forMethodParameter(method, dtoIndex, target))
                : type(ResolvableType.forMethodParameter(method, dtoIndex, target));
        if (inputSchema != null && !"object".equals(inputSchema.path("type").asString("")))
            throw new IllegalArgumentException("@McpTool inputSchema 的根必须是 \"type\": \"object\": " + method);
        Class<?> returns = method.getReturnType();
        var permissions = permissions(method);
        var auditFields = auditFields(method);
        return ToolDefinition.builder(annotation.name())
                .title(annotation.title().isBlank() ? null : annotation.title())
                .description(annotation.description())
                .inputSchema(inputSchema != null ? inputSchema : schemas().input(annotation.name(), input))
                .outputSchema(outputSchema != null
                        ? schemas().wrapOutput(outputSchema, !returns.isPrimitive() && returns != Void.class)
                        : schemas().output(annotation.name(), type(ResolvableType.forMethodReturnType(method, target))))
                .hints(new ToolHints(annotation.readOnly(), annotation.destructive(), annotation.idempotent(), annotation.openWorld()))
                .permissions(args -> resolve(permissions, args))
                .auditFields(args -> audit(auditFields, args))
                .binder(args -> dtoIndex < 0 ? null : bind(input, args))
                .handler((context, dto) -> {
                    Object[] values = new Object[count];
                    if (ctxIndex >= 0) values[ctxIndex] = context;
                    if (dtoIndex >= 0) values[dtoIndex] = dto;
                    var violations = validator.forExecutables().validateParameters(bean, callable, values);
                    if (!violations.isEmpty()) throw McpToolException.invalidArgument("工具方法参数校验失败", fields(violations, input));
                    Object value;
                    try { value = callable.invoke(bean, values); }
                    catch (InvocationTargetException error) {
                        if (error.getCause() instanceof Exception e) throw e;
                        if (error.getCause() instanceof Error e) throw e;
                        throw error;
                    }
                    if (!validator.forExecutables().validateReturnValue(bean, callable, value).isEmpty())
                        throw new IllegalStateException("工具返回值校验失败，操作可能已完成");
                    return value;
                })
                .build();
    }

    private Object bind(JavaType input, JsonNode args) {
        Object value;
        try {
            value = json.readerFor(input).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(args);
        } catch (DatabindException e) {
            throw McpToolException.invalidArgument("工具参数无法转换为请求对象", List.of(new FieldError(path(e.getPath()), "格式不正确")));
        } catch (JacksonException e) {
            throw McpToolException.invalidArgument("", "工具参数无法转换为请求对象");
        }
        var violations = validator.validate(value);
        if (!violations.isEmpty()) throw McpToolException.invalidArgument("工具参数未通过 Bean Validation 校验", fields(violations, input));
        return value;
    }

    private static String path(List<JacksonException.Reference> references) {
        var path = new StringBuilder();
        for (var ref : references) {
            if (ref.getPropertyName() != null) { if (!path.isEmpty()) path.append('.'); path.append(ref.getPropertyName()); }
            else if (ref.getIndex() >= 0) path.append('[').append(ref.getIndex()).append(']');
        }
        return path.toString();
    }

    private <T> List<FieldError> fields(Set<ConstraintViolation<T>> violations, JavaType root) {
        return violations.stream()
                .map(v -> new FieldError(jsonPath(v.getPropertyPath(), root), v.getMessage()))
                .sorted(Comparator.comparing(FieldError::path)).toList();
    }

    /**
     * Bean Validation 路径（Java 属性名）→ 与 JSON Schema 校验一致的 JSON 路径，例如 {@code items[0].order_id}：
     * 沿 Jackson 属性定义把属性名换成 JSON 名，跳过方法 / 参数节点。
     */
    private String jsonPath(jakarta.validation.Path path, JavaType root) {
        if (path == null) return "";
        var out = new StringBuilder();
        JavaType type = root;
        for (var node : path) {
            switch (node.getKind()) {
                case METHOD, CONSTRUCTOR, CROSS_PARAMETER, RETURN_VALUE -> { continue; }
                case PARAMETER -> { type = root; out.setLength(0); continue; }
                default -> { }
            }
            if (node.isInIterable()) {
                if (node.getIndex() != null) out.append('[').append(node.getIndex()).append(']');
                else if (node.getKey() != null) out.append(out.isEmpty() ? "" : ".").append(node.getKey());
                type = type == null ? null : type.getContentType();
            }
            if (node.getKind() == jakarta.validation.ElementKind.CONTAINER_ELEMENT || node.getName() == null) continue;
            String name = node.getName();
            JavaType next = null;
            if (type != null && !type.isContainerType()) {
                for (var property : json._deserializationContext().introspectBeanDescription(type).findProperties()) {
                    if (property.getInternalName().equals(name)) {
                        name = property.getName();
                        next = property.getPrimaryType();
                        break;
                    }
                }
            }
            out.append(out.isEmpty() ? "" : ".").append(name);
            type = next;
        }
        return out.toString();
    }

    /** 启动时校验模板格式：占位符替换后必须是合法权限。 */
    private static List<String> permissions(Method method) {
        var templates = new ArrayList<String>();
        for (var p : AnnotatedElementUtils.findMergedRepeatableAnnotations(method, McpPermission.class)) {
            Permission.parse(PLACEHOLDER.matcher(p.value()).replaceAll("x"));
            templates.add(p.value());
        }
        return templates;
    }

    private static List<Permission> resolve(List<String> templates, JsonNode args) {
        var result = new ArrayList<Permission>();
        for (String template : templates) {
            var matcher = PLACEHOLDER.matcher(template);
            var text = new StringBuilder();
            while (matcher.find()) {
                var value = args.at(matcher.group(1));
                if (!value.isValueNode() || value.isNull() || value.asText().isEmpty())
                    throw McpToolException.invalidArgument(matcher.group(1).substring(1).replace('/', '.'), "缺少确定权限所需的参数");
                matcher.appendReplacement(text, java.util.regex.Matcher.quoteReplacement(value.asText()));
            }
            matcher.appendTail(text);
            try { result.add(Permission.parse(text.toString())); }
            catch (IllegalArgumentException e) { throw McpToolException.invalidArgument("", "参数值不能用于权限: " + text); }
        }
        return result;
    }

    private static List<String> auditFields(Method method) {
        var audit = AnnotatedElementUtils.findMergedAnnotation(method, McpAudit.class);
        if (audit == null) return List.of();
        for (String pointer : audit.fields()) if (!pointer.startsWith("/")) throw new IllegalArgumentException("@McpAudit 字段必须是 JSON Pointer: " + pointer + " @ " + method);
        return List.of(audit.fields());
    }

    private static Map<String, String> audit(List<String> pointers, JsonNode args) {
        var fields = new LinkedHashMap<String, String>();
        for (String pointer : pointers) {
            var value = args.at(pointer);
            if (value.isValueNode() && !value.isNull()) fields.put(pointer.substring(1).replace('/', '.'), value.asText());
        }
        return fields;
    }

    /**
     * 读取手写 Schema：直接写的 JSON，或 {@code classpath:} 资源。留空返回 null（自动生成）。
     */
    private JsonNode handwritten(String value, Class<?> target, Method method, String attribute) {
        if (value == null || value.isBlank()) return null;
        String text = value.strip();
        try {
            if (text.startsWith("classpath:")) {
                String path = text.substring("classpath:".length()).replaceFirst("^/+", "");
                ClassLoader loader = target.getClassLoader() != null ? target.getClassLoader() : ClassLoader.getSystemClassLoader();
                try (var in = loader.getResourceAsStream(path)) {
                    if (in == null) throw new IllegalArgumentException("找不到资源 " + text);
                    text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                }
            }
            JsonNode schema = json.readTree(text);
            if (schema == null || !schema.isObject()) throw new IllegalArgumentException("必须是 JSON 对象");
            return schema;
        } catch (java.io.IOException | JacksonException | IllegalArgumentException e) {
            throw new IllegalArgumentException("@McpTool " + attribute + " 无效（" + e.getMessage() + "）: " + method, e);
        }
    }

    /** 手写了参数 Schema 时，参数类型可以是 Object / JsonNode / Map 等动态类型。 */
    private JavaType lenient(ResolvableType resolved) {
        Class<?> raw = resolved.resolve();
        if (raw == null || raw == Object.class || resolved.hasUnresolvableGenerics()) return json.constructType(Object.class);
        return type(resolved);
    }

    private JavaType type(ResolvableType resolved) {
        Class<?> raw = resolved.resolve();
        if (raw == null || raw == Object.class || resolved.hasUnresolvableGenerics())
            throw new IllegalArgumentException("@McpTool requires a concrete Java type: " + resolved);
        if (resolved.isArray()) return json.getTypeFactory().constructArrayType(type(resolved.getComponentType()));
        if (resolved.hasGenerics())
            return json.getTypeFactory().constructParametricType(raw, Arrays.stream(resolved.getGenerics()).map(this::type).toArray(JavaType[]::new));
        return json.constructType(raw);
    }
}
