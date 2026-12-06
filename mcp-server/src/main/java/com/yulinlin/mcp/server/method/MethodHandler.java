package com.yulinlin.mcp.server.method;

import com.yulinlin.mcp.api.McpSpi;

import com.fasterxml.jackson.databind.JsonNode;
import com.yulinlin.mcp.server.McpExchange;
import java.util.Set;

/** 一组 JSON-RPC 方法的处理器。返回 result；错误抛 {@link com.yulinlin.mcp.api.error.McpException}。 */
@McpSpi
public interface MethodHandler {
    Set<String> methods();

    JsonNode handle(McpExchange exchange) throws Exception;
}
