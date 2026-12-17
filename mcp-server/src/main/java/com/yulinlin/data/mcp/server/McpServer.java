package com.yulinlin.data.mcp.server;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.NullNode;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.cluster.RateLimiter;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.resource.ResourceProvider;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.security.SubjectResolver;
import com.yulinlin.data.mcp.api.store.McpIds;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import com.yulinlin.data.mcp.server.interceptor.*;
import com.yulinlin.data.mcp.server.method.*;
import com.yulinlin.data.mcp.server.tool.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.time.Clock;
import java.util.*;

/**
 * 传输无关的 MCP 服务端（无状态 JSON Streamable HTTP）。接入层把 HTTP 请求适配成 {@link McpRequest}，
 * 调用 {@link #handle} 并原样写回 {@link McpResponse}。
 */
public final class McpServer {
    public static final String VERSION = "3.0";
    private static final Logger log = LoggerFactory.getLogger(McpServer.class);

    private final List<McpInterceptor> interceptors;
    private final MethodRouter router;
    private final ToolRegistry tools;
    private final ToolInvoker invoker;
    private final ObjectMapper json;

    private McpServer(ObjectMapper json, List<McpInterceptor> interceptors, MethodRouter router, ToolRegistry tools, ToolInvoker invoker) {
        this.json = json;
        this.interceptors = interceptors.stream().sorted(Comparator.comparingInt(McpInterceptor::order)).toList();
        this.router = router;
        this.tools = tools;
        this.invoker = invoker;
    }

    public static Builder builder(ObjectMapper json, McpServerProperties properties) { return new Builder(json, properties); }

    public ToolRegistry tools() { return tools; }

    public ToolInvoker invoker() { return invoker; }

    public McpResponse handle(McpRequest request) {
        var exchange = new McpExchange(request, McpIds.newId());
        McpResponse response;
        try {
            response = proceed(0, exchange);
        } catch (McpException e) {
            response = McpResponse.error(exchange.id(), e.status(), e.rpcCode(), e.getMessage(),
                    e.data().isEmpty() ? null : json.valueToTree(e.data()));
            if (e.status() == 401) response = response.withHeader("WWW-Authenticate", "Bearer");
            if (e.retryAfterSeconds() > 0) response = response.withHeader("Retry-After", String.valueOf(e.retryAfterSeconds()));
        } catch (IOException e) {
            response = McpResponse.error(exchange.id(), 400, -32700, "Request body could not be read", null);
        } catch (RuntimeException e) {
            log.error("MCP 请求处理失败 requestId={} method={}", exchange.requestId(), exchange.method(), e);
            response = McpResponse.error(exchange.id() == null ? NullNode.instance : exchange.id(), 500, -32603, "Internal error", null);
        }
        return response.withHeader("Cache-Control", "no-store");
    }

