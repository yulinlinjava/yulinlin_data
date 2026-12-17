package com.yulinlin.data.mcp.api.audit;

import java.util.Map;
import java.util.Objects;

/**
 * 一条工具调用（或令牌管理操作）审计。target 只放可展示的标识，不放命令原文、文件内容、令牌或输出。
 *
 * @param errorCode 失败时的 ErrorCode 名称，成功或进行中为 null
 */
public record AuditRecord(String id, String applicationId, String credentialId, String accountId, String tool,
                          AuditState state, Map<String, String> target, long startedAt, long finishedAt,
                          long durationMs, String errorCode, String instanceId, String requestId) {
    public AuditRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tool, "tool");
        Objects.requireNonNull(state, "state");
        target = target == null ? Map.of() : Map.copyOf(target);
    }

    public static AuditRecord started(String id, String applicationId, String credentialId, String accountId, String tool,
                                      Map<String, String> target, long startedAt, String instanceId, String requestId) {
        return new AuditRecord(id, applicationId, credentialId, accountId, tool, AuditState.STARTED, target, startedAt, 0, 0,
                null, instanceId, requestId);
    }

    public AuditRecord finish(boolean success, String errorCode, long finishedAt) {
        return new AuditRecord(id, applicationId, credentialId, accountId, tool, success ? AuditState.SUCCEEDED : AuditState.FAILED,
                target, startedAt, finishedAt, Math.max(0, finishedAt - startedAt), success ? null : errorCode, instanceId, requestId);
    }
}
