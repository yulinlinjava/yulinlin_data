package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.error.McpToolException;
import java.util.Objects;

/** JSON Schema 校验 + ArgumentBinder（Bean Validation），错误带字段路径。在授权与审计之前执行，不产生副作用。 */
@McpInternal
public final class InputValidationInterceptor implements ToolInterceptor {
    private final ToolRegistry registry;

    public InputValidationInterceptor(ToolRegistry registry) { this.registry = Objects.requireNonNull(registry); }

    @Override public int order() { return INPUT_VALIDATION; }

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        var errors = registry.validateInput(invocation.tool().name(), invocation.arguments());
        if (!errors.isEmpty()) throw McpToolException.invalidArgument("参数不符合 inputSchema", errors);
        invocation.input(invocation.tool().binder().bind(invocation.arguments()));
        return chain.proceed(invocation);
    }
}
