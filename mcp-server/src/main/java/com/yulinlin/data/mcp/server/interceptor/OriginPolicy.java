package com.yulinlin.data.mcp.server.interceptor;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import com.yulinlin.data.mcp.server.McpServerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.net.URI;
import java.util.Set;

/**
 * 传输来源校验：开启 require-https（默认关闭，便于内网管理系统）时远程请求必须 HTTPS（本机回环除外）；
 * 浏览器带来的 Origin 必须同源或在 allowed-origins 中。
 * MCP 端点（{@link FrameGuardInterceptor}）与管理接口共用同一份规则和配置。
 */
public final class OriginPolicy {
    private static final Logger log = LoggerFactory.getLogger(OriginPolicy.class);
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private static final Set<String> LOCAL_NAMES = Set.of("localhost", "127.0.0.1", "::1", "[::1]");
    private final McpServerProperties.Transport transport;

    public OriginPolicy(McpServerProperties.Transport transport) { this.transport = transport; }

    /** HTTPS（按配置）+ Origin，不通过时抛 403。 */
    public void check(McpRequest request) {
        boolean local = LOOPBACK.contains(request.remoteAddress()) && LOCAL_NAMES.contains(request.serverName());
        if (transport.isRequireHttps() && !request.secure() && !local) throw McpException.forbidden("远程 MCP 需要 HTTPS");
        checkOrigin(request);
    }

    /** 只校验 Origin：没有 Origin 头（非浏览器）直接通过；否则必须同源或在 allowed-origins 中，不通过时抛 403。 */
    public void checkOrigin(McpRequest request) {
        String origin = request.header("Origin");
        if (origin == null) return;
        try {
            URI uri = URI.create(origin);
            int port = uri.getPort() < 0 ? ("https".equals(uri.getScheme()) ? 443 : 80) : uri.getPort();
            if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !uri.getRawPath().isEmpty() || !Set.of("http", "https").contains(uri.getScheme()))
                throw new IllegalArgumentException();
            boolean sameOrigin = uri.getHost().equalsIgnoreCase(request.serverName()) && port == request.serverPort()
                    && uri.getScheme().equalsIgnoreCase(request.scheme());
            if (!sameOrigin && !transport.getAllowedOrigins().contains(origin)) throw new IllegalArgumentException();
        } catch (RuntimeException e) {
            log.warn("MCP Origin 校验失败: Origin={}, serverName={}, serverPort={}, scheme={}; 请检查可信反向代理的转发配置",
                    safeOrigin(origin), safe(request.serverName()), request.serverPort(), safe(request.scheme()));
            throw McpException.forbidden("MCP 请求来源不合法");
        }
    }

    private static String safe(String value) {
        if (value == null) return "null";
        String clean = value.replaceAll("\\p{Cntrl}", "?");
        return clean.substring(0, Math.min(clean.length(), 256));
    }

    private static String safeOrigin(String origin) {
        try {
            var uri = URI.create(origin);
            if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || (uri.getRawPath() != null && !uri.getRawPath().isEmpty()))
                return safe(uri.getScheme() + "://" + uri.getHost() + ":" + uri.getPort() + "/[redacted]");
            return safe(origin);
        } catch (RuntimeException e) {
            return "[malformed Origin]";
        }
    }
}
