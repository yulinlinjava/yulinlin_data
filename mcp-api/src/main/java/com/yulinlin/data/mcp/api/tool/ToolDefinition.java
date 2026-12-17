package com.yulinlin.data.mcp.api.tool;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.security.Permission;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * 工具定义，用 {@link #builder(String)} 构造，构造后不可变。
 * 调用权限 = {@code tool:<name>:invoke} + {@link Builder#permissions} 按参数追加的权限，逐条要求 scope 覆盖且账号拥有。
 */
public final class ToolDefinition {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.\\-]{1,128}");

    private final String name;
    private final String title;
    private final String description;
    private final JsonNode inputSchema;
    private final JsonNode outputSchema;
    private final ToolHints hints;
    private final Function<JsonNode, List<Permission>> permissions;
    private final Function<JsonNode, Map<String, String>> auditFields;
    private final ArgumentBinder binder;
    private final ToolHandler handler;

    private ToolDefinition(Builder b) {
        if (b.name == null || !NAME.matcher(b.name).matches()) throw new IllegalArgumentException("无效的 MCP 工具名: " + b.name);
        if (b.description == null || b.description.isBlank()) throw new IllegalArgumentException("MCP 工具必须有 description: " + b.name);
        if (b.inputSchema == null || !b.inputSchema.isObject()) throw new IllegalArgumentException("MCP 工具 inputSchema 必须是对象: " + b.name);
        if (b.outputSchema != null && !b.outputSchema.isObject()) throw new IllegalArgumentException("MCP 工具 outputSchema 必须是对象: " + b.name);
        this.name = b.name;
        this.title = b.title;
        this.description = b.description;
        this.inputSchema = b.inputSchema.deepCopy();
        this.outputSchema = b.outputSchema == null ? null : b.outputSchema.deepCopy();
        this.hints = b.hints;
        this.permissions = b.permissions;
        this.auditFields = b.auditFields;
        this.binder = b.binder;
        this.handler = Objects.requireNonNull(b.handler, "handler");
    }

    public static Builder builder(String name) { return new Builder(name); }

    public String name() { return name; }
    public String title() { return title; }
    public String description() { return description; }
    public JsonNode inputSchema() { return inputSchema.deepCopy(); }
    /** 描述完整 structuredContent（业务返回值在 {@code data}）；null 表示不校验输出。 */
    public JsonNode outputSchema() { return outputSchema == null ? null : outputSchema.deepCopy(); }
    public ToolHints hints() { return hints; }
    public boolean readOnly() { return hints.readOnly(); }
    public ArgumentBinder binder() { return binder; }
    public ToolHandler handler() { return handler; }

    /** 列出工具时使用的基础权限。 */
    public Permission invokePermission() { return Permission.tool(name); }

    /** 本次调用需要的全部权限：基础权限在前。 */
    public List<Permission> permissions(JsonNode arguments) {
        var result = new ArrayList<Permission>();
        result.add(invokePermission());
        var extra = permissions.apply(arguments);
        if (extra != null) for (var p : extra) if (!result.contains(p)) result.add(p);
        return result;
    }

    /** 写进审计 target 的字段（只应包含可展示的标识）。 */
    public Map<String, String> auditFields(JsonNode arguments) {
        var fields = auditFields.apply(arguments);
        return fields == null ? Map.of() : fields;
    }

    /** tools/list 中的描述。 */
    public Map<String, Object> descriptor() {
        var map = new LinkedHashMap<String, Object>();
        map.put("name", name);
        if (title != null && !title.isBlank()) map.put("title", title);
        map.put("description", description);
        map.put("inputSchema", inputSchema());
        if (outputSchema != null) map.put("outputSchema", outputSchema());
        var annotations = hints.annotations();
        if (title != null && !title.isBlank()) annotations.put("title", title);
        map.put("annotations", annotations);
        return map;
    }

    @Override public String toString() { return "ToolDefinition[" + name + "]"; }

    public static final class Builder {
        private final String name;
        private String title;
        private String description;
        private JsonNode inputSchema;
        private JsonNode outputSchema;
        private ToolHints hints = ToolHints.writeTool();
        private Function<JsonNode, List<Permission>> permissions = args -> List.of();
        private Function<JsonNode, Map<String, String>> auditFields = args -> Map.of();
        private ArgumentBinder binder = ArgumentBinder.IDENTITY;
        private ToolHandler handler;

        private Builder(String name) { this.name = name; }

        public Builder title(String v) { title = v; return this; }
        public Builder description(String v) { description = v; return this; }
        public Builder inputSchema(JsonNode v) { inputSchema = v; return this; }
        public Builder outputSchema(JsonNode v) { outputSchema = v; return this; }
        public Builder hints(ToolHints v) { hints = Objects.requireNonNull(v); return this; }
        public Builder readOnly(boolean v) { hints = v ? ToolHints.readOnlyTool() : ToolHints.writeTool(); return this; }
        public Builder permissions(Function<JsonNode, List<Permission>> v) { permissions = Objects.requireNonNull(v); return this; }
        public Builder auditFields(Function<JsonNode, Map<String, String>> v) { auditFields = Objects.requireNonNull(v); return this; }
        public Builder binder(ArgumentBinder v) { binder = Objects.requireNonNull(v); return this; }
        public Builder handler(ToolHandler v) { handler = v; return this; }

        public ToolDefinition build() { return new ToolDefinition(this); }
    }
}
