package com.yulinlin.data.mcp.boot.web;

import com.yulinlin.data.mcp.api.store.McpTokenStatus;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.mcp.auth.token.McpTokenService.IssueRequest;
import com.yulinlin.data.mcp.auth.token.McpTokenService.UpdateRequest;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.security.annotation.ApiLimit;
import com.yulinlin.data.security.annotation.ApiLogin;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.limit.LimitBy;
import com.yulinlin.data.starter.domain.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 管理接口（登录用户）。所有请求校验 Origin；写操作另需请求头 {@code X-MCP-Action: mcp-management}。
 * 所有登录用户可管理自己的令牌；拥有 {@code mcp:manage} 的账号可管理全部、代他人签发、设置 attributes、切换全局开关。
 * 审计列表与令牌用量接口见 {@link McpAuditController}（仅在应用提供 AuditQuery 时注册）。
 */
@RestController
@RequestMapping("${yulinlin.mcp.management.path:/api/mcp}")
@ApiLogin
@ApiCrypto(false)
public class McpManagementController extends McpManagementSupport {
    private final McpAuthentication authentication;
    private final ToolRegistry tools;

    public McpManagementController(McpTokenService tokens, McpAuthentication authentication, ToolRegistry tools,
                                   ISecurityManager security, McpManagementGuard guard) {
        super(tokens, security, guard);
        this.authentication = authentication;
        this.tools = tools;
    }

    private static void noStore(HttpServletResponse response) { response.setHeader("Cache-Control", "no-store"); }

    // ------------------------------------------------------------ 全局

    @GetMapping
    @ApiLimit(count = 60, interval = "1m", by = LimitBy.IP)
    public R<?> state(HttpServletRequest request) {
        var account = reader(request).account();
        return R.ok(Map.of("enabled", authentication.enabled(), "manager", tokens.canManage(account), "canUse", tokens.canUse(account)));
    }

    @PutMapping
    @ApiLimit(count = 10, interval = "1m", by = LimitBy.IP)
    public R<?> enabled(@RequestBody Enable body, HttpServletRequest request) {
        writer(request);
        manager();
        authentication.enable(body.enabled());
        return R.ok();
    }

    /** 当前账号有调用权限的工具，供签发令牌时选择范围。 */
    @GetMapping("/tools")
    public R<?> tools(HttpServletRequest request) {
        return R.ok(tools.catalog(reader(request).account()).stream().map(t -> {
            var m = new LinkedHashMap<String, Object>();
            m.put("name", t.name());
            m.put("description", t.description());
            m.put("readOnly", t.readOnly());
            m.put("permission", t.invokePermission().toString());
            return m;
        }).toList());
    }

    // ------------------------------------------------------------ 令牌

    @GetMapping("/credentials")
    public R<?> list(@RequestParam(required = false) String owner, @RequestParam(required = false) McpTokenStatus status,
                     @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "1") int page,
                     @RequestParam(defaultValue = "20") int size, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return R.ok(tokens.list(reader(request), owner, status, keyword, page, size));
    }

    @GetMapping("/credentials/{id}")
    public R<?> get(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return R.ok(tokens.get(reader(request), id));
    }

    /** 签发；返回的 token 明文只出现这一次。 */
    @PostMapping("/credentials")
    @ApiLimit(count = 10, interval = "1m", by = LimitBy.IP)
    public R<?> issue(@RequestBody IssueRequest body, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return R.ok(tokens.issue(writer(request), body));
    }

    @PatchMapping("/credentials/{id}")
    @ApiLimit(count = 30, interval = "1m", by = LimitBy.IP)
    public R<?> update(@PathVariable String id, @RequestBody UpdateRequest body, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return R.ok(tokens.update(writer(request), id, body));
    }

    /** 重新生成密钥；graceSeconds 内旧令牌仍可用。 */
    @PostMapping("/credentials/{id}/rotate")
    @ApiLimit(count = 10, interval = "1m", by = LimitBy.IP)
    public R<?> rotate(@PathVariable String id, @RequestBody(required = false) Rotate body, HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        return R.ok(tokens.rotate(writer(request), id, body == null ? 0 : body.graceSeconds()));
    }

    @PostMapping("/credentials/{id}/disable")
    public R<?> disable(@PathVariable String id, HttpServletRequest request) { return R.ok(tokens.disable(writer(request), id)); }

    @PostMapping("/credentials/{id}/enable")
    public R<?> enable(@PathVariable String id, HttpServletRequest request) { return R.ok(tokens.enable(writer(request), id)); }

    /** 撤销，不可恢复。 */
    @PostMapping("/credentials/{id}/revoke")
    public R<?> revoke(@PathVariable String id, HttpServletRequest request) { return R.ok(tokens.revoke(writer(request), id)); }

    /** 物理删除，仅限已撤销或已过期的令牌。 */
    @DeleteMapping("/credentials/{id}")
    public R<?> delete(@PathVariable String id, HttpServletRequest request) {
        tokens.delete(writer(request), id);
        return R.ok();
    }

    public record Enable(boolean enabled) { }

    public record Rotate(long graceSeconds) { }
}
