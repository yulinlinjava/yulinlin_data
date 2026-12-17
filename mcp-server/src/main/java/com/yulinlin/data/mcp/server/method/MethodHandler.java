package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpSpi;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.server.McpExchange;
import java.util.Set;

/** 一组 JSON-RPC 方法的处理器。返回 result；错误抛 {@link com.yulinlin.data.mcp.api.error.McpException}。 */
@McpSpi
public interface MethodHandler {
    Set<String> methods();

    JsonNode handle(McpExchange exchange) throws Exception;
}
