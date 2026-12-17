package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.audit.AuditQuery;
import com.yulinlin.data.mcp.api.security.AccountResolver;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.*;
import com.yulinlin.data.mcp.boot.web.*;
import com.yulinlin.data.mcp.server.interceptor.OriginPolicy;
import com.yulinlin.data.security.auth.ISecurityManager;
import org.junit.jupiter.api.*;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 管理接口：Origin 校验（允许 HTTP）、写操作请求头、管理员权限、审计接口按 AuditQuery 是否存在注册。 */
class McpManagementTest extends StarterTestSupport {
    Fixture f;
    MockMvc mvc;

    @BeforeEach void setup() throws Exception {
        f = new Fixture();
        f.properties.getTransport().setAllowedOrigins(Set.of("https://admin.example"));
        var security = mock(ISecurityManager.class);
        when(security.requireUser()).thenReturn(ADMIN_USER);
        var guard = new DefaultMcpManagementGuard(new OriginPolicy(f.properties.getTransport()));
        mvc = MockMvcBuilders.standaloneSetup(
                        new McpManagementController(f.service, f.authentication, f.registry, security, guard),
                        new McpAuditController(f.service, f.audit, security, guard))
                .addPlaceholderValue("yulinlin.mcp.management.path", "/api/mcp").build();
    }

    @AfterEach void close() { f.close(); }

    /** 远程、非 HTTPS 的请求（内网管理系统）。 */
    static MockHttpServletRequestBuilder remote(MockHttpServletRequestBuilder builder) {
        return builder.with(r -> { r.setRemoteAddr("10.0.0.5"); r.setServerName("admin.internal"); r.setSecure(false); return r; });
    }

    static MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder builder) {
        return remote(builder).header(McpManagementGuard.HEADER, McpManagementGuard.VALUE).contentType("application/json");
    }

    @Test void plainHttpWorksAndWritesNeedTheManagementHeader() throws Exception {
        mvc.perform(remote(get("/api/mcp"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true)).andExpect(jsonPath("$.data.manager").value(true));
        mvc.perform(remote(post("/api/mcp/credentials")).contentType("application/json").content("{\"name\":\"x\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403));
        mvc.perform(write(post("/api/mcp/credentials")).content("{\"name\":\"cli\",\"scope\":[\"echo\"]}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").isString())
                .andExpect(jsonPath("$.data.credential.scope[0]").value("tool:echo:invoke"));
        mvc.perform(remote(get("/api/mcp/credentials"))).andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(remote(get("/api/mcp/tools"))).andExpect(jsonPath("$.data[0].permission").value("tool:echo:invoke"));
    }

    @Test void foreignOriginsAreRejectedForReadsAndWritesAllowedOriginsPass() throws Exception {
        mvc.perform(remote(get("/api/mcp")).header("Origin", "https://attacker.example")).andExpect(status().isForbidden());
        mvc.perform(write(post("/api/mcp/credentials/" + f.tokenId + "/disable")).header("Origin", "https://attacker.example"))
                .andExpect(status().isForbidden());
        assertEquals(McpTokenStatus.ACTIVE, f.tokens.rows.get(f.tokenId).status());
        mvc.perform(write(post("/api/mcp/credentials/" + f.tokenId + "/disable")).header("Origin", "https://admin.example"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DISABLED"));
        mvc.perform(remote(get("/api/mcp")).header("Origin", "http://admin.internal")).andExpect(status().isOk());
    }

    @Test void onlyManagersToggleTheGlobalSwitch() throws Exception {
        f.authorizer.manage = false;
        mvc.perform(write(put("/api/mcp")).content("{\"enabled\":false}")).andExpect(status().isForbidden());
        assertTrue(f.authentication.enabled());
        mvc.perform(remote(get("/api/mcp/audit"))).andExpect(status().isForbidden());
        f.authorizer.manage = true;
        mvc.perform(write(put("/api/mcp")).content("{\"enabled\":false}")).andExpect(status().isOk());
        assertFalse(f.authentication.enabled());
        assertEquals("false", f.settings.values.get(SettingStore.ENABLED), "开关保存在 SettingStore");
    }

    @Test void auditAndUsageComeFromAuditQuery() throws Exception {
        f.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"n\":1}}}");
        mvc.perform(remote(get("/api/mcp/credentials/" + f.tokenId + "/usage")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].tool").value("echo"))
                .andExpect(jsonPath("$.data[0].state").value("SUCCEEDED"));
        mvc.perform(remote(get("/api/mcp/audit")).param("tool", "echo")).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test void auditEndpointsAreRegisteredOnlyWithAnAuditQuery() {
        var runner = new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(McpAutoConfiguration.class))
                .withPropertyValues("yulinlin.mcp.enabled=true", "yulinlin.mcp.application-id=test")
                .withBean(ObjectMapper.class, () -> JSON)
                .withBean(TokenStore.class, MemoryTokenStore::new).withBean(SettingStore.class, MemorySettingStore::new)
                .withBean(IdempotencyStore.class, McpAnnotatedToolTest.NoIdempotency::new).withBean(TaskStore.class, McpAnnotatedToolTest.NoTasks::new)
                .withBean(McpAuthorizer.class, TestAuthorizer::new)
                .withBean(AccountResolver.class, () -> id -> com.yulinlin.data.mcp.boot.security.Accounts.of(new User(id)))
                .withBean(ISecurityManager.class, () -> mock(ISecurityManager.class));
        runner.run(c -> {
            assertThat(c).hasNotFailed().hasSingleBean(McpManagementController.class).hasSingleBean(McpServletEndpoint.class)
                    .doesNotHaveBean(McpAuditController.class);
            assertThat(c.getBean(com.yulinlin.data.mcp.api.audit.AuditSink.class)).isInstanceOf(com.yulinlin.data.mcp.server.audit.LogAuditSink.class);
            assertThat(c.getBean(McpManagementGuard.class)).isInstanceOf(DefaultMcpManagementGuard.class);
            assertFalse(c.getBean(com.yulinlin.data.mcp.server.McpServerProperties.class).getTransport().isRequireHttps());
        });
        runner.withBean(AuditQuery.class, () -> criteria -> List.of())
                .run(c -> assertThat(c).hasNotFailed().hasSingleBean(McpAuditController.class));
    }
}
