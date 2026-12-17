package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpInternal;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.tool.ToolInvoker;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import java.util.Set;

/**
 * tools/list、tools/call。调用方看不到的工具（scope 不覆盖或账号没有 {@code tool:<name>:invoke}）按协议层 403 拒绝，
 * 不进入工具链；参数相关的权限不足在工具链内返回 PERMISSION_DENIED 工具错误。
 */
@McpInternal
public final class ToolMethods implements MethodHandler {
    private final ObjectMapper json;
    private final ToolRegistry registry;
    private final ToolInvoker invoker;

    public ToolMethods(ObjectMapper json, ToolRegistry registry, ToolInvoker invoker) {
        this.json = json;
        this.registry = registry;
        this.invoker = invoker;
    }

    @Override public Set<String> methods() { return Set.of("tools/list", "tools/call"); }

    @Override
    public JsonNode handle(McpExchange exchange) {
        var subject = exchange.requireSubject();
        var params = exchange.params();
        if ("tools/list".equals(exchange.method())) {
            if (params.has("cursor")) throw McpException.invalidParams("This tool list has no pagination cursor");
            var result = json.createObjectNode();
            var array = result.putArray("tools");
            for (ToolDefinition tool : registry.visible(subject)) array.add(json.valueToTree(tool.descriptor()));
            return result;
        }
        if (!params.path("name").isTextual()) throw McpException.invalidParams("Tool name required");
        var tool = registry.find(params.path("name").asText()).orElseThrow(() -> McpException.invalidParams("Unknown tool"));
        if (!registry.visible(subject, tool)) throw McpException.forbidden("无此工具调用权限");
        JsonNode arguments = params.has("arguments") ? params.get("arguments") : json.createObjectNode();
        return invoker.call(subject, tool, arguments, exchange.requestId());
    }
}
