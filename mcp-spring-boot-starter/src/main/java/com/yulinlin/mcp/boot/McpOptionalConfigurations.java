package com.yulinlin.mcp.boot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.mcp.api.audit.AuditQuery;
import com.yulinlin.mcp.api.security.AccountResolver;
import com.yulinlin.mcp.api.store.IdempotencyStore;
import com.yulinlin.mcp.api.store.SettingStore;
import com.yulinlin.mcp.api.store.TaskStore;
import com.yulinlin.mcp.api.store.TokenStore;
import com.yulinlin.mcp.auth.McpAuthentication;
import com.yulinlin.mcp.auth.token.McpTokenService;
import com.yulinlin.mcp.boot.security.SecurityContextToolInterceptor;
import com.yulinlin.mcp.boot.security.UserStoreAccountResolver;
import com.yulinlin.mcp.boot.web.DefaultMcpManagementGuard;
import com.yulinlin.mcp.boot.web.McpAuditController;
import com.yulinlin.mcp.boot.web.McpManagementController;
import com.yulinlin.mcp.boot.web.McpManagementGuard;
import com.yulinlin.mcp.boot.web.McpServletEndpoint;
import com.yulinlin.mcp.server.McpServer;
import com.yulinlin.mcp.server.McpServerProperties;
import com.yulinlin.mcp.server.interceptor.OriginPolicy;
import com.yulinlin.mcp.server.tool.ToolRegistry;
import com.yulinlin.mcp.store.*;
import com.yulinlin.security.auth.ISecurityManager;
import com.yulinlin.security.auth.UserStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 可选模块的装配。每个配置类只在对应的类存在时才会被解析（条件用类名字符串，类不存在也不会触发类加载），
 * 因此 starter 对 mcp-store-orm、security、starter、spring-webmvc 都是 optional 依赖。
 */
final class McpOptionalConfigurations {
    private McpOptionalConfigurations() { }

    /** mcp-store-orm：默认存储，均可被同类型 Bean 替换。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.yulinlin.mcp.store.OrmTokenStore")
    @EnableConfigurationProperties(McpStoreProperties.class)
    static class OrmStores {
        @Bean @ConditionalOnMissingBean
        public TokenStore mcpTokenStore(ObjectMapper json, McpServerProperties p, McpStoreProperties s) {
            return new OrmTokenStore(json, p.getApplicationId(), s.getGroup());
        }

        @Bean @ConditionalOnMissingBean
        public SettingStore mcpSettingStore(ObjectMapper json, McpServerProperties p, McpStoreProperties s) {
            return new OrmSettingStore(json, p.getApplicationId(), s.getGroup());
        }

        @Bean @ConditionalOnMissingBean
        public IdempotencyStore mcpIdempotencyStore(ObjectMapper json, McpServerProperties p, McpStoreProperties s) {
            return new OrmIdempotencyStore(json, p.getApplicationId(), s.getGroup());
        }

        @Bean @ConditionalOnMissingBean
        public TaskStore mcpTaskStore(ObjectMapper json, McpServerProperties p, McpStoreProperties s) {
            return new OrmTaskStore(json, p.getApplicationId(), s.getGroup());
        }
    }

    /** security 模块：从 UserStore / ISecurityManager 加载账号；工具执行时绑定 SecurityContext。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.yulinlin.security.auth.IUserDetails")
    static class SecurityIntegration {
        @Bean @ConditionalOnMissingBean
        public AccountResolver mcpAccountResolver(ObjectProvider<UserStore> users, ObjectProvider<ISecurityManager> security) {
            return new UserStoreAccountResolver(id -> {
                var store = users.getIfAvailable();
                if (store != null) return store.load(id);
                var manager = security.getIfAvailable();
                if (manager == null) throw new IllegalStateException("MCP 需要 UserStore 或 ISecurityManager 来加载账号，或自定义 AccountResolver");
                return manager.getUserDetails(id);
            });
        }

        @Bean
        public SecurityContextToolInterceptor mcpSecurityContextToolInterceptor() { return new SecurityContextToolInterceptor(); }
    }

    /** MCP 协议端点（Servlet）。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = {"jakarta.servlet.http.HttpServletRequest", "org.springframework.web.servlet.DispatcherServlet"})
    static class ServletEndpoint {
        @Bean @ConditionalOnMissingBean
        public McpServletEndpoint mcpServletEndpoint(McpServer server, ObjectMapper json) { return new McpServletEndpoint(server, json); }
    }

    /** 管理接口：需要 security（当前登录用户）与 starter（响应体 R），并且应用里有 ISecurityManager。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = {"com.yulinlin.security.auth.ISecurityManager", "com.yulinlin.starter.domain.R",
            "org.springframework.web.servlet.DispatcherServlet"})
    @ConditionalOnBean(type = "com.yulinlin.security.auth.ISecurityManager")
    static class Management {
        @Bean @ConditionalOnMissingBean
        public McpManagementGuard mcpManagementGuard(McpServerProperties p) {
            return new DefaultMcpManagementGuard(new OriginPolicy(p.getTransport()));
        }

        @Bean @ConditionalOnMissingBean
        public McpManagementController mcpManagementController(McpTokenService tokens, McpAuthentication authentication, ToolRegistry tools,
                                                               ISecurityManager security, McpManagementGuard guard) {
            return new McpManagementController(tokens, authentication, tools, security, guard);
        }

        /** 只有应用提供 AuditQuery（审计写到了可查询的地方）时才注册审计列表与令牌用量接口。 */
        @Bean @ConditionalOnBean(AuditQuery.class) @ConditionalOnMissingBean
        public McpAuditController mcpAuditController(McpTokenService tokens, AuditQuery audit, ISecurityManager security, McpManagementGuard guard) {
            return new McpAuditController(tokens, audit, security, guard);
        }
    }
}
