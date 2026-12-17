package com.yulinlin.data.mcp.server;

import com.yulinlin.data.mcp.api.McpSpi;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 一次 HTTP 请求在请求级拦截器链中的状态。由各拦截器逐步填充：body → 消息 → subject。 */
@McpSpi
public final class McpExchange {
    private final McpRequest request;
    private final String requestId;
    private final Map<String, Object> attributes = new HashMap<>();
    private byte[] body;
    private JsonNode id;
    private String method;
    private ObjectNode params;
    private boolean modern;
    private Subject subject;

    public McpExchange(McpRequest request, String requestId) {
        this.request = Objects.requireNonNull(request, "request");
        this.requestId = requestId;
    }

    public McpRequest request() { return request; }
    public String requestId() { return requestId; }
    public Map<String, Object> attributes() { return attributes; }

    public byte[] body() { return body; }
    public void body(byte[] body) { this.body = body; }

    /** JSON-RPC id；通知或尚未解析时为 null。 */
    public JsonNode id() { return id; }
    public String method() { return method; }
    public ObjectNode params() { return params; }

    public void message(JsonNode id, String method, ObjectNode params) {
        this.id = id;
        this.method = method;
        this.params = params;
    }

    /** 是否按 2026-07-28 起的逐请求元数据协议处理。 */
    public boolean modern() { return modern; }
    public void modern(boolean modern) { this.modern = modern; }

    public Subject subject() { return subject; }
    public void subject(Subject subject) { this.subject = subject; }

    public Subject requireSubject() {
        if (subject == null) throw new IllegalStateException("请求尚未认证");
        return subject;
    }
}
