package com.yulinlin.data.mcp.api.security;

import java.util.Map;
import java.util.Objects;

/**
 * 认证器产出的凭证信息（令牌、OAuth client 等），不含任何密钥。
 *
 * @param type       产生它的认证器类型，例如 {@code token}
 * @param id         凭证标识，审计和任务归属使用
 * @param name       显示名称
 * @param accountId  所属账号，由 {@link AccountResolver} 加载当前权限
 * @param scope      访问范围
 * @param attributes 业务属性，框架只透传不解释
 * @param rateLimit  每分钟调用上限，0 表示不限
 */
public record Credential(String type, String id, String name, String accountId, Scope scope,
                         Map<String, String> attributes, int rateLimit) {
    public Credential {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
        if (accountId == null || accountId.isBlank()) throw new IllegalArgumentException("accountId 不能为空");
        name = name == null ? id : name;
        scope = scope == null ? Scope.unrestricted() : scope;
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
        if (rateLimit < 0) throw new IllegalArgumentException("rateLimit 不能为负数");
    }
}