    private McpResponse proceed(int index, McpExchange exchange) throws IOException {
        if (index < interceptors.size()) return interceptors.get(index).intercept(exchange, next -> proceed(index + 1, next));
        try {
            return router.route(exchange);
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 组装内置拦截器与方法处理器；额外的拦截器按 order 插入。 */
    public static final class Builder {
        private final ObjectMapper json;
        private final McpServerProperties properties;
        private SubjectResolver subjects;
        private McpAuthorizer authorizer;
        private ToolRegistry registry;
        private final List<ToolProvider> toolProviders = new ArrayList<>();
        private final List<ResourceProvider> resourceProviders = new ArrayList<>();
        private final List<PromptProvider> promptProviders = new ArrayList<>();
        private com.yulinlin.data.mcp.server.prompt.PromptRegistry promptRegistry;
        private final List<McpInterceptor> interceptors = new ArrayList<>();
        private final List<ToolInterceptor> toolInterceptors = new ArrayList<>();
        private final List<MethodHandler> methods = new ArrayList<>();
        private AuditSink audit;
        private RateLimiter rateLimiter;
        private Clock clock = Clock.systemUTC();

        private Builder(ObjectMapper json, McpServerProperties properties) {
            this.json = Objects.requireNonNull(json, "json");
            this.properties = Objects.requireNonNull(properties, "properties");
        }

        public Builder subjectResolver(SubjectResolver v) { subjects = v; return this; }
        public Builder authorizer(McpAuthorizer v) { authorizer = v; return this; }
        /** 共享的注册表（注解工具在 Spring 启动后注册进来）；不设置时按 toolProviders 新建。 */
        public Builder toolRegistry(ToolRegistry v) { registry = v; return this; }
        public Builder toolProviders(Collection<? extends ToolProvider> v) { toolProviders.addAll(v); return this; }
        public Builder resourceProviders(Collection<? extends ResourceProvider> v) { resourceProviders.addAll(v); return this; }
        public Builder promptProviders(Collection<? extends PromptProvider> v) { promptProviders.addAll(v); return this; }
        /** 指定注册表（例如需要在启动期追加注解模板）时，promptProviders 不再使用。 */
        public Builder promptRegistry(com.yulinlin.data.mcp.server.prompt.PromptRegistry v) { promptRegistry = v; return this; }
        public Builder interceptors(Collection<? extends McpInterceptor> v) { interceptors.addAll(v); return this; }
        public Builder toolInterceptors(Collection<? extends ToolInterceptor> v) { toolInterceptors.addAll(v); return this; }
        public Builder methods(Collection<? extends MethodHandler> v) { methods.addAll(v); return this; }
        /** 不设置时写日志（LogAuditSink）。 */
        public Builder auditSink(AuditSink v) { audit = v; return this; }
        /** 不设置时不限流（凭证上的 rateLimit 不生效）。 */
        public Builder rateLimiter(RateLimiter v) { rateLimiter = v; return this; }
        public Builder clock(Clock v) { clock = Objects.requireNonNull(v); return this; }

        public McpServer build() {
            Objects.requireNonNull(subjects, "subjectResolver");
            Objects.requireNonNull(authorizer, "authorizer");
            var audit = this.audit != null ? this.audit : new com.yulinlin.data.mcp.server.audit.LogAuditSink(json);
            var access = new Access(authorizer);
            var tools = registry != null ? registry : new ToolRegistry(access, toolProviders);
            if (registry != null && !toolProviders.isEmpty()) throw new IllegalStateException("toolProviders 只在未指定 toolRegistry 时使用");
            if (promptRegistry != null && !promptProviders.isEmpty()) throw new IllegalStateException("promptProviders 只在未指定 promptRegistry 时使用");
            var prompts = promptRegistry != null ? promptRegistry : new com.yulinlin.data.mcp.server.prompt.PromptRegistry(promptProviders);
            var serverInfo = Map.<String, Object>of("name", properties.getApplicationId(), "version", VERSION);

            var chain = new ArrayList<McpInterceptor>();
            chain.add(new FrameGuardInterceptor(properties.getTransport()));
            chain.add(new ProtocolCodecInterceptor(json, serverInfo));
            chain.add(new AuthenticationInterceptor(subjects));
            if (rateLimiter != null) chain.add(new RateLimitInterceptor(rateLimiter));
            chain.addAll(interceptors);

            var toolChain = new ArrayList<ToolInterceptor>();
            toolChain.add(new InputValidationInterceptor(tools));
            toolChain.add(new AuthorizationInterceptor(access));
            toolChain.add(new AuditInterceptor(audit, clock));
            toolChain.add(new OutputValidationInterceptor(tools, json));
            toolChain.addAll(toolInterceptors);
            var invoker = new ToolInvoker(toolChain, json, properties.getApplicationId(), properties.getInstanceId());

            var handlers = new ArrayList<MethodHandler>();
            handlers.add(new LifecycleMethods(json, tools, serverInfo, () -> capabilities(prompts), properties.getApplicationId(), properties::getInstructions));
            handlers.add(new ToolMethods(json, tools, invoker));
            if (!resourceProviders.isEmpty())
                handlers.add(new ResourceMethods(json, resourceProviders, access, properties.getApplicationId(), properties.getInstanceId()));
            handlers.add(new PromptMethods(json, prompts, tools, access, properties.getApplicationId(), properties.getInstanceId()));
            handlers.addAll(methods);
            return new McpServer(json, chain, new MethodRouter(handlers), tools, invoker);
        }

        private Map<String, Object> capabilities(com.yulinlin.data.mcp.server.prompt.PromptRegistry prompts) {
            var capabilities = new LinkedHashMap<String, Object>();
            capabilities.put("tools", Map.of("listChanged", false));
            if (!resourceProviders.isEmpty()) capabilities.put("resources", Map.of("listChanged", false, "subscribe", false));
            if (!prompts.isEmpty()) capabilities.put("prompts", Map.of("listChanged", false));
            return capabilities;
        }
    }
}
