package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpInternal;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.prompt.PromptResult;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.prompt.PromptRegistry;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import java.util.*;

/**
 * prompts/list、prompts/get：按 {@code prompt:<name>:get} 与模板要求的工具过滤和授权。
 * 注册表为空时视为未实现（与不声明 prompts 能力一致）。
 */
@McpInternal
public final class PromptMethods implements MethodHandler {
    private final ObjectMapper json;
    private final PromptRegistry prompts;
    private final ToolRegistry tools;
    private final Access access;
    private final String applicationId;
    private final String instanceId;

    public PromptMethods(ObjectMapper json, PromptRegistry prompts, ToolRegistry tools, Access access, String applicationId, String instanceId) {
        this.json = json;
        this.prompts = prompts;
        this.tools = tools;
        this.access = access;
        this.applicationId = applicationId;
        this.instanceId = instanceId;
    }

    @Override public Set<String> methods() { return Set.of("prompts/list", "prompts/get"); }

    @Override
    public JsonNode handle(McpExchange exchange) throws Exception {
        if (prompts.isEmpty()) throw new McpException(exchange.modern() ? 404 : 200, -32601, "Method not found", Map.of(), 0);
        var subject = exchange.requireSubject();
        var result = json.createObjectNode();
        if ("prompts/list".equals(exchange.method())) {
            if (exchange.params().has("cursor")) throw McpException.invalidParams("This prompt list has no pagination cursor");
            var array = result.putArray("prompts");
            for (var prompt : prompts.visible(subject, access, tools)) {
                var item = array.addObject().put("name", prompt.name());
                if (prompt.title() != null) item.put("title", prompt.title());
                if (prompt.description() != null) item.put("description", prompt.description());
                var arguments = item.putArray("arguments");
                for (var argument : prompt.arguments()) {
                    var a = arguments.addObject().put("name", argument.name());
                    if (argument.description() != null && !argument.description().isEmpty()) a.put("description", argument.description());
                    a.put("required", argument.required());
                }
            }
            return result;
        }
        var params = exchange.params();
        if (!params.path("name").isTextual()) throw McpException.invalidParams("Prompt name required");
        String name = params.path("name").asText();
        var provider = prompts.find(name).orElseThrow(() -> McpException.invalidParams("Unknown prompt"));
        if (!prompts.visible(subject, provider, name, access, tools)) throw McpException.forbidden("无此提示词权限");
        var arguments = new LinkedHashMap<String, String>();
        var raw = params.path("arguments");
        if (!raw.isMissingNode() && !raw.isNull() && !raw.isObject()) throw McpException.invalidParams("arguments 必须是对象");
        for (var e : raw.properties()) {
            if (!e.getValue().isValueNode() || e.getValue().isNull()) throw McpException.invalidParams("参数 " + e.getKey() + " 必须是字符串");
            arguments.put(e.getKey(), e.getValue().asText());
        }
        var context = new McpCallContext(applicationId, instanceId, exchange.requestId(), subject, null, true);
        PromptResult prompt;
        try {
            prompt = McpCallContext.callWith(context, () -> provider.get(subject, name, arguments));
        } catch (McpToolException | IllegalArgumentException e) {
            throw McpException.invalidParams(e.getMessage());
        }
        if (prompt.description() != null) result.put("description", prompt.description());
        var messages = result.putArray("messages");
        for (var message : prompt.messages())
            messages.addObject().put("role", message.role()).putObject("content").put("type", "text").put("text", message.text());
        return result;
    }
}
