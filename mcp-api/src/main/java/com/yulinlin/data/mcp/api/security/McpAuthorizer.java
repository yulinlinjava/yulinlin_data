package com.yulinlin.data.mcp.api.security;

import com.yulinlin.data.mcp.api.McpSpi;

/**
 * 唯一的授权 SPI：账号本身是否拥有某个权限。scope 只负责收窄，二者都通过才允许。
 * 默认实现对接 security 模块 RBAC（权限码 {@code mcp:} + 三元组，支持通配）。
 * 实现应只读内存中的账号快照，不要在这里查库。
 */
@FunctionalInterface
@McpSpi
public interface McpAuthorizer {
    boolean check(Account account, Permission permission);
}
