package com.yulinlin.data.mcp.api.security;

import java.util.Objects;

/** 一次请求的调用方：凭证 + 账号权限快照。由认证拦截器产出，之后整个请求不再重新加载。 */
public record Subject(Credential credential, Account account) {
    public Subject {
        Objects.requireNonNull(credential, "credential");
        Objects.requireNonNull(account, "account");
        if (!credential.accountId().equals(account.id())) throw new IllegalArgumentException("凭证与账号不一致");
    }

    public String credentialId() { return credential.id(); }
    public String accountId() { return account.id(); }
    public Scope scope() { return credential.scope(); }
}
