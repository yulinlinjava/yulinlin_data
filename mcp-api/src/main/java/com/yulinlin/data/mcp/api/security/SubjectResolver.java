package com.yulinlin.data.mcp.api.security;

import com.yulinlin.data.mcp.api.McpSpi;

import com.yulinlin.data.mcp.api.transport.McpRequest;

/** 请求级认证：全局开关、认证器链、账号加载与 {@code mcp:*:use} 校验。失败抛出 McpException（401 / 403）。 */
@FunctionalInterface
@McpSpi
public interface SubjectResolver {
    Subject authenticate(McpRequest request);
}
