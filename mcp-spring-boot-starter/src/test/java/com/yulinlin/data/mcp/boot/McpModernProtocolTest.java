package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.mcp.api.resource.*;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.method.MethodHandler;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 移植自旧 mcp 模块 McpModernProtocolTest（2026-07-28 无握手协议 + 旧版本兼容）。 */
class McpModernProtocolTest extends StarterTestSupport {
    static final String VERSION = "2026-07-28", KEY = "io.modelcontextprotocol/protocolVersion";
    Fixture f;

    @BeforeEach void setup() throws Exception { f = new Fixture(); }
    @AfterEach void close() { f.close(); }

    ObjectNode body(String method) {
        var body = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", 1).put("method", method);
        var params = body.putObject("params"); var meta = params.putObject("_meta"); meta.put(KEY, VERSION); meta.putObject("io.modelcontextprotocol/clientCapabilities");
        if (method.equals("tools/call")) { params.put("name", "echo"); params.putObject("arguments").put("n", 7); }
        return body;
    }

    MockHttpServletRequestBuilder request(ObjectNode body) {
        var request = post("/mcp").header("Authorization", "Bearer " + f.token).contentType("application/json")
            .accept("application/json", "text/event-stream").header("MCP-Protocol-Version", VERSION).header("Mcp-Method", body.path("method").asText()).content(body.toString());
        if (body.path("params").has("name")) request.header("Mcp-Name", body.path("params").path("name").asText());
        return request;
    }

