package com.yulinlin.data.mcp.api.security;

import java.util.Objects;
import java.util.Set;

/**
 * 凭证所属账号的权限快照。
 *
 * @param permissions 账号拥有的权限码（由应用定义，默认 RBAC 授权器读取其中 {@code mcp:} 开头的部分）
 * @param source      应用原生用户对象（例如 security 模块的 IUserDetails），供接入层绑定安全上下文；框架不解释
 */
public record Account(String id, String name, Set<String> roles, Set<String> permissions, Object source) {
    public Account {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("账号 id 不能为空");
        name = name == null ? id : name;
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    public static Account of(String id) { return new Account(id, id, Set.of(), Set.of(), null); }

    @Override public boolean equals(Object o) { return o instanceof Account a && id.equals(a.id); }

    @Override public int hashCode() { return Objects.hash(id); }

    @Override public String toString() { return "Account[" + id + "]"; }
}
