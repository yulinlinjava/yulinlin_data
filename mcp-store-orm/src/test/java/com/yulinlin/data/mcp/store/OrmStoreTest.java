package com.yulinlin.data.mcp.store;

import com.yulinlin.data.mcp.api.store.*;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.local.LocalInvalidationBus;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.auth.token.*;
import com.yulinlin.data.mcp.auth.token.McpTokenService.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 令牌服务 + 认证跑在 ORM 存储上（存储本身的语义见各 *ContractTest），以及任务表。 */
class OrmStoreTest extends McpTestSupport {
    private OrmTestDatabase database;

    @BeforeEach void open() { database = new OrmTestDatabase(); }
    @AfterEach void close() { database.close(); }

    OrmTokenStore tokens(String app) { var s = new OrmTokenStore(JSON, app, OrmTestDatabase.GROUP); s.initialize(); return s; }
    OrmSettingStore settings(String app) { var s = new OrmSettingStore(JSON, app, OrmTestDatabase.GROUP); s.initialize(); return s; }
    OrmTaskStore tasks(String app) { var s = new OrmTaskStore(JSON, app, OrmTestDatabase.GROUP); s.initialize(); return s; }

    McpTokenService service(TokenStore store) {
        var config = new com.yulinlin.data.mcp.auth.McpAuthProperties.Token();
        config.setCacheSeconds(0);
        return McpTokenService.builder(store, new TestAccounts(), new TestAuthorizer()).config(config).build();
    }

    @Test void issuedTokenRoundTripsAndAuthenticatesAfterRestart() {
        var service = service(tokens("a"));
        var issued = service.issue(Actor.of(ADMIN), new IssueRequest("client", "备注", "reader", System.currentTimeMillis() + 600_000,
                List.of("echo", "netdisk.*", "data:orders:read"), Map.of("tenant", "t1"), List.of("10.0.0.0/8"), 5));
        var restarted = tokens("a");
        var stored = restarted.findByKeyId(issued.credential().keyId());
        assertEquals(List.of("tool:echo:invoke", "tool:netdisk.*:invoke", "data:orders:read"), stored.scope());
        assertEquals(McpTokenCodec.hash(McpTokenCodec.parse(issued.token()).secret()), stored.tokenHash());
        var auth = new McpAuthentication(List.of(new TokenAuthenticator(service(restarted))), new TestAccounts(), new TestAuthorizer(),
                settings("a"), new LocalInvalidationBus(), 0, null);
        auth.enable(true);
        assertEquals(stored.id(), auth.authenticate(request(issued.token()).remote("10.1.1.1")).credentialId());
        assertEquals(403, assertThrows(com.yulinlin.data.mcp.api.error.McpException.class,
                () -> auth.authenticate(request(issued.token()).remote("192.168.0.1"))).status());
        // 全局开关存在库里，新实例读到同一状态
        auth.enable(false);
        var other = new McpAuthentication(List.of(new TokenAuthenticator(service(restarted))), new TestAccounts(), new TestAuthorizer(),
                settings("a"), new LocalInvalidationBus(), 0, null);
        assertFalse(other.enabled());
    }

    @Test void tasksUseOptimisticLocking() {
        var store = tasks("app");
        var task = new TaskRecord(McpIds.newId(), "export", "cred", "admin", "RUNNING", "{}", null, null, "i1", 5000, 1000, 1000, 1);
        store.insert(task);
        var found = store.find(task.id());
        assertEquals("RUNNING", found.state()); assertEquals("i1", found.leaseOwner());
        var done = new TaskRecord(task.id(), "export", "cred", "admin", "SUCCEEDED", "{}", "{\"n\":1}", null, null, 0, 1000, 2000, 2);
        assertTrue(store.update(done, 1));
        assertFalse(store.update(done, 1));
        assertEquals("SUCCEEDED", store.find(task.id()).state());
        assertEquals(1, store.list("admin", null, 1, 20).size());
        assertEquals(0, store.list("admin", "RUNNING", 1, 20).size());
        assertEquals(0, tasks("other").list("admin", null, 1, 20).size());
        assertEquals(1, store.deleteFinishedBefore(3000, List.of("SUCCEEDED", "FAILED")));
        assertNull(store.find(task.id()));
    }
}
