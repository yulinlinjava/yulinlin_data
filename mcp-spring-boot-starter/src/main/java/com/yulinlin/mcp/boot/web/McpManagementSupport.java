package com.yulinlin.mcp.boot.web;

import com.yulinlin.mcp.api.error.McpException;
import com.yulinlin.mcp.api.security.Account;
import com.yulinlin.mcp.auth.token.McpTokenService;
import com.yulinlin.mcp.auth.token.McpTokenService.Actor;
import com.yulinlin.mcp.boot.security.Accounts;
import com.yulinlin.security.auth.ISecurityManager;
import com.yulinlin.starter.domain.R;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

/** 管理接口公共部分：当前账号、管理员校验、请求防护、McpException → 带状态码的 R。 */
abstract class McpManagementSupport {
    protected final McpTokenService tokens;
    protected final ISecurityManager security;
    protected final McpManagementGuard guard;

    McpManagementSupport(McpTokenService tokens, ISecurityManager security, McpManagementGuard guard) {
        this.tokens = tokens;
        this.security = security;
        this.guard = guard;
    }

    protected Account account() { return Accounts.of(security.requireUser()); }

    protected Account manager() {
        var account = account();
        if (!tokens.canManage(account)) throw McpException.forbidden("无 MCP 管理权限");
        return account;
    }

    /** 读请求：校验来源并返回操作人。 */
    protected Actor reader(HttpServletRequest request) {
        guard.checkRead(request);
        return new Actor(account(), request.getRemoteAddr());
    }

    /** 写请求：校验来源与管理请求头并返回操作人。 */
    protected Actor writer(HttpServletRequest request) {
        guard.checkWrite(request);
        return new Actor(account(), request.getRemoteAddr());
    }

    /** 管理接口沿用 MCP 的状态码语义，不被包装成 200。 */
    @ExceptionHandler(McpException.class)
    public ResponseEntity<R<?>> mcpError(McpException e) {
        var body = new R<>(null, e.status(), e.getMessage());
        return ResponseEntity.status(e.status()).header("Cache-Control", "no-store").body(body);
    }
}
