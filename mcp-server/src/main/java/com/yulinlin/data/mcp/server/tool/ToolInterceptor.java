package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpSpi;

/**
 * 工具级拦截器，按 {@link #order()} 升序包裹工具执行：InputValidation(100) → Authorization(200) → Audit(300)
 * → OutputValidation(400) → SecurityContext(500, 接入层) → 自定义（默认 1000）→ 执行。
 * 业务错误抛 {@link com.yulinlin.data.mcp.api.error.McpToolException}，会被转换为 isError 结果。
 */
@McpSpi
public interface ToolInterceptor {
    int INPUT_VALIDATION = 100;
    int AUTHORIZATION = 200;
    int AUDIT = 300;
    int OUTPUT_VALIDATION = 400;
    int SECURITY_CONTEXT = 500;

    default int order() { return 1000; }

    Object around(ToolInvocation invocation, ToolChain chain) throws Exception;

    @FunctionalInterface
    interface ToolChain {
        Object proceed(ToolInvocation invocation) throws Exception;
    }
}
