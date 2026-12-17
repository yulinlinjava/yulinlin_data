package com.yulinlin.data.mcp.auth.token;

import java.util.Map;

/**
 * 令牌管理操作事件，交给 {@code McpTokenService.Builder#events}；starter 默认由 TokenAuditListener 写入 AuditSink。
 *
 * @param token   操作后的令牌（DELETE 为删除前），不含 hash
 * @param actorId 操作人账号
 * @param changes 变化的字段：字段名 → {from, to}；ISSUE 时为签发参数
 */
public record McpTokenEvent(Action action, McpTokenView token, String actorId, String ip,
                            Map<String, Object> changes, long time) {
    public enum Action { ISSUE, UPDATE, ROTATE, DISABLE, ENABLE, REVOKE, DELETE }

    public McpTokenEvent {
        changes = changes == null ? Map.of() : Map.copyOf(changes);
        ip = ip == null ? "" : ip;
    }
}
