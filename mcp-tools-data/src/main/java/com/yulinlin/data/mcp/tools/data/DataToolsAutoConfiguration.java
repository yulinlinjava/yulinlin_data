package com.yulinlin.data.mcp.tools.data;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.cache.CacheRegistry;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 数据工具（data.*）与表结构资源。{@code yulinlin.mcp.enabled=true} 且配置了
 * {@code yulinlin.mcp.tools.data.groups}（或 write-groups）时生效；工具和资源由 MCP 自动配置按 ToolProvider / ResourceProvider 收集。
 * 需要容器中有 {@link McpAuthorizer}（mcp-spring-boot-starter 默认提供）；有 {@link IdempotencyStore} 时 data.execute 支持 requestId。
 */
@AutoConfiguration(afterName = "com.yulinlin.data.mcp.boot.McpAutoConfiguration")
@ConditionalOnProperty(prefix = "yulinlin.mcp", name = "enabled", havingValue = "true")
@Conditional(DataToolsAutoConfiguration.OnGroupsConfigured.class)
@EnableConfigurationProperties(DataToolsProperties.class)
public class DataToolsAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public DataService mcpDataService(DataToolsProperties properties, ObjectMapper json, ObjectProvider<CacheRegistry> caches,
                                      ObjectProvider<IdempotencyStore> idempotency) {
        return new DataService(properties, json, caches::getIfAvailable, idempotency.getIfUnique());
    }

    @Bean
    @ConditionalOnMissingBean
    public DataAccess mcpDataAccess(McpAuthorizer authorizer) { return new DataAccess(authorizer); }

    @Bean
    @ConditionalOnMissingBean
    public DataTools mcpDataTools(DataService data, DataAccess access, ObjectMapper json) { return new DataTools(data, access, json); }

    @Bean
    @ConditionalOnMissingBean
    public DataSchemaResources mcpDataSchemaResources(DataService data, DataAccess access, ObjectMapper json) {
        return new DataSchemaResources(data, access, json);
    }

    /** 内置提示词：data.safe_modify、data.analyze_table（调用方还需要能调用模板用到的工具）。 */
    @Bean
    @ConditionalOnMissingBean
    public DataPrompts mcpDataPrompts() { return new DataPrompts(); }

    /** 启动时解析数据源组：配置的组不存在、类型不支持或写入组不是 JDBC 时启动失败。 */
    @Bean
    public SmartInitializingSingleton mcpDataToolsInitialize(DataService data) { return data::initialize; }

    static class OnGroupsConfigured extends SpringBootCondition {
        @Override
        public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
            var binder = Binder.get(context.getEnvironment());
            boolean configured = configured(binder, "yulinlin.mcp.tools.data.groups") || configured(binder, "yulinlin.mcp.tools.data.write-groups");
            return configured ? ConditionOutcome.match("yulinlin.mcp.tools.data 已配置 groups 或 write-groups")
                    : ConditionOutcome.noMatch("yulinlin.mcp.tools.data.groups / write-groups 未配置");
        }

        private static boolean configured(Binder binder, String name) {
            return binder.bind(name, Bindable.listOf(String.class)).map(list -> !list.isEmpty()).orElse(false);
        }
    }
}
