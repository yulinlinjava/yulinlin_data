package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.token.McpTokenCodec;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.mcp.auth.token.TokenAuthenticator;
import com.yulinlin.data.mcp.boot.security.Accounts;
import com.yulinlin.data.security.auth.*;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自旧 mcp 模块 McpSecurityTest。 */
class McpSecurityTest extends StarterTestSupport {
    @AfterEach void clear() { SecurityContext.clear(); }

    @Test void persistentTokensRecheckCurrentAccountPermissionAndRevocation() {
        var active = new AtomicBoolean(true);
        var accounts = new TestAccounts(id -> active.get() ? Accounts.of(ADMIN_USER) : null);
        var first = new TokenEnv(new TestAuthorizer(), accounts, null);
        var created = first.issue(ADMIN, "local", null);
        var secret = McpTokenCodec.parse(created.token()).secret();
        assertTrue(first.tokens.rows.values().stream().noneMatch(t -> t.tokenHash().contains(secret) || t.toString().contains(secret)));
        assertFalse(created.toString().contains(created.token()));
        // 模拟重启：新的服务和认证实例只共享存储
        var restartedService = first.service(first.tokens, null);
        var restarted = new McpAuthentication(List.of(new TokenAuthenticator(restartedService, first.time)), accounts, first.authorizer,
                first.settings, first.bus, 0, first.time);
        assertEquals(created.credential().id(), restarted.authenticate(request(created.token())).credentialId());
        assertSame(ADMIN_USER, restarted.authenticate(request(created.token())).account().source());
        active.set(false); assertThrows(McpException.class, () -> restarted.authenticate(request(created.token()))); active.set(true);
        first.authorizer.use = false; assertThrows(McpException.class, () -> restarted.authenticate(request(created.token()))); first.authorizer.use = true;
        restarted.enable(false); assertThrows(McpException.class, () -> first.login(created.token())); restarted.enable(true);
        restartedService.revoke(McpTokenService.Actor.of(Account.of("admin")), created.credential().id());
        assertThrows(McpException.class, () -> first.login(created.token()));
    }

    @Test void trustedCallScopesNestRestoreAndDoNotInheritAcrossThreads() throws Exception {
        var browser = new LoginSession("browser", null, READER_USER, "test"); SecurityContext.set(browser);
        assertThrows(IllegalStateException.class, () -> SecurityContext.callAs(new LoginSession(null, null, ADMIN_USER, "mcp"), () -> {
            assertSame(ADMIN_USER, SecurityContext.requireUser());
            SecurityContext.callAs(browser, () -> { assertSame(READER_USER, SecurityContext.requireUser()); return null; });
            assertSame(ADMIN_USER, SecurityContext.requireUser());
            try (var pool = Executors.newVirtualThreadPerTaskExecutor()) { assertNull(pool.submit(SecurityContext::getUser).get()); }
            throw new IllegalStateException("business failure");
        }));
        assertSame(READER_USER, SecurityContext.requireUser());
    }

    @Test void trustedScopeRestoresExternalResolverAfterFailure() throws Exception {
        class Manager implements ISecurityManager, SecurityContextResolver {
            int resolutions;
            public LoginSession resolveContext(LoginSession old) { resolutions++; return new LoginSession(null, null, READER_USER, "external"); }
            public void logout() { SecurityContext.clear(); }
            public IUserDetails getUserDetails(String id) { return READER_USER; }
            public IUserDetails refresh(String id) { return READER_USER; }
        }
        var manager = new Manager(); var beans = new org.springframework.beans.factory.support.DefaultListableBeanFactory(); beans.registerSingleton("manager", manager);
        var util = new SecurityUtil(beans.getBeanProvider(ISecurityManager.class)); util.afterSingletonsInstantiated();
        try {
            assertSame(READER_USER, SecurityContext.requireUser()); int before = manager.resolutions;
            assertThrows(IllegalArgumentException.class, () -> SecurityContext.callAs(new LoginSession(null, null, ADMIN_USER, "mcp"), () -> {
                assertSame(ADMIN_USER, SecurityUtil.requireUser()); assertEquals(before, manager.resolutions); throw new IllegalArgumentException("failure");
            }));
            assertSame(READER_USER, SecurityUtil.requireUser()); assertEquals(before + 1, manager.resolutions);
        } finally { util.destroy(); }
    }

    @Test void toolHandlersRunAsCredentialOwnerOnlyInsideTheCall() throws Exception {
        try (var f = new Fixture()) {
            SecurityContext.set(new LoginSession("browser", null, READER_USER, "test"));
            var body = f.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"n\":1}}}");
            assertFalse(body.path("result").path("isError").asBoolean(), body::toString);
            assertSame(READER_USER, SecurityContext.requireUser());
        }
    }

    @Test void rbacAuthorizerReadsMcpPermissionCodes() {
        var authorizer = new com.yulinlin.data.mcp.boot.security.RbacMcpAuthorizer();
        var account = new Account("u", "u", Set.of(), Set.of("mcp:use", "mcp:tool:data.*:invoke", "mcp:data:orders:read|write", "other:x", "mcp:bad"), null);
        assertTrue(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.MCP_USE));
        assertFalse(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.MCP_MANAGE));
        assertTrue(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.tool("data.query")));
        assertFalse(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.tool("command")));
        assertTrue(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.of("data", "orders", "write")));
        assertFalse(authorizer.check(account, com.yulinlin.data.mcp.api.security.Permission.of("data", "orders", "delete")));
        var all = new Account("a", "a", Set.of(), Set.of("mcp:*"), null);
        assertTrue(authorizer.check(all, com.yulinlin.data.mcp.api.security.Permission.MCP_MANAGE));
        var manager = new Account("m", "m", Set.of(), Set.of("mcp:manage"), null);
        assertTrue(authorizer.check(manager, com.yulinlin.data.mcp.api.security.Permission.MCP_MANAGE));
        assertFalse(authorizer.check(manager, com.yulinlin.data.mcp.api.security.Permission.MCP_USE));
        var triple = new Account("t", "t", Set.of(), Set.of("mcp:mcp:*:use"), null);
        assertTrue(authorizer.check(triple, com.yulinlin.data.mcp.api.security.Permission.MCP_USE), "三元组写法仍然有效");
    }
}
