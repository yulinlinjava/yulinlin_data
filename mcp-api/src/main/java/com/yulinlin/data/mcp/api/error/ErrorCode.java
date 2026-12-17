package com.yulinlin.data.mcp.api.error;

/** 工具层错误码，写在 {@code structuredContent.error.code}。 */
public enum ErrorCode {
    /** 参数不合法；fields 给出字段路径。 */
    INVALID_ARGUMENT(false),
    /** 凭证 scope 或账号权限不足。 */
    PERMISSION_DENIED(false),
    NOT_FOUND(false),
    /** 与当前状态冲突（版本、唯一性、状态机）。 */
    CONFLICT(false),
    /** 限流；retryAfterMs 给出等待时间。 */
    RATE_LIMITED(true),
    /** 依赖暂不可用；操作确定没有执行，可以重试。 */
    UNAVAILABLE(true),
    /** 写操作结果未知：可能已经执行，先查询确认状态，不要自动重试。 */
    OUTCOME_UNKNOWN(false);

    private final boolean retryable;

    ErrorCode(boolean retryable) { this.retryable = retryable; }

    public boolean retryable() { return retryable; }
}
