package com.yulinlin.mcp.server;

import com.yulinlin.mcp.api.McpSpi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.LinkedHashMap;
import java.util.Map;

/** 传输无关的 HTTP 响应：状态、响应头、JSON 体（可为 null）。 */
@McpSpi
public record McpResponse(int status, Map<String, String> headers, JsonNode body) {
    public McpResponse {
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    public static McpResponse empty(int status) { return new McpResponse(status, Map.of(), null); }

    public static McpResponse result(JsonNode id, JsonNode result) {
        var body = JsonNodeFactory.instance.objectNode().put("jsonrpc", "2.0");
        body.set("id", id == null ? NullNode.instance : id);
        body.set("result", result);
        return new McpResponse(200, Map.of(), body);
    }

    public static McpResponse error(JsonNode id, int status, int code, String message, JsonNode data) {
        var body = JsonNodeFactory.instance.objectNode().put("jsonrpc", "2.0");
        body.set("id", id == null ? NullNode.instance : id);
        ObjectNode error = body.putObject("error").put("code", code).put("message", message == null ? "" : message);
        if (data != null && !data.isEmpty()) error.set("data", data);
        return new McpResponse(status, Map.of(), body);
    }

    public McpResponse withHeader(String name, String value) {
        var copy = new LinkedHashMap<>(headers);
        copy.put(name, value);
        return new McpResponse(status, copy, body);
    }

    /** JSON-RPC 成功结果对象；不是成功结果时为 null。 */
    public ObjectNode resultObject() {
        return body != null && body.get("result") instanceof ObjectNode result ? result : null;
    }
}
