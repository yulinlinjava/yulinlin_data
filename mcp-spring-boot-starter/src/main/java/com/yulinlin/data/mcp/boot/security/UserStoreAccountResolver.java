package com.yulinlin.data.mcp.boot.security;

import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.AccountResolver;
import com.yulinlin.data.security.auth.IUserDetails;
import java.util.function.Function;

/** 默认账号加载：优先用应用的 UserStore，否则用 ISecurityManager#getUserDetails(userId)。 */
public final class UserStoreAccountResolver implements AccountResolver {
    private final Function<String, IUserDetails> users;

    public UserStoreAccountResolver(Function<String, IUserDetails> users) { this.users = users; }

    @Override
    public Account load(String accountId) { return Accounts.of(users.apply(accountId)); }
}
