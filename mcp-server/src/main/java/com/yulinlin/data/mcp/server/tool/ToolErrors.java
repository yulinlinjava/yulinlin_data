package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.error.McpToolException;

/** 异常 → 工具错误的统一规则：未知异常在写工具上是 OUTCOME_UNKNOWN，在只读工具上是 UNAVAILABLE。 */
@McpInternal
public final class ToolErrors {
    private ToolErrors() { }

    public static McpToolException classify(Throwable error, boolean readOnly) {
        if (error instanceof McpToolException tool) return tool;
        if (error instanceof IllegalArgumentException invalid)
            return McpToolException.invalidArgument(invalid.getMessage() == null ? "参数不合法" : invalid.getMessage(), java.util.List.of());
        return readOnly
                ? McpToolException.unavailable("工具执行失败，可以稍后重试")
                : McpToolException.outcomeUnknown("工具执行失败，结果未知；请检查服务器日志并先查询确认当前状态，勿直接重复提交");
    }

    /** 未预期、需要记录堆栈的异常。 */
    public static boolean unexpected(Throwable error) {
        return !(error instanceof McpToolException) && !(error instanceof IllegalArgumentException);
    }
}
