package com.yulinlin.mcp.server.interceptor;

import com.yulinlin.mcp.api.McpInternal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yulinlin.mcp.api.error.McpException;
import com.yulinlin.mcp.server.McpExchange;
import com.yulinlin.mcp.server.McpResponse;
import com.yulinlin.mcp.server.protocol.McpProtocol;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/** JSON-RPC 解码、信封校验、版本协商；新协议的成功结果补充 resultType / 缓存提示 / serverInfo。 */
@McpInternal
public final class ProtocolCodecInterceptor implements McpInterceptor {
    private static final Set<String> CACHEABLE_METHODS = Set.of(
            "server/discover", "tools/list", "prompts/list",
            "resources/list", "resources/templates/list", "resources/read");

    private final ObjectMapper json;
    private final Map<String, Object> serverInfo;

    public ProtocolCodecInterceptor(ObjectMapper json, Map<String, Object> serverInfo) {
        this.json = json;
        this.serverInfo = Map.copyOf(serverInfo);
    }

    @Override public int order() { return PROTOCOL_CODEC; }

    @Override
    public McpResponse intercept(McpExchange exchange, Chain chain) throws IOException {
        JsonNode body;
        try {
            body = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readTree(exchange.body());
        } catch (JsonProcessingException invalid) {
            throw new McpException(400, -32700, "Parse error", Map.of(), 0);
        }
        if (body == null || !body.isObject() || !"2.0".equals(body.path("jsonrpc").asText()) || !body.path("method").isTextual()
                || (body.has("id") && !(body.get("id").isTextual() || body.get("id").isIntegralNumber()))
                || (body.has("params") && !body.get("params").isObject()))
            throw new McpException(400, -32600, "Invalid Request", Map.of(), 0);
        String method = body.get("method").asText();
        ObjectNode params = body.has("params") ? (ObjectNode) body.get("params") : json.createObjectNode();
        exchange.message(body.get("id"), method, params);
        var problem = McpProtocol.validate(exchange.request(), method, params);
        if (problem != null) throw new McpException(400, problem.code(), problem.message(), problem.data(), 0);
        exchange.modern(McpProtocol.modern(exchange.request(), method, params));
        var response = chain.proceed(exchange);
        var result = response.resultObject();
        if (exchange.modern() && result != null) {
            result.put("resultType", "complete");
            if (CACHEABLE_METHODS.contains(method)) {
                // 结果可能随当前凭证和业务数据变化，默认立即过期且仅限同一授权上下文。
                result.put("ttlMs", 0);
                result.put("cacheScope", "private");
            }
            result.withObject("/_meta").set(McpProtocol.SERVER_INFO_KEY, json.valueToTree(serverInfo));
        }
        return response;
    }
}
