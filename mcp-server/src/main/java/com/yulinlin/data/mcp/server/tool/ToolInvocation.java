package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpSpi;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 一次工具调用在工具级拦截器链中的状态。 */
@McpSpi
public final class ToolInvocation {
    private final ToolDefinition tool;
    private final JsonNode arguments;
    private final McpCallContext context;
    private final Map<String, Object> attributes = new HashMap<>();
    private Object input;
    private ObjectNode payload;

    public ToolInvocation(ToolDefinition tool, JsonNode arguments, McpCallContext context) {
        this.tool = Objects.requireNonNull(tool);
        this.arguments = Objects.requireNonNull(arguments);
        this.context = Objects.requireNonNull(context);
        this.input = arguments;
    }

    public ToolDefinition tool() { return tool; }
    /** 原始参数（只读）。 */
    public JsonNode arguments() { return arguments; }
    public McpCallContext context() { return context; }
    public Map<String, Object> attributes() { return attributes; }

    /** 绑定后的工具输入（ArgumentBinder 结果）。 */
    public Object input() { return input; }
    public void input(Object input) { this.input = input; }

    /** structuredContent（{@code {"data": ...}}），由输出校验生成；为空时由调用器生成。 */
    public ObjectNode payload() { return payload; }
    public void payload(ObjectNode payload) { this.payload = payload; }
}