    @Test void discoverListsAndCallsWithoutLegacyHandshake() throws Exception {
        f.mvc.perform(request(body("server/discover"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.supportedVersions[0]").value(VERSION))
            .andExpect(jsonPath("$.result.resultType").value("complete"))
            .andExpect(jsonPath("$.result._meta['io.modelcontextprotocol/serverInfo'].name").value("test"))
            .andExpect(jsonPath("$.result.capabilities.tools").exists()).andExpect(jsonPath("$.result.instructions").isString());
        f.mvc.perform(request(body("tools/list"))).andExpect(status().isOk()).andExpect(jsonPath("$.result.tools[0].name").value("echo"));
        f.mvc.perform(request(body("tools/call"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.resultType").value("complete")).andExpect(jsonPath("$.result.structuredContent.data.n").value(7));
        assertEquals(1, f.calls.get());
    }

    @Test void scopeAndCurrentAccountPermissionsStillApply() throws Exception {
        f.scope(List.of("other.*"));
        f.mvc.perform(request(body("tools/list"))).andExpect(jsonPath("$.result.tools").isEmpty());
        f.mvc.perform(request(body("tools/call"))).andExpect(status().isForbidden());
        f.scope(List.of("*")); f.authorizer.invoke = false;
        f.mvc.perform(request(body("tools/call"))).andExpect(status().isForbidden());
        assertEquals(0, f.calls.get());
    }

    @Test void discoveryAndListsIncludePrivateCacheHintsEvenWhenFilteredEmpty() throws Exception {
        f.prompts.register(McpPromptTest.provider());
        for (String scope : List.of("*", "other.*")) {
            f.scope(List.of(scope));
            for (String method : List.of("server/discover", "tools/list", "prompts/list")) {
                var response = f.mvc.perform(request(body(method))).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.result.resultType").value("complete"))
                    .andExpect(jsonPath("$.result.ttlMs").value(0))
                    .andExpect(jsonPath("$.result.cacheScope").value("private")).andReturn().getResponse();
                var result = JSON.readTree(response.getContentAsByteArray()).path("result");
                assertTrue(result.path("ttlMs").isIntegralNumber(), "ttlMs must be an integer");
                if (method.equals("tools/list")) assertEquals(scope.equals("*") ? 2 : 0, result.path("tools").size());
                if (method.equals("prompts/list")) assertEquals(scope.equals("*") ? 2 : 0, result.path("prompts").size());
            }
        }
    }

    @Test void resourceProvidersAndCustomTemplateHandlersOnlySupplyBusinessData() throws Exception {
        String uri = "demo://status";
        var resources = new ResourceProvider() {
            public List<ResourceDescriptor> list(Subject subject) {
                return List.of(new ResourceDescriptor(uri, "status", null, "text/plain"));
            }
            public boolean handles(String requested) { return uri.equals(requested); }
            public List<ResourceContent> read(Subject subject, String requested) {
                return List.of(new ResourceContent(requested, "text/plain", "ok"));
            }
        };
        var templates = new MethodHandler() {
            public Set<String> methods() { return Set.of("resources/templates/list"); }
            public ObjectNode handle(McpExchange exchange) {
                var result = JSON.createObjectNode();
                result.putArray("resourceTemplates");
                return result;
            }
        };
        f.mvc.perform(request(body("resources/templates/list"))).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.code").value(-32601)).andExpect(jsonPath("$.result").doesNotExist());
        var server = McpServer.builder(JSON, f.properties).subjectResolver(f.authentication).authorizer(f.authorizer)
            .resourceProviders(List.of(resources)).methods(List.of(templates)).build();
        for (String method : List.of("resources/list", "resources/templates/list", "resources/read")) {
            var message = body(method);
            var modern = request(f.token).header("MCP-Protocol-Version", VERSION).header("Mcp-Method", method);
            var params = (ObjectNode) message.path("params");
            if (method.equals("resources/read")) {
                params.put("uri", uri);
                modern.header("Mcp-Name", uri);
            }
            var response = server.handle(modern.body(message.toString()));
            var result = response.resultObject();
            assertNotNull(result, () -> String.valueOf(response.body()));
            assertEquals("complete", result.path("resultType").asText());
            assertTrue(result.path("ttlMs").isIntegralNumber());
            assertEquals(0, result.path("ttlMs").longValue());
            assertEquals("private", result.path("cacheScope").asText());
            if (method.equals("resources/list")) assertEquals(uri, result.at("/resources/0/uri").asText());
            if (method.equals("resources/templates/list")) assertTrue(result.path("resourceTemplates").isArray());
            if (method.equals("resources/read")) assertEquals("ok", result.at("/contents/0/text").asText());

            params.remove("_meta");
            var legacy = server.handle(request(f.token).header("MCP-Protocol-Version", "2025-11-25").body(message.toString()));
            assertNotNull(legacy.resultObject(), () -> String.valueOf(legacy.body()));
            assertFalse(legacy.resultObject().has("ttlMs"));
            assertFalse(legacy.resultObject().has("cacheScope"));
        }
    }

    @Test void callsPromptGetPingAndErrorsDoNotGetCacheHints() throws Exception {
        f.prompts.register(McpPromptTest.provider());
        var get = body("prompts/get");
        ((ObjectNode) get.path("params")).put("name", "read").putObject("arguments").put("q", "test");
        f.mvc.perform(request(get)).andExpect(status().isOk()).andExpect(jsonPath("$.result.messages[0]").exists())
            .andExpect(jsonPath("$.result.ttlMs").doesNotExist())
            .andExpect(jsonPath("$.result.cacheScope").doesNotExist());
        for (String method : List.of("tools/call", "ping")) {
            f.mvc.perform(request(body(method))).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.ttlMs").doesNotExist())
                .andExpect(jsonPath("$.result.cacheScope").doesNotExist());
        }
        var invalid = body("tools/list"); ((ObjectNode) invalid.path("params")).put("cursor", "invalid");
        f.mvc.perform(request(invalid)).andExpect(jsonPath("$.error.code").value(-32602))
            .andExpect(jsonPath("$.result").doesNotExist())
            .andExpect(jsonPath("$.error.ttlMs").doesNotExist())
            .andExpect(jsonPath("$.error.cacheScope").doesNotExist());
    }

    @Test void everyLegacyVersionKeepsToolListResponseUnchanged() throws Exception {
        for (String version : List.of("2025-03-26", "2025-06-18", "2025-11-25")) {
            f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token)
                .header("MCP-Protocol-Version", version).contentType("application/json")
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.tools[0].name").value("echo"))
                .andExpect(jsonPath("$.result.resultType").doesNotExist())
                .andExpect(jsonPath("$.result.ttlMs").doesNotExist())
                .andExpect(jsonPath("$.result.cacheScope").doesNotExist());
        }
    }

    @Test void unknownRevisionReturnsSupportedVersionsForRetry() throws Exception {
        var body = body("tools/list"); ((ObjectNode) body.path("params").path("_meta")).put(KEY, "2099-01-01");
        f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token).header("MCP-Protocol-Version", "2099-01-01")
            .header("Mcp-Method", "tools/list").contentType("application/json").content(body.toString()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32022))
            .andExpect(jsonPath("$.error.data.requested").value("2099-01-01")).andExpect(jsonPath("$.error.data.supported[0]").value(VERSION));
    }

    @Test void legacyInitializeCanNegotiateDownFromANewerRequestedVersion() throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2026-07-28\",\"capabilities\":{},\"clientInfo\":{\"name\":\"legacy-mode\",\"version\":\"1\"}}}";
        f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token).header("MCP-Protocol-Version", VERSION).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.protocolVersion").value("2025-11-25")).andExpect(jsonPath("$.result.resultType").doesNotExist());
        f.rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.resultType").doesNotExist());
    }

    @Test void malformedMetadataAndHeaderMismatchNeverExecuteTools() throws Exception {
        var missing = body("tools/call"); ((ObjectNode) missing.path("params").path("_meta")).remove("io.modelcontextprotocol/clientCapabilities");
        f.mvc.perform(request(missing)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32602));
        var mismatch = body("tools/call"); ((ObjectNode) mismatch.path("params").path("_meta")).put(KEY, "2025-11-25");
        f.mvc.perform(request(mismatch)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        f.mvc.perform(request(body("tools/call")).header("Mcp-Name", "evil"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token).header("MCP-Protocol-Version", VERSION)
            .contentType("application/json").content(body("tools/list").toString()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        assertEquals(0, f.calls.get());
    }

    @Test void unknownModernMethodUses404AndEncodedNameWorks() throws Exception {
        f.mvc.perform(request(body("missing/method"))).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value(-32601));
        f.mvc.perform(post("/mcp").header("Authorization", "Bearer " + f.token).header("MCP-Protocol-Version", VERSION)
            .header("Mcp-Method", "tools/call").header("Mcp-Name", "=?base64?ZWNobw==?=")
            .contentType("application/json").content(body("tools/call").toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.structuredContent.data.n").value(7));
    }
}
