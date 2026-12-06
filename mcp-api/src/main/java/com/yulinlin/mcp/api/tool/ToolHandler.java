package com.yulinlin.mcp.api.tool;

import com.yulinlin.mcp.api.McpSpi;

import com.yulinlin.mcp.api.McpCallContext;

/** 工具实现。input 是 {@link ArgumentBinder} 绑定后的参数（默认就是参数 JsonNode）。 */
@FunctionalInterface
@McpSpi
public interface ToolHandler {
    Object execute(McpCallContext context, Object input) throws Exception;
}
