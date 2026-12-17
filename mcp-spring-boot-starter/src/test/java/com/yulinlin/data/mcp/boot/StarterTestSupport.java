package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.auth.McpAuthProperties;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.local.LocalInvalidationBus;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.mcp.auth.token.McpTokenService.*;
import com.yulinlin.data.mcp.auth.token.TokenAuthenticator;
import com.yulinlin.data.mcp.boot.security.Accounts;
import com.yulinlin.data.mcp.boot.security.SecurityContextToolInterceptor;
import com.yulinlin.data.mcp.boot.web.McpServletEndpoint;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.McpServerProperties;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.auth.SecurityContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class StarterTestSupport extends McpTestSupport {
    record User(String getUserId) implements IUserDetails {
        public String getUsername() { return getUserId; }
        public Set<String> getRoles() { return Set.of(); }
        public Set<String> getPermissions() { return Set.of(); }
        public Object getAttribute(String name) { return null; }
    }
    static final User ADMIN_USER = new User("admin"), READER_USER = new User("reader");

    /**
     * 完整组装：内存存储 + 令牌服务 + 认证 + McpServer + Servlet 端点（MockMvc）。
     * 工具：echo（只读，要求整数 n）、note（写工具）。cacheSeconds=0 时关闭令牌 / 账号 / 开关缓存。
     */
    static class Fixture implements AutoCloseable {
        final MemoryTokenStore tokens = new MemoryTokenStore();
        final MemorySettingStore settings = new MemorySettingStore();
        final RecordingAuditSink audit = new RecordingAuditSink();
        final TestAuthorizer authorizer = new TestAuthorizer();
        final TestAccounts accounts = new TestAccounts(id -> Accounts.of(new User(id)));
        final LocalInvalidationBus bus = new LocalInvalidationBus();
        final McpServerProperties properties = new McpServerProperties();
        final McpAuthProperties auth = new McpAuthProperties();
        final AtomicInteger calls = new AtomicInteger();
        final ExecutorService usage = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("mcp-token-usage").factory());
        final ToolRegistry registry;
        final com.yulinlin.data.mcp.server.prompt.PromptRegistry prompts = new com.yulinlin.data.mcp.server.prompt.PromptRegistry(List.of());
        final McpTokenService service;
        final McpAuthentication authentication;
        final McpServer server;
        final MockMvc mvc;
        String token, tokenId;

        Fixture() throws Exception { this(0); }

        Fixture(int cacheSeconds) throws Exception {
            properties.setApplicationId("test");
            auth.getToken().setCacheSeconds(cacheSeconds);
            var echo = ToolDefinition.builder("echo").description("echo").readOnly(true).inputSchema(JSON.readTree("""
                    {"type":"object","required":["n"],"properties":{"n":{"type":"integer"}},"additionalProperties":false}
                    """)).handler((context, args) -> {
                        assertEquals("admin", SecurityContext.getUser().getUserId());
                        assertSame(context, McpCallContext.current());
                        calls.incrementAndGet();
                        return args;
                    }).build();
            var note = ToolDefinition.builder("note").description("写入备注").readOnly(false).inputSchema(JSON.readTree("""
                    {"type":"object","properties":{"text":{"type":"string"}}}
                    """)).handler((context, args) -> { calls.incrementAndGet(); return Map.of("saved", true); }).build();
            registry = new ToolRegistry(new Access(authorizer), List.of(() -> List.of(echo, note)));
            service = McpTokenService.builder(tokens, accounts, authorizer).toolExists(registry::contains).config(auth.getToken())
                    .bus(bus).usageWriter(usage).build();
            service.start();
            authentication = new McpAuthentication(List.of(new TokenAuthenticator(service)), accounts, authorizer, settings, bus,
                    cacheSeconds * 1000L, Clock.systemUTC());
            authentication.enable(true);
            server = McpServer.builder(JSON, properties).subjectResolver(authentication).authorizer(authorizer)
                    .toolRegistry(registry).promptRegistry(prompts).auditSink(audit).toolInterceptors(List.of(new SecurityContextToolInterceptor())).build();
            mvc = MockMvcBuilders.standaloneSetup(new McpServletEndpoint(server, JSON))
                    .addPlaceholderValue("yulinlin.mcp.transport.path", "/mcp").build();
            var issued = issue("client", null);
            token = issued.token();
            tokenId = issued.credential().id();
        }

        Actor actor() { return Actor.of(Accounts.of(ADMIN_USER)); }

        com.yulinlin.data.mcp.auth.token.McpTokenView.Issued issue(String name, List<String> scope) {
            return service.issue(actor(), new IssueRequest(name, null, null, null, scope, null, null, null));
        }

        void scope(List<String> scope) {
            service.update(actor(), tokenId, new UpdateRequest(null, null, null, scope, null, null, null));
        }

        ResultActions rpc(String body) throws Exception {
            return mvc.perform(post("/mcp").contentType("application/json").header("Authorization", "Bearer " + token).content(body));
        }

        /** 不经 Servlet，直接调用 McpServer（用于在当前线程统计存储访问）。 */
        JsonNode handle(String body) throws Exception {
            var response = server.handle(request(token).body(body));
            assertEquals(200, response.status(), () -> String.valueOf(response.body()));
            return response.body();
        }

        @Override public void close() {
            service.close();
            authentication.close();
            usage.shutdownNow();
        }
    }

    static Account admin() { return Accounts.of(ADMIN_USER); }
}
