package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.server.Access;
import java.util.List;
import java.util.Objects;

/** 按 {@code tool.permissions(args)} 逐条授权：凭证 scope 覆盖且账号拥有。只读内存快照。 */
@McpInternal
public final class AuthorizationInterceptor implements ToolInterceptor {
    private final Access access;

    public AuthorizationInterceptor(Access access) { this.access = Objects.requireNonNull(access); }

    @Override public int order() { return AUTHORIZATION; }

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        var tool = invocation.tool();
        var subject = invocation.context().subject();
        List<Permission> permissions;
        try {
            permissions = tool.permissions(invocation.arguments());
        } catch (IllegalArgumentException e) {
            throw McpToolException.invalidArgument(e.getMessage() == null ? "无法根据参数确定所需权限" : e.getMessage(), List.of());
        }
        for (var permission : permissions) {
            if (!subject.scope().covers(permission, tool.readOnly()))
                throw McpToolException.permissionDenied("当前凭证的 scope 不包含权限 " + permission);
            if (!access.authorizer().check(subject.account(), permission))
                throw McpToolException.permissionDenied("当前账号没有权限 " + permission);
        }
        return chain.proceed(invocation);
    }
}
