package com.yulinlin.data.mcp.api.security;

import com.yulinlin.data.mcp.api.McpSpi;

/** 按稳定账号 id 加载当前权限快照；账号不存在或已禁用时返回 null。 */
@FunctionalInterface
@McpSpi
public interface AccountResolver {
    Account load(String accountId);
}
