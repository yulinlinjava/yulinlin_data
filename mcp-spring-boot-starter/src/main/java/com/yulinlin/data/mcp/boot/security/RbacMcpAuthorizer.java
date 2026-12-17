package com.yulinlin.data.mcp.boot.security;

import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.PermissionPattern;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 默认授权：对接 security 模块 RBAC。账号权限码中以 {@code mcp:} 开头的部分解析为权限模式：
 * <ul>
 *   <li>{@code mcp:use} —— 可以使用 MCP（签发自己的令牌、连接），等价于 {@code mcp:*:use}</li>
 *   <li>{@code mcp:manage} —— 管理所有人的令牌、全局开关、查看审计，等价于 {@code mcp:*:manage}</li>
 *   <li>{@code mcp:*} —— 全部 MCP 权限</li>
 *   <li>{@code mcp:<type>:<id>:<action>} —— 任意三元组模式（每段支持 {@code *} 与 {@code |}），
 *       例如 {@code mcp:tool:data.*:invoke}、{@code mcp:data:orders:read|write}</li>
 * </ul>
 * 只读内存中的账号快照，不查库；无法解析的权限码忽略。
 */
public final class RbacMcpAuthorizer implements McpAuthorizer {
    public static final String PREFIX = "mcp:";
    private static final Map<String, PermissionPattern> SHORTHANDS = Map.of(
            "*", new PermissionPattern("*", "*", "*"),
            "use", PermissionPattern.of(Permission.MCP_USE),
            "manage", PermissionPattern.of(Permission.MCP_MANAGE));
    private final Map<String, Optional<PermissionPattern>> patterns = new ConcurrentHashMap<>();

    @Override
    public boolean check(Account account, Permission permission) {
        if (account == null || permission == null) return false;
        for (String code : account.permissions()) {
            if (code == null || !code.startsWith(PREFIX)) continue;
            var pattern = patterns.computeIfAbsent(code, RbacMcpAuthorizer::parse);
            if (pattern.isPresent() && pattern.get().matches(permission)) return true;
        }
        return false;
    }

    private static Optional<PermissionPattern> parse(String code) {
        String body = code.substring(PREFIX.length());
        var shorthand = SHORTHANDS.get(body);
        if (shorthand != null) return Optional.of(shorthand);
        try { return Optional.of(PermissionPattern.parse(body)); }
        catch (IllegalArgumentException ignored) { return Optional.empty(); }
    }
}
