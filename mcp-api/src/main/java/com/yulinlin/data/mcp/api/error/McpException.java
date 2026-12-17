package com.yulinlin.data.mcp.api.error;

import java.util.Map;

/**
 * 协议层错误：返回 JSON-RPC error 与对应 HTTP 状态（401 时附带 {@code WWW-Authenticate: Bearer}）。
 * 工具业务错误请使用 {@link McpToolException}。
 */
public class McpException extends RuntimeException {
    /** 未单独指定 JSON-RPC code 时，按 HTTP 状态选用的服务端错误码。 */
    public static final int UNAUTHORIZED = -32001, FORBIDDEN = -32003, RATE_LIMITED = -32029, SERVER_ERROR = -32603;

    private final int status;
    private final int rpcCode;
    private final Map<String, Object> data;
    private final long retryAfterSeconds;

    public McpException(int status, String message) { this(status, defaultCode(status), message, Map.of(), 0); }

    public McpException(int status, int rpcCode, String message, Map<String, Object> data, long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.rpcCode = rpcCode;
        this.data = data == null ? Map.of() : Map.copyOf(data);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static McpException unauthorized() { return new McpException(401, "MCP 凭证或当前账号授权无效"); }

    public static McpException forbidden(String message) { return new McpException(403, message); }

    public static McpException rateLimited(long retryAfterSeconds) {
        return new McpException(429, RATE_LIMITED, "调用过于频繁，请稍后再试", Map.of("retryAfterSeconds", retryAfterSeconds), retryAfterSeconds);
    }

    /** JSON-RPC 参数错误（-32602），HTTP 200。 */
    public static McpException invalidParams(String message) { return new McpException(200, -32602, message, Map.of(), 0); }

    public int status() { return status; }
    public int rpcCode() { return rpcCode; }
    public Map<String, Object> data() { return data; }
    public long retryAfterSeconds() { return retryAfterSeconds; }

    private static int defaultCode(int status) {
        return switch (status) {
            case 401 -> UNAUTHORIZED;
            case 403 -> FORBIDDEN;
            case 404 -> -32601;
            case 429 -> RATE_LIMITED;
            case 400 -> -32600;
            default -> status >= 500 ? SERVER_ERROR : -32000;
        };
    }
}
