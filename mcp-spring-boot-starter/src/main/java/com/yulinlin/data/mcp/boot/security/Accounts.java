package com.yulinlin.data.mcp.boot.security;

import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.security.auth.IUserDetails;

/** security 模块用户 → MCP 账号快照；source 保留原用户对象，供工具执行时绑定 SecurityContext。 */
public final class Accounts {
    private Accounts() { }

    public static Account of(IUserDetails user) {
        if (user == null) return null;
        return new Account(user.getUserId(), user.getUsername(), user.getRoles(), user.getPermissions(), user);
    }
}
