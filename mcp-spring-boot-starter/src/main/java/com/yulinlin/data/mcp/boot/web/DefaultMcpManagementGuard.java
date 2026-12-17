package com.yulinlin.data.mcp.boot.web;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.server.interceptor.OriginPolicy;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 所有管理请求校验 Origin（同源或 yulinlin.mcp.transport.allowed-origins，与 MCP 端点同一份配置），不要求 HTTPS；
 * 写操作另外要求 {@code X-MCP-Action: mcp-management} 请求头。
 */
public final class DefaultMcpManagementGuard implements McpManagementGuard {
    private final OriginPolicy origins;

    public DefaultMcpManagementGuard(OriginPolicy origins) { this.origins = origins; }

    @Override
    public void checkRead(HttpServletRequest request) { origins.checkOrigin(new ServletMcpRequest(request)); }

    @Override
    public void checkWrite(HttpServletRequest request) {
        checkRead(request);
        if (!VALUE.equals(request.getHeader(HEADER))) throw McpException.forbidden("缺少 MCP 管理请求标识");
    }
}
