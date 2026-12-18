package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.cluster.InvalidationBus;
import com.yulinlin.data.mcp.api.cluster.RateLimiter;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.resource.ResourceProvider;
import com.yulinlin.data.mcp.api.security.AccountResolver;
import com.yulinlin.data.mcp.api.security.McpAuthenticator;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.*;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.auth.McpAuthProperties;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.local.LocalInvalidationBus;
import com.yulinlin.data.mcp.auth.local.LocalRateLimiter;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.mcp.auth.token.TokenAuthenticator;
import com.yulinlin.data.mcp.boot.annotation.AnnotatedToolFactory;
import com.yulinlin.data.mcp.boot.annotation.McpToolAnnotationProcessor;
import com.yulinlin.data.mcp.boot.security.RbacMcpAuthorizer;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.McpServerProperties;
import com.yulinlin.data.mcp.server.audit.LogAuditSink;
import com.yulinlin.data.mcp.server.interceptor.McpInterceptor;
import com.yulinlin.data.mcp.server.method.MethodHandler;
import com.yulinlin.data.mcp.server.tool.ToolInterceptor;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import java.time.Clock;
import java.util.concurrent.*;

/**
 * MCP v2 自动配置（{@code yulinlin.mcp.enabled=true} 时生效）。
 * <p>
 * 本类只依赖必选模块（mcp-api / mcp-server / mcp-auth）。可选模块按类是否存在装配，见 {@link McpOptionalConfigurations}：
 * mcp-store-orm（默认存储）、security（账号加载、SecurityContext）、Servlet 端点、管理接口（security + starter 的 R）。
 * 除 McpServer 外每个组件都可以用同类型 Bean 替换；自定义 McpInterceptor / ToolInterceptor / MethodHandler /
 * ToolProvider / ResourceProvider / PromptProvider Bean 自动加入。最小接入需要的 Bean 见 doc/mcp/integration.md「不使用全家桶」。
 */
