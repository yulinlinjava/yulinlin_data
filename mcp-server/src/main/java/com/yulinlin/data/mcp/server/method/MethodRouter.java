package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpResponse;
import java.util.*;

/** 请求级拦截器链的终点：通知返回 202，其余按方法名分派。 */
@McpInternal
public final class MethodRouter {
    private final Map<String, MethodHandler> handlers;

    public MethodRouter(Collection<MethodHandler> handlers) {
        var map = new LinkedHashMap<String, MethodHandler>();
        for (var handler : handlers)
            for (var method : handler.methods())
                if (map.putIfAbsent(method, handler) != null) throw new IllegalArgumentException("Duplicate MCP method: " + method);
        this.handlers = Map.copyOf(map);
    }

    public Set<String> methods() { return handlers.keySet(); }

    public McpResponse route(McpExchange exchange) throws Exception {
        String method = exchange.method();
        if (exchange.id() == null) {
            if (method.startsWith("notifications/")) return McpResponse.empty(202);
            throw new McpException(400, -32600, "Request id required", Map.of(), 0);
        }
        var handler = handlers.get(method);
        if (handler == null) throw new McpException(exchange.modern() ? 404 : 200, -32601, "Method not found", Map.of(), 0);
        return McpResponse.result(exchange.id(), handler.handle(exchange));
    }
}
