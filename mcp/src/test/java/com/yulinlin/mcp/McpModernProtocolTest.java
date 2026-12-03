package com.yulinlin.mcp;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static com.yulinlin.mcp.McpTestSupport.JSON;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class McpModernProtocolTest {
    static final String VERSION="2026-07-28", KEY="io.modelcontextprotocol/protocolVersion";
    McpTransportTest fixture;
    @BeforeEach void setup() throws Exception {fixture=new McpTransportTest();fixture.setup();}
    ObjectNode body(String method){
        var body=JSON.createObjectNode().put("jsonrpc","2.0").put("id",1).put("method",method);
        var params=body.putObject("params");var meta=params.putObject("_meta");meta.put(KEY,VERSION);meta.putObject("io.modelcontextprotocol/clientCapabilities");
        if(method.equals("tools/call")){params.put("name","echo");params.putObject("arguments").put("n",7);}
        return body;
    }
    MockHttpServletRequestBuilder request(ObjectNode body){
        var request=post("/mcp").header("Authorization","Bearer "+fixture.token).contentType("application/json")
            .accept("application/json","text/event-stream").header("MCP-Protocol-Version",VERSION).header("Mcp-Method",body.path("method").asText()).content(body.toString());
        if(body.path("params").has("name"))request.header("Mcp-Name",body.path("params").path("name").asText());
        return request;
    }
    @Test void discoverListsAndCallsWithoutLegacyHandshake() throws Exception {
        fixture.mvc.perform(request(body("server/discover"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.supportedVersions[0]").value(VERSION))
            .andExpect(jsonPath("$.result.resultType").value("complete"))
            .andExpect(jsonPath("$.result._meta['io.modelcontextprotocol/serverInfo'].name").value("test"))
            .andExpect(jsonPath("$.result.capabilities.tools").exists()).andExpect(jsonPath("$.result.instructions").isString());
        fixture.mvc.perform(request(body("tools/list"))).andExpect(status().isOk()).andExpect(jsonPath("$.result.tools[0].name").value("echo"));
        fixture.mvc.perform(request(body("tools/call"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.resultType").value("complete")).andExpect(jsonPath("$.result.structuredContent.data.n").value(7));
        assertEquals(1,fixture.calls.get());
    }
    @Test void scopeAndCurrentAccountPermissionsStillApply() throws Exception {
        fixture.scope(List.of("other.*"));
        fixture.mvc.perform(request(body("tools/list"))).andExpect(jsonPath("$.result.tools").isEmpty());
        fixture.mvc.perform(request(body("tools/call"))).andExpect(status().isForbidden());
        fixture.scope(List.of("*"));fixture.policy.invoke=false;
        fixture.mvc.perform(request(body("tools/call"))).andExpect(status().isForbidden());assertEquals(0,fixture.calls.get());
    }
    @Test void discoveryAndToolListsIncludePrivateImmediatelyStaleCacheHints() throws Exception {
        for(String scope:List.of("*","other.*")){
            fixture.scope(List.of(scope));
            for(String method:List.of("server/discover","tools/list")){
                var response=fixture.mvc.perform(request(body(method))).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.result.resultType").value("complete"))
                    .andExpect(jsonPath("$.result.ttlMs").value(0))
                    .andExpect(jsonPath("$.result.cacheScope").value("private")).andReturn().getResponse();
                var result=JSON.readTree(response.getContentAsByteArray()).path("result");
                assertTrue(result.path("ttlMs").isIntegralNumber(),"ttlMs must be an integer");
                if(method.equals("tools/list"))assertEquals(scope.equals("*")?1:0,result.path("tools").size());
            }
        }
    }
    @Test void callsPingAndErrorsDoNotGetListCacheHints() throws Exception {
        for(String method:List.of("tools/call","ping")){
            fixture.mvc.perform(request(body(method))).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.ttlMs").doesNotExist())
                .andExpect(jsonPath("$.result.cacheScope").doesNotExist());
        }
        var invalid=body("tools/list");((ObjectNode)invalid.path("params")).put("cursor","invalid");
        fixture.mvc.perform(request(invalid)).andExpect(jsonPath("$.error.code").value(-32602))
            .andExpect(jsonPath("$.result").doesNotExist())
            .andExpect(jsonPath("$.error.ttlMs").doesNotExist())
            .andExpect(jsonPath("$.error.cacheScope").doesNotExist());
    }
    @Test void everyLegacyVersionKeepsToolListResponseUnchanged() throws Exception {
        for(String version:List.of("2025-03-26","2025-06-18","2025-11-25")){
            fixture.mvc.perform(post("/mcp").header("Authorization","Bearer "+fixture.token)
                .header("MCP-Protocol-Version",version).contentType("application/json")
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.tools[0].name").value("echo"))
                .andExpect(jsonPath("$.result.resultType").doesNotExist())
                .andExpect(jsonPath("$.result.ttlMs").doesNotExist())
                .andExpect(jsonPath("$.result.cacheScope").doesNotExist());
        }
    }
    @Test void unknownRevisionReturnsSupportedVersionsForRetry() throws Exception {
        var body=body("tools/list");((ObjectNode)body.path("params").path("_meta")).put(KEY,"2099-01-01");
        fixture.mvc.perform(post("/mcp").header("Authorization","Bearer "+fixture.token).header("MCP-Protocol-Version","2099-01-01")
            .header("Mcp-Method","tools/list").contentType("application/json").content(body.toString()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32022))
            .andExpect(jsonPath("$.error.data.requested").value("2099-01-01")).andExpect(jsonPath("$.error.data.supported[0]").value(VERSION));
    }
    @Test void legacyInitializeCanNegotiateDownFromANewerRequestedVersion() throws Exception {
        String body="{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2026-07-28\",\"capabilities\":{},\"clientInfo\":{\"name\":\"legacy-mode\",\"version\":\"1\"}}}";
        fixture.mvc.perform(post("/mcp").header("Authorization","Bearer "+fixture.token).header("MCP-Protocol-Version",VERSION).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.protocolVersion").value("2025-11-25")).andExpect(jsonPath("$.result.resultType").doesNotExist());
        fixture.rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.resultType").doesNotExist());
    }
    @Test void malformedMetadataAndHeaderMismatchNeverExecuteTools() throws Exception {
        var missing=body("tools/call");((ObjectNode)missing.path("params").path("_meta")).remove("io.modelcontextprotocol/clientCapabilities");
        fixture.mvc.perform(request(missing)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32602));
        var mismatch=body("tools/call");((ObjectNode)mismatch.path("params").path("_meta")).put(KEY,"2025-11-25");
        fixture.mvc.perform(request(mismatch)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        fixture.mvc.perform(request(body("tools/call")).header("Mcp-Name","evil"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        fixture.mvc.perform(post("/mcp").header("Authorization","Bearer "+fixture.token).header("MCP-Protocol-Version",VERSION)
            .contentType("application/json").content(body("tools/list").toString()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(-32020));
        assertEquals(0,fixture.calls.get());
    }
    @Test void unknownModernMethodUses404AndEncodedNameWorks() throws Exception {
        fixture.mvc.perform(request(body("missing/method"))).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value(-32601));
        fixture.mvc.perform(post("/mcp").header("Authorization","Bearer "+fixture.token).header("MCP-Protocol-Version",VERSION)
            .header("Mcp-Method","tools/call").header("Mcp-Name","=?base64?ZWNobw==?=")
            .contentType("application/json").content(body("tools/call").toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.structuredContent.data.n").value(7));
    }
}
