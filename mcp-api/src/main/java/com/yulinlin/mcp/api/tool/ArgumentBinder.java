package com.yulinlin.mcp.api.tool;

import com.yulinlin.mcp.api.McpSpi;

import com.fasterxml.jackson.databind.JsonNode;
import com.yulinlin.mcp.api.error.McpToolException;

/**
 * 把已通过 JSON Schema 校验的参数绑定成工具输入（例如 DTO + Bean Validation）。
 * 在授权与审计之前执行；不合法时抛出带字段路径的 {@link McpToolException#invalidArgument}。
 */
@FunctionalInterface
@McpSpi
public interface ArgumentBinder {
    ArgumentBinder IDENTITY = arguments -> arguments;

    Object bind(JsonNode arguments) throws McpToolException;
}
