package com.yulinlin.data.mcp.server.tool;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** 运行工具级拦截器链并把结果 / 错误转换为 tools/call 结果。协议层错误（McpException）原样抛出。 */
public final class ToolInvoker {
    private static final Logger log = LoggerFactory.getLogger(ToolInvoker.class);
    private final List<ToolInterceptor> interceptors;
    private final ObjectMapper json;
    private final String applicationId;
    private final String instanceId;

    public ToolInvoker(List<ToolInterceptor> interceptors, ObjectMapper json, String applicationId, String instanceId) {
        this.interceptors = interceptors.stream().sorted(Comparator.comparingInt(ToolInterceptor::order)).toList();
        this.json = Objects.requireNonNull(json);
        this.applicationId = applicationId;
        this.instanceId = instanceId;
    }

    public ObjectNode call(Subject subject, ToolDefinition tool, JsonNode arguments, String requestId) {
        var context = new McpCallContext(applicationId, instanceId, requestId, subject, tool.name(), tool.readOnly());
        var invocation = new ToolInvocation(tool, arguments, context);
        try {
            Object value = proceed(0, invocation);
            var payload = invocation.payload();
            if (payload == null) {
                payload = json.createObjectNode();
                payload.set("data", json.valueToTree(value));
            }
            var result = json.createObjectNode();
            result.putArray("content").addObject().put("type", "text").put("text", payload.toString());
            result.set("structuredContent", payload);
            result.put("isError", false);
            return result;
        } catch (McpException protocol) {
            throw protocol;
        } catch (Exception error) {
            if (ToolErrors.unexpected(error)) log.error("MCP 工具 {} 执行失败 requestId={}", tool.name(), requestId, error);
            return error(ToolErrors.classify(error, tool.readOnly()));
        }
    }

    private Object proceed(int index, ToolInvocation invocation) throws Exception {
        if (index < interceptors.size())
            return interceptors.get(index).around(invocation, next -> proceed(index + 1, next));
        var context = invocation.context();
        return McpCallContext.callWith(context, () -> invocation.tool().handler().execute(context, invocation.input()));
    }

    /** {@code isError:true}，structuredContent.error = {code, message, fields, retryable, hint[, retryAfterMs]}。 */
    public ObjectNode error(McpToolException e) {
        var error = json.createObjectNode();
        error.put("code", e.code().name());
        error.put("message", e.getMessage() == null ? e.code().name() : e.getMessage());
        var fields = error.putArray("fields");
        for (var field : e.fields()) fields.addObject().put("path", field.path()).put("reason", field.reason());
        error.put("retryable", e.retryable());
        if (e.hint() != null) error.put("hint", e.hint());
        if (e.retryAfterMs() > 0) error.put("retryAfterMs", e.retryAfterMs());
        var payload = json.createObjectNode();
        payload.set("error", error);
        var text = new StringBuilder(e.code().name()).append(": ").append(error.path("message").asText());
        for (var field : e.fields()) text.append("\n- ").append(field.path().isEmpty() ? "(参数)" : field.path()).append(": ").append(field.reason());
        if (e.hint() != null) text.append("\n").append(e.hint());
        var result = json.createObjectNode();
        result.putArray("content").addObject().put("type", "text").put("text", text.toString());
        result.set("structuredContent", payload);
        result.put("isError", true);
        return result;
    }
}
