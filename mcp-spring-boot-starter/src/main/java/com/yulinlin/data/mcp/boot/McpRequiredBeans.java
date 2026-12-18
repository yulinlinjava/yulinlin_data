package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.security.AccountResolver;
import com.yulinlin.data.mcp.api.store.SettingStore;
import com.yulinlin.data.mcp.api.store.TokenStore;
import org.springframework.beans.factory.ObjectProvider;
import java.util.Map;

/** 必需 SPI 缺失时给出可操作的启动错误，而不是 Spring 的 NoSuchBeanDefinitionException。 */
final class McpRequiredBeans {
    private static final String GUIDE = "（最小接入说明见 doc/mcp/integration.md「不使用全家桶」）";
    private static final Map<Class<?>, String> HINTS = Map.of(
            TokenStore.class, "引入 mcp-store-orm（yulinlin ORM 专用表 yulinlin_mcp_token），或注册自己的 TokenStore 实现"
                    + "并继承 mcp-api test-jar 中的 TokenStoreContract 验证",
            SettingStore.class, "引入 mcp-store-orm（yulinlin_mcp_setting，保存全局开关），或注册自己的 SettingStore 实现"
                    + "并继承 SettingStoreContract 验证",
            AccountResolver.class, "引入 security 模块（从 UserStore / ISecurityManager 加载账号），或注册 AccountResolver，"
                    + "把凭证所属账号 id 解析为 Account（权限码供 McpAuthorizer 判断）");

    private McpRequiredBeans() { }

    static <T> T require(ObjectProvider<T> provider, Class<T> type) {
        T value = provider.getIfUnique();
        if (value != null) return value;
        throw new IllegalStateException("MCP 缺少必需的 " + type.getName() + " Bean：" + HINTS.get(type) + GUIDE);
    }
}
