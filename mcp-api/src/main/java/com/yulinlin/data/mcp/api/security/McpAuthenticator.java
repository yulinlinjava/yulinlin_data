package com.yulinlin.data.mcp.api.security;

import com.yulinlin.data.mcp.api.McpSpi;

import com.yulinlin.data.mcp.api.transport.McpRequest;

/**
 * 认证方式 SPI。默认提供静态令牌认证器；OAuth、网关签名等可另行实现，多个实现按顺序依次尝试。
 */
@McpSpi
public interface McpAuthenticator {
    /** 稳定的类型标识，写入 {@link Credential#type()}，用于 {@link #refresh} 找回对应认证器。 */
    String type();

    /**
     * 请求不含本认证器能识别的凭证时返回 null，交给下一个；能识别但无效时抛出
     * {@code McpException(401)}。热路径：应使用缓存，不要同步查库。
     */
    Credential authenticate(McpRequest request);

    /** 后台任务等延迟执行前重新确认凭证仍然有效；失效返回 null。默认认为不变。 */
    default Credential refresh(Credential credential) { return credential; }
}
