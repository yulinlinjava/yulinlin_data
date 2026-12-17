package com.yulinlin.data.mcp.tools.data;

import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.Objects;

/**
 * 数据源组级权限：{@code data:<group>:read}、{@code data:<group>:write}。
 * 与服务端工具链的授权规则一致：凭证 scope 覆盖 且 账号本身拥有（{@link McpAuthorizer}），只读内存快照。
 * 工具的固定权限由 ToolDefinition.permissions(args) 声明、在调用前统一校验；这里用于调用中才能确定的检查
 * （data.sources 列表过滤、resources 读取）。
 */
public final class DataAccess {
    private final McpAuthorizer authorizer;

    public DataAccess(McpAuthorizer authorizer) { this.authorizer = Objects.requireNonNull(authorizer, "authorizer"); }

    public static Permission read(String group) { return Permission.of("data", group, "read"); }

    public static Permission write(String group) { return Permission.of("data", group, "write"); }

    /** readOnlyTool：发起检查的工具或资源是否只读（凭证的 {@code @readonly} 只覆盖只读工具）。 */
    public boolean allowed(Subject subject, Permission permission, boolean readOnlyTool) {
        return subject.scope().covers(permission, readOnlyTool) && authorizer.check(subject.account(), permission);
    }

    public boolean canRead(Subject subject, String group, boolean readOnlyTool) {
        try { return allowed(subject, read(group), readOnlyTool); }
        catch (IllegalArgumentException invalidGroupName) { return false; }
    }

    public void requireRead(Subject subject, String group, boolean readOnlyTool) {
        if (!canRead(subject, group, readOnlyTool)) throw McpToolException.permissionDenied("没有数据源组 " + group + " 的读权限（data:" + group + ":read）");
    }
}
