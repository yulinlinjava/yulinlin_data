package com.yulinlin.data.mcp.server.tool;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.error.FieldError;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.schema.SchemaValidator;
import java.util.*;

/**
 * 工具注册表：启动时注册（ToolProvider 与注解工具），编译 input / output Schema；列表按当前 Subject 过滤。
 */
public final class ToolRegistry {
    private record Entry(ToolDefinition tool, SchemaValidator.Compiled input, SchemaValidator.Compiled output) { }

    private final Access access;
    private final List<ToolProvider> providers;
    private final SchemaValidator schemas = new SchemaValidator();
    private volatile Map<String, Entry> tools = Map.of();

    public ToolRegistry(Access access, Collection<ToolProvider> providers) {
        this.access = Objects.requireNonNull(access, "access");
        this.providers = List.copyOf(providers);
        for (var provider : this.providers) for (var tool : provider.tools()) register(tool);
    }

    /** 启动期注册；工具名重复或 Schema 无效时抛异常（使启动失败）。 */
    public synchronized void register(ToolDefinition tool) {
        if (tools.containsKey(tool.name())) throw new IllegalArgumentException("Duplicate MCP tool: " + tool.name());
        var entry = new Entry(tool, schemas.compile(tool.inputSchema()), tool.outputSchema() == null ? null : schemas.compile(tool.outputSchema()));
        var next = new LinkedHashMap<>(tools);
        next.put(tool.name(), entry);
        tools = Collections.unmodifiableMap(next);
    }

    public Optional<ToolDefinition> find(String name) {
        var entry = name == null ? null : tools.get(name);
        return entry == null ? Optional.empty() : Optional.of(entry.tool());
    }

    public boolean contains(String name) { return name != null && tools.containsKey(name); }

    public Collection<ToolDefinition> all() { return tools.values().stream().map(Entry::tool).toList(); }

    /** 凭证 scope 覆盖 {@code tool:<name>:invoke} 且账号拥有该权限。 */
    public boolean visible(Subject subject, ToolDefinition tool) {
        return access.allowed(subject, tool.invokePermission(), tool.readOnly());
    }

    public List<ToolDefinition> visible(Subject subject) {
        return tools.values().stream().map(Entry::tool).filter(t -> visible(subject, t)).toList();
    }

    public Set<String> visibleNames(Subject subject) {
        var names = new LinkedHashSet<String>();
        for (var tool : visible(subject)) names.add(tool.name());
        return names;
    }

    /** 管理端工具目录：账号本身有调用权限的工具，供签发令牌时选择范围。 */
    public List<ToolDefinition> catalog(Account account) {
        return tools.values().stream().map(Entry::tool)
                .filter(t -> access.authorizer().check(account, t.invokePermission())).toList();
    }

    /** 各 Provider 按可见工具补充的 instructions 段落。 */
    public List<String> instructions(Set<String> visibleTools) {
        var visible = Collections.unmodifiableSet(visibleTools);
        var parts = new ArrayList<String>();
        for (var provider : providers) {
            var text = provider.instructions(visible);
            if (text != null && !text.isBlank()) parts.add(text.strip());
        }
        return parts;
    }

    public List<FieldError> validateInput(String name, JsonNode arguments) {
        if (arguments == null || !arguments.isObject()) return List.of(new FieldError("", "参数必须是 JSON 对象"));
        return entry(name).input().validate(arguments);
    }

    /** payload 是完整 structuredContent（{@code {"data": ...}}）；没有 outputSchema 时不校验。 */
    public List<FieldError> validateOutput(String name, JsonNode payload) {
        var output = entry(name).output();
        return output == null ? List.of() : output.validate(payload);
    }

    private Entry entry(String name) {
        var entry = tools.get(name);
        if (entry == null) throw new IllegalArgumentException("Unknown tool: " + name);
        return entry;
    }
}