@AutoConfiguration(after = {JacksonAutoConfiguration.class, ValidationAutoConfiguration.class})
@ConditionalOnProperty(prefix = "yulinlin.mcp", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({McpServerProperties.class, McpAuthProperties.class, McpManagementProperties.class})
@Import({McpOptionalConfigurations.OrmStores.class, McpOptionalConfigurations.SecurityIntegration.class,
        McpOptionalConfigurations.ServletEndpoint.class, McpOptionalConfigurations.Management.class})
public class McpAutoConfiguration {

    // ------------------------------------------------------------ 集群 SPI 的本地实现

    @Bean @ConditionalOnMissingBean
    public InvalidationBus mcpInvalidationBus() { return new LocalInvalidationBus(); }

    @Bean @ConditionalOnMissingBean
    public RateLimiter mcpRateLimiter() { return new LocalRateLimiter(); }

    // ------------------------------------------------------------ 授权与认证

    /** 默认 RBAC：读取 Account.permissions 中的 mcp: 权限码，不依赖 security 模块。 */
    @Bean @ConditionalOnMissingBean
    public McpAuthorizer mcpAuthorizer() { return new RbacMcpAuthorizer(); }

    /** 最近使用时间的后台写入线程；队列满时丢弃（只影响展示）。 */
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService mcpUsageWriter() {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1000),
                Thread.ofPlatform().daemon().name("mcp-token-usage").factory(), new ThreadPoolExecutor.DiscardPolicy());
    }

    @Bean(destroyMethod = "close") @ConditionalOnMissingBean
    public McpTokenService mcpTokenService(ObjectProvider<TokenStore> store, ObjectProvider<AccountResolver> accounts,
                                           McpAuthorizer authorizer, ToolRegistry tools, McpAuthProperties auth, InvalidationBus bus,
                                           AuditSink audit, McpServerProperties p, ExecutorService mcpUsageWriter) {
        return McpTokenService.builder(McpRequiredBeans.require(store, TokenStore.class), McpRequiredBeans.require(accounts, AccountResolver.class), authorizer)
                .toolExists(tools::contains)
                .config(auth.getToken())
                .events(new TokenAuditListener(audit, p.getApplicationId(), p.getInstanceId()))
                .bus(bus)
                .usageWriter(mcpUsageWriter)
                .build();
    }

    @Bean @ConditionalOnMissingBean
    public TokenAuthenticator mcpTokenAuthenticator(McpTokenService tokens) { return new TokenAuthenticator(tokens); }

    @Bean(destroyMethod = "close") @ConditionalOnMissingBean
    public McpAuthentication mcpAuthentication(ObjectProvider<McpAuthenticator> authenticators, ObjectProvider<AccountResolver> accounts,
                                               McpAuthorizer authorizer, ObjectProvider<SettingStore> settings, InvalidationBus bus,
                                               McpAuthProperties auth) {
        return new McpAuthentication(authenticators.orderedStream().toList(), McpRequiredBeans.require(accounts, AccountResolver.class), authorizer,
                McpRequiredBeans.require(settings, SettingStore.class), bus, auth.getToken().getCacheSeconds() * 1000L, Clock.systemUTC());
    }

    // ------------------------------------------------------------ 服务端（mcp-server）

    /** 默认写日志 yulinlin.mcp.audit（一行一个 JSON），不落库。 */
    @Bean @ConditionalOnMissingBean
    public AuditSink mcpAuditSink(ObjectMapper json) { return new LogAuditSink(json); }

    @Bean @ConditionalOnMissingBean
    public ToolRegistry mcpToolRegistry(ObjectProvider<ToolProvider> providers, McpAuthorizer authorizer) {
        return new ToolRegistry(new Access(authorizer), providers.orderedStream().toList());
    }

    @Bean @ConditionalOnMissingBean(jakarta.validation.Validator.class)
    public org.springframework.validation.beanvalidation.LocalValidatorFactoryBean mcpValidator() {
        return new org.springframework.validation.beanvalidation.LocalValidatorFactoryBean();
    }

    @Bean
    public AnnotatedToolFactory mcpAnnotatedToolFactory(ObjectMapper json, jakarta.validation.Validator validator,
                                                        ObjectProvider<com.yulinlin.data.mcp.server.schema.SchemaCustomizer> schemaCustomizers) {
        return new AnnotatedToolFactory(json, validator, schemaCustomizers.orderedStream().toList());
    }

    /** 静态方法：BeanPostProcessor 要尽早注册，依赖全部延迟获取。 */
    @Bean
    public static McpToolAnnotationProcessor mcpToolAnnotationProcessor(ObjectProvider<ToolRegistry> registry,
                                                                        ObjectProvider<AnnotatedToolFactory> factory,
                                                                        ObjectProvider<com.yulinlin.data.mcp.server.prompt.PromptRegistry> prompts) {
        return new McpToolAnnotationProcessor(registry, factory, prompts);
    }

    /** PromptProvider Bean 与 @McpPrompt 方法（启动期追加）的注册表。 */
    @Bean @ConditionalOnMissingBean
    public com.yulinlin.data.mcp.server.prompt.PromptRegistry mcpPromptRegistry(ObjectProvider<PromptProvider> prompts) {
        return new com.yulinlin.data.mcp.server.prompt.PromptRegistry(prompts.orderedStream().toList());
    }

    @Bean @ConditionalOnMissingBean
    public McpServer mcpServer(ObjectMapper json, McpServerProperties p, McpAuthentication authentication, McpAuthorizer authorizer,
                               ToolRegistry tools, AuditSink audit, RateLimiter rateLimiter,
                               ObjectProvider<ResourceProvider> resources, com.yulinlin.data.mcp.server.prompt.PromptRegistry prompts,
                               ObjectProvider<McpInterceptor> interceptors, ObjectProvider<ToolInterceptor> toolInterceptors,
                               ObjectProvider<MethodHandler> methods) {
        return McpServer.builder(json, p)
                .subjectResolver(authentication)
                .authorizer(authorizer)
                .toolRegistry(tools)
                .auditSink(audit)
                .rateLimiter(rateLimiter)
                .resourceProviders(resources.orderedStream().toList())
                .promptRegistry(prompts)
                .interceptors(interceptors.orderedStream().toList())
                .toolInterceptors(toolInterceptors.orderedStream().toList())
                .methods(methods.orderedStream().toList())
                .build();
    }

    // ------------------------------------------------------------ 生命周期

    /** 只在有 IdempotencyStore 时清理；没有则什么都不做。 */
    @Bean(destroyMethod = "close")
    public McpMaintenance mcpMaintenance(ObjectProvider<IdempotencyStore> idempotency) {
        return new McpMaintenance(idempotency.getIfUnique(), Clock.systemUTC());
    }

    /** 存储初始化 → 令牌缓存加载 → 定时清理；任何一步失败都使启动失败。幂等、任务存储是可选的。 */
    @Bean
    public SmartInitializingSingleton mcpInitialize(ObjectProvider<TokenStore> tokens, ObjectProvider<SettingStore> settings,
                                                    ObjectProvider<IdempotencyStore> idempotency, ObjectProvider<TaskStore> tasks,
                                                    McpTokenService tokenService, McpMaintenance maintenance) {
        return () -> {
            McpRequiredBeans.require(tokens, TokenStore.class).initialize();
            McpRequiredBeans.require(settings, SettingStore.class).initialize();
            idempotency.ifUnique(IdempotencyStore::initialize);
            tasks.ifUnique(TaskStore::initialize);
            tokenService.start();
            maintenance.start();
        };
    }
}
