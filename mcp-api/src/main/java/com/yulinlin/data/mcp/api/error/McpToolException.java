package com.yulinlin.data.mcp.api.error;

import java.util.List;
import java.util.Objects;

/**
 * 工具层错误：返回 {@code isError:true} 的工具结果，structuredContent 为
 * {@code {"error":{"code","message","fields","retryable","hint"}}}，不会变成 JSON-RPC 错误。
 */
public class McpToolException extends RuntimeException {
    private final ErrorCode code;
    private final List<FieldError> fields;
    private final boolean retryable;
    private final String hint;
    private final long retryAfterMs;

    public McpToolException(ErrorCode code, String message) { this(code, message, List.of(), null, 0, null); }

    public McpToolException(ErrorCode code, String message, List<FieldError> fields, String hint, long retryAfterMs, Throwable cause) {
        super(message, cause);
        this.code = Objects.requireNonNull(code, "code");
        this.fields = fields == null ? List.of() : List.copyOf(fields);
        this.retryable = code.retryable();
        this.hint = hint;
        this.retryAfterMs = Math.max(0, retryAfterMs);
    }

    public static McpToolException invalidArgument(String message, List<FieldError> fields) {
        return new McpToolException(ErrorCode.INVALID_ARGUMENT, message, fields, "按 inputSchema 修正 fields 中列出的参数后再调用", 0, null);
    }

    public static McpToolException invalidArgument(String path, String reason) {
        return invalidArgument("参数不合法", List.of(new FieldError(path, reason)));
    }

    public static McpToolException permissionDenied(String message) {
        return new McpToolException(ErrorCode.PERMISSION_DENIED, message, List.of(), "当前凭证或账号没有该权限，不要换方式绕过", 0, null);
    }

    public static McpToolException notFound(String message) { return new McpToolException(ErrorCode.NOT_FOUND, message); }

    public static McpToolException conflict(String message) { return new McpToolException(ErrorCode.CONFLICT, message); }

    public static McpToolException rateLimited(String message, long retryAfterMs) {
        return new McpToolException(ErrorCode.RATE_LIMITED, message, List.of(), "等待 retryAfterMs 后再试", retryAfterMs, null);
    }

    public static McpToolException unavailable(String message) {
        return new McpToolException(ErrorCode.UNAVAILABLE, message, List.of(), "操作没有执行，可以稍后重试", 0, null);
    }

    public static McpToolException outcomeUnknown(String message) {
        return new McpToolException(ErrorCode.OUTCOME_UNKNOWN, message, List.of(), "操作可能已经执行，先查询确认当前状态，不要自动重试", 0, null);
    }

    public ErrorCode code() { return code; }
    public List<FieldError> fields() { return fields; }
    public boolean retryable() { return retryable; }
    public String hint() { return hint; }
    public long retryAfterMs() { return retryAfterMs; }
}
