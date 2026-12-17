package com.yulinlin.data.mcp.api.transport;

import com.yulinlin.data.mcp.api.McpSpi;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** 与 Servlet 无关的 HTTP 请求视图，由接入层适配。认证器和请求级拦截器只读它。 */
@McpSpi
public interface McpRequest {
    /** HTTP 方法，例如 POST。 */
    String method();

    /** 同名请求头的全部值（大小写不敏感），没有时返回空列表。 */
    List<String> headers(String name);

    default String header(String name) {
        var values = headers(name);
        return values.isEmpty() ? null : values.getFirst();
    }

    /** 客户端地址；部署在反向代理后时由接入层负责按可信代理解析。 */
    String remoteAddress();

    boolean secure();

    String scheme();

    String serverName();

    int serverPort();

    String contextPath();

    String contentType();

    /** 未知时为 -1。 */
    long contentLength();

    InputStream body() throws IOException;
}
