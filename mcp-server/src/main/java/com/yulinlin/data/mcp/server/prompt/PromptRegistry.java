package com.yulinlin.data.mcp.server.prompt;

import com.yulinlin.data.mcp.api.McpInternal;
import com.yulinlin.data.mcp.api.prompt.PromptDescriptor;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 提示词注册表：PromptProvider Bean 与注解模板（启动期 {@link #register}）。
 * 可见 = {@code prompt:<name>:get}（scope 覆盖且账号拥有）且 {@link PromptProvider#requiredTools} 中的工具都已注册并对调用方可见。
 */
@McpInternal
public final class PromptRegistry {
    private final List<PromptProvider> providers = new CopyOnWriteArrayList<>();

    public PromptRegistry(Collection<? extends PromptProvider> providers) { this.providers.addAll(providers); }

    /** 启动期追加（注解模板）。 */
    public void register(PromptProvider provider) { providers.add(Objects.requireNonNull(provider, "provider")); }

    public boolean isEmpty() { return providers.isEmpty(); }

    public List<PromptProvider> providers() { return List.copyOf(providers); }

    public Optional<PromptProvider> find(String name) {
        return providers.stream().filter(p -> p.handles(name)).findFirst();
    }

    public boolean visible(Subject subject, PromptProvider provider, String name, Access access, ToolRegistry tools) {
        Permission permission;
        try { permission = Permission.prompt(name); }
        catch (IllegalArgumentException invalid) { return false; }
        if (!access.allowed(subject, permission, true)) return false;
        for (var toolName : provider.requiredTools(name)) {
            var tool = tools.find(toolName);
            if (tool.isEmpty() || !tools.visible(subject, tool.get())) return false;
        }
        return true;
    }

    /** 调用方可见的模板，同名只保留第一个 Provider 的。 */
    public List<PromptDescriptor> visible(Subject subject, Access access, ToolRegistry tools) {
        var result = new ArrayList<PromptDescriptor>();
        var names = new HashSet<String>();
        for (var provider : providers)
            for (var prompt : provider.list(subject))
                if (names.add(prompt.name()) && find(prompt.name()).orElse(null) == provider && visible(subject, provider, prompt.name(), access, tools))
                    result.add(prompt);
        return result;
    }
}
