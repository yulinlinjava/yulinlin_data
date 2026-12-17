package com.yulinlin.data.mcp.server.interceptor;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpResponse;
import com.yulinlin.data.mcp.server.McpServerProperties;
import java.io.IOException;

/**
 * 最先执行、不查库：HTTP 方法、HTTPS 与 Origin（{@link OriginPolicy}）、Content-Type、Accept、请求体大小，并读入请求体。
 * 限制值每次从配置读取，修改配置对象立即生效。
 */
@McpInternal
public final class FrameGuardInterceptor implements McpInterceptor {
    private final McpServerProperties.Transport transport;
    private final OriginPolicy origins;

    public FrameGuardInterceptor(McpServerProperties.Transport transport) {
        this.transport = transport;
        this.origins = new OriginPolicy(transport);
    }

    @Override public int order() { return FRAME_GUARD; }

    @Override
    public McpResponse intercept(McpExchange exchange, Chain chain) throws IOException {
        var request = exchange.request();
        if (!"POST".equalsIgnoreCase(request.method())) return McpResponse.empty(405).withHeader("Allow", "POST");
        origins.check(request);
        String contentType = request.contentType();
        if (contentType == null || !contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/json"))
            return McpResponse.empty(415);
        String accept = request.header("Accept");
        if (accept != null && !accept.contains("application/json") && !accept.contains("*/*")) return McpResponse.empty(406);
        long max = transport.getMaxRequestBytes().toBytes();
        if (request.contentLength() > max) return McpResponse.empty(413);
        byte[] bytes;
        try (var in = request.body()) { bytes = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, max + 1)); }
        if (bytes.length > max) return McpResponse.empty(413);
        exchange.body(bytes);
        return chain.proceed(exchange);
    }
}
