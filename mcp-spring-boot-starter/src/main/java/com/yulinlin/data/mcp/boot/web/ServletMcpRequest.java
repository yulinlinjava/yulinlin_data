package com.yulinlin.data.mcp.boot.web;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.transport.McpRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/**
 * Servlet 请求适配。客户端地址取 {@code getRemoteAddr()}：部署在反向代理后时需配置
 * {@code server.forward-headers-strategy}，否则得到的是代理地址。
 */
@McpInternal
public final class ServletMcpRequest implements McpRequest {
    private final HttpServletRequest request;

    public ServletMcpRequest(HttpServletRequest request) { this.request = request; }

    @Override public String method() { return request.getMethod(); }
    @Override public List<String> headers(String name) {
        var values = request.getHeaders(name);
        return values == null ? List.of() : Collections.list(values);
    }
    @Override public String remoteAddress() { return request.getRemoteAddr(); }
    @Override public boolean secure() { return request.isSecure(); }
    @Override public String scheme() { return request.getScheme(); }
    @Override public String serverName() { return request.getServerName(); }
    @Override public int serverPort() { return request.getServerPort(); }
    @Override public String contextPath() { return request.getContextPath(); }
    @Override public String contentType() { return request.getContentType(); }
    @Override public long contentLength() { return request.getContentLengthLong(); }
    @Override public InputStream body() throws IOException { return request.getInputStream(); }
}
