package com.yulinlin.data.mcp.api.error;

/**
 * 参数字段错误。
 *
 * @param path   字段路径，例如 {@code items[0].id}；整个参数对象为空字符串
 * @param reason 原因
 */
public record FieldError(String path, String reason) {
    public FieldError {
        path = path == null ? "" : path;
        reason = reason == null ? "invalid" : reason;
    }
}
