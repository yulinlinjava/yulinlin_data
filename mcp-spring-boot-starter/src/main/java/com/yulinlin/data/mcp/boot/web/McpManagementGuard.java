package com.yulinlin.data.mcp.boot.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 管理接口的请求校验。默认实现 {@link DefaultMcpManagementGuard}：所有请求校验 Origin（规则与 MCP 端点相同，不要求 HTTPS），
 * 写操作另外要求请求头 {@code X-MCP-Action: mcp-management}（触发 CORS 预检，防 CSRF）。
 */
public interface McpManagementGuard {
    String HEADER = "X-MCP-Action";
    String VALUE = "mcp-management";

    /** 所有管理请求（含读）；不通过时抛异常。 */
    default void checkRead(HttpServletRequest request) { }

    /** 写操作；不通过时抛异常。 */
    void checkWrite(HttpServletRequest request);
}
