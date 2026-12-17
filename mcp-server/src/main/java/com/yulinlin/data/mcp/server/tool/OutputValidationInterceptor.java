package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpInternal;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.error.McpToolException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Objects;

/** 生成 structuredContent {@code {"data": ...}} 并按 outputSchema 校验；不符合时写工具报 OUTCOME_UNKNOWN。 */
@McpInternal
public final class OutputValidationInterceptor implements ToolInterceptor {
    private static final Logger log = LoggerFactory.getLogger(OutputValidationInterceptor.class);
    private final ToolRegistry registry;
    private final ObjectMapper json;

    public OutputValidationInterceptor(ToolRegistry registry, ObjectMapper json) {
        this.registry = Objects.requireNonNull(registry);
        this.json = Objects.requireNonNull(json);
    }

    @Override public int order() { return OUTPUT_VALIDATION; }

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        Object value = chain.proceed(invocation);
        var payload = json.createObjectNode();
        payload.set("data", json.valueToTree(value));
        var errors = registry.validateOutput(invocation.tool().name(), payload);
        if (!errors.isEmpty()) {
            log.warn("MCP 工具 {} 输出不符合 outputSchema: {}", invocation.tool().name(), errors);
            throw invocation.tool().readOnly()
                    ? McpToolException.unavailable("工具输出不符合 outputSchema")
                    : McpToolException.outcomeUnknown("工具输出不符合 outputSchema；操作可能已完成，请勿自动重试");
        }
        invocation.payload(payload);
        return value;
    }
}
