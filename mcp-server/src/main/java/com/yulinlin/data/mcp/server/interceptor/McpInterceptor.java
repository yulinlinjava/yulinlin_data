package com.yulinlin.data.mcp.server.interceptor;

import com.yulinlin.data.mcp.api.McpSpi;

import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpResponse;
import java.io.IOException;

/**
 * 请求级拦截器，按 {@link #order()} 升序执行：FrameGuard(100) → ProtocolCodec(200) → Authentication(300)
 * → RateLimit(400) → 自定义（默认 1000）→ 方法路由。失败时抛出 {@link com.yulinlin.data.mcp.api.error.McpException}。
 */
@McpSpi
public interface McpInterceptor {
    int FRAME_GUARD = 100;
    int PROTOCOL_CODEC = 200;
    int AUTHENTICATION = 300;
    int RATE_LIMIT = 400;

    default int order() { return 1000; }

    McpResponse intercept(McpExchange exchange, Chain chain) throws IOException;

    @FunctionalInterface
    interface Chain {
        McpResponse proceed(McpExchange exchange) throws IOException;
    }
}
