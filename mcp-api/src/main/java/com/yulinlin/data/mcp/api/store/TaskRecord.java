package com.yulinlin.data.mcp.api.store;

import java.util.Objects;

/**
 * 通用任务记录（第三阶段任务模型使用）。
 *
 * @param state     由任务类型定义，例如 RUNNING / SUCCEEDED / FAILED / CANCELLED
 * @param leaseOwner 当前执行实例
 */
public record TaskRecord(String id, String type, String credentialId, String accountId, String state, String input,
                         String result, String error, String leaseOwner, long leaseExpiresAt, long createdAt,
                         long updatedAt, long version) {
    public TaskRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(state, "state");
    }
}
