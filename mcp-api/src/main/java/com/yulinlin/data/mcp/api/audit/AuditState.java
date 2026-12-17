package com.yulinlin.data.mcp.api.audit;

public enum AuditState {
    /** 已开始；写工具执行前同步写入。重启后仍为 STARTED 的记录结果未知。 */
    STARTED,
    SUCCEEDED,
    FAILED
}
