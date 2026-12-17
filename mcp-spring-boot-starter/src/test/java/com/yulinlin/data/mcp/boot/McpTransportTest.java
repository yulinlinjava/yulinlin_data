package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.security.auth.SecurityContext;
import org.junit.jupiter.api.*;
import org.springframework.util.unit.DataSize;
import com.yulinlin.data.mcp.api.audit.AuditRecord;
import com.yulinlin.data.mcp.api.audit.AuditState;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 移植自旧 mcp 模块 McpTransportTest。与旧行为的差异：
 * 参数校验失败不再是 JSON-RPC -32602，而是 isError 工具结果 + structuredContent.error（code / fields）；
 * scope 写法为 type:id:action（resource:x 改为 resource:x://a:read）。
 */
class McpTransportTest extends StarterTestSupport {
    Fixture f;

    @BeforeEach void setup() throws Exception { f = new Fixture(); }
    @AfterEach void close() { f.close(); }

    static final String CALL = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"n\":1}}}";
    static final String LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";

    @Test void editingExistingTokenScopeImmediatelyChangesListAndCall() throws Exception {
        f.scope(List.of("other.*"));
        f.rpc(LIST).andExpect(jsonPath("$.result.tools").isEmpty());
        f.rpc(CALL).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value(-32003));
        assertEquals(0, f.calls.get());
        f.scope(List.of("echo")); f.rpc(CALL).andExpect(status().isOk()).andExpect(jsonPath("$.result.isError").value(false)); assertEquals(1, f.calls.get());
        f.scope(List.of("@readonly")); f.rpc(CALL).andExpect(status().isOk()); assertEquals(2, f.calls.get());
        f.scope(List.of("ec*")); f.rpc(CALL).andExpect(status().isOk()); assertEquals(3, f.calls.get());
        f.scope(List.of("tool:*:invoke")); f.rpc(CALL).andExpect(status().isOk()); assertEquals(4, f.calls.get());
    }

    @Test void callBindsIdentityOnlyForHandlerAndRejectsInvalidArgumentsAsToolError() throws Exception {
        f.rpc("""
            {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"echo","arguments":{"n":2}}}
            """).andExpect(status().isOk()).andExpect(jsonPath("$.result.structuredContent.data.n").value(2))
            .andExpect(header().string("Cache-Control", "no-store"));
        assertNull(SecurityContext.getUser());
        assertNull(McpCallContext.current());
        f.rpc("""
            {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"echo","arguments":{"n":"2","x":1}}}
            """).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.isError").value(true))
            .andExpect(jsonPath("$.result.structuredContent.error.code").value("INVALID_ARGUMENT"))
            .andExpect(jsonPath("$.result.structuredContent.error.retryable").value(false))
            .andExpect(jsonPath("$.result.structuredContent.error.fields[?(@.path=='n')]").exists())
            .andExpect(jsonPath("$.result.structuredContent.error.fields[?(@.path=='x')]").exists());
        assertEquals(1, f.calls.get());
    }

    @Test void permissionsAreCheckedAtListingAndInvocationAndRevocationIsImmediate() throws Exception {
        f.authorizer.invoke = false;
        f.rpc(LIST).andExpect(jsonPath("$.result.tools").isEmpty());
        f.rpc(CALL).andExpect(status().isForbidden());
        f.service.revoke(f.actor(), f.tokenId);
        f.rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}")
            .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"))
            .andExpect(jsonPath("$.error.code").value(-32001));
        assertEquals(0, f.calls.get());
    }

    @Test void malformedRequestsAndHostileOriginsCannotReachHandlers() throws Exception {
        f.rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"id\":2,\"method\":\"ping\"}")
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32700));
        f.rpc("{} {}").andExpect(status().isBadRequest());
        f.rpc("{\"jsonrpc\":\"2.0\",\"id\":1}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32600));
        f.mvc.perform(post("/mcp").header("Origin", "https://attacker.example")
            .header("Authorization", "Bearer " + f.token).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token).contentType("text/plain").content("{}"))
            .andExpect(status().isUnsupportedMediaType());
        f.properties.getTransport().setMaxRequestBytes(DataSize.ofBytes(2));
        f.rpc("{\"large\":1}").andExpect(status().isPayloadTooLarge());
        assertEquals(0, f.calls.get());
    }

    @Test void initializationAndNotificationsFollowStatelessProtocol() throws Exception {
        f.rpc("""
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}
            """).andExpect(jsonPath("$.result.protocolVersion").value("2025-06-18"))
            .andExpect(jsonPath("$.result.instructions").isString());
        f.rpc("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}").andExpect(status().isAccepted());
        f.mvc.perform(get("/mcp")).andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", "POST"));
    }

    @Test void tokenScopeFiltersListingAndCannotBeBypassedByDirectInvocation() throws Exception {
        for (var scope : List.<List<String>>of(List.of("*"), List.of("echo"), List.of("other.*"), List.of("resource:x://a:read"))) {
            f.token = f.issue("scoped", scope).token();
            boolean allowed = scope.contains("*") || scope.contains("echo");
            f.rpc(LIST).andExpect(jsonPath("$.result.tools[?(@.name=='echo')]").value(org.hamcrest.Matchers.hasSize(allowed ? 1 : 0)));
            f.rpc(CALL).andExpect(status().is(allowed ? 200 : 403));
        }
        assertEquals(2, f.calls.get());
        f.token = f.issue("wildcard", List.of("*")).token();
        f.authorizer.invoke = false;
        f.rpc(LIST).andExpect(jsonPath("$.result.tools").isEmpty());
        f.rpc(CALL).andExpect(status().isForbidden());
        assertEquals(2, f.calls.get());
    }

    @Test void writeToolsAreAuditedBeforeExecutionAndRefusedWhenAuditFails() throws Exception {
        String note = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"note\",\"arguments\":{\"text\":\"x\"}}}";
        f.audit.calls.clear();
        f.rpc(note).andExpect(jsonPath("$.result.structuredContent.data.saved").value(true));
        var thread = Thread.currentThread().getName();
        assertEquals(List.of("begin@" + thread, "finish@" + thread), f.audit.callsOn(thread));
        var events = f.audit.events.stream().filter(r -> r.tool().equals("note")).toList();
        assertEquals(List.of(AuditState.STARTED, AuditState.SUCCEEDED), events.stream().map(AuditRecord::state).toList());
        assertEquals(events.get(0).id(), events.get(1).id());
        assertEquals(1, f.calls.get());
        // begin 抛异常：写工具不执行，返回可重试的 UNAVAILABLE
        f.audit.failBegin = true;
        f.rpc(note).andExpect(jsonPath("$.result.isError").value(true))
            .andExpect(jsonPath("$.result.structuredContent.error.code").value("UNAVAILABLE"))
            .andExpect(jsonPath("$.result.structuredContent.error.retryable").value(true));
        assertEquals(1, f.calls.get());
        // 只读工具不调用 begin，审计故障不影响
        f.rpc(CALL).andExpect(jsonPath("$.result.isError").value(false));
        assertEquals(2, f.calls.get());
    }
}
