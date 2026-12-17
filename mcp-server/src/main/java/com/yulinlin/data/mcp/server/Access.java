package com.yulinlin.data.mcp.server;

import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.Objects;

/** 权限求值：凭证 scope 覆盖 且 账号本身拥有（McpAuthorizer）。只读内存快照，不查库。 */
public final class Access {
    private final McpAuthorizer authorizer;

    public Access(McpAuthorizer authorizer) { this.authorizer = Objects.requireNonNull(authorizer, "authorizer"); }

    public boolean allowed(Subject subject, Permission permission, boolean readOnly) {
        return subject.scope().covers(permission, readOnly) && authorizer.check(subject.account(), permission);
    }

    public McpAuthorizer authorizer() { return authorizer; }
}
