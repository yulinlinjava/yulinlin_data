package com.yulinlin.data.mcp.boot.web;

import com.yulinlin.data.mcp.api.audit.AuditCriteria;
import com.yulinlin.data.mcp.api.audit.AuditQuery;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.security.annotation.ApiLogin;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.starter.domain.R;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 审计列表（管理员）与令牌用量（令牌所属人或管理员）。只在应用提供 {@link AuditQuery} 实现时注册。 */
@RestController
@RequestMapping("${yulinlin.mcp.management.path:/api/mcp}")
@ApiLogin
@ApiCrypto(false)
public class McpAuditController extends McpManagementSupport {
    private final AuditQuery audit;

    public McpAuditController(McpTokenService tokens, AuditQuery audit, ISecurityManager security, McpManagementGuard guard) {
        super(tokens, security, guard);
        this.audit = audit;
    }

    /** 该令牌最近 50 次调用。 */
    @GetMapping("/credentials/{id}/usage")
    public R<?> usage(@PathVariable String id, HttpServletRequest request) {
        var token = tokens.get(reader(request), id);
        return R.ok(audit.list(AuditCriteria.credential(token.id(), 50)));
    }

    @GetMapping("/audit")
    public R<?> audit(@RequestParam(required = false) String credentialId, @RequestParam(required = false) String accountId,
                      @RequestParam(required = false) String tool, @RequestParam(required = false) Long from,
                      @RequestParam(required = false) Long to, @RequestParam(defaultValue = "1") int page,
                      @RequestParam(defaultValue = "50") int size, HttpServletRequest request) {
        reader(request);
        manager();
        return R.ok(audit.list(new AuditCriteria(credentialId, accountId, tool, from, to, page, size)));
    }
}
