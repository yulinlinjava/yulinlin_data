package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.audit.AuditRecord;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.store.McpIds;
import com.yulinlin.data.mcp.auth.token.McpTokenEvent;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 令牌管理操作写入审计表：tool = {@code token.<action>}，accountId 为操作人，credentialId 为被操作的令牌；
 * target 只记录 keyId、所属账号、来源 IP 与变化的字段名，不含任何令牌或 hash。
 */
public final class TokenAuditListener implements Consumer<McpTokenEvent> {
    private final AuditSink sink;
    private final String applicationId;
    private final String instanceId;

    public TokenAuditListener(AuditSink sink, String applicationId, String instanceId) {
        this.sink = sink;
        this.applicationId = applicationId;
        this.instanceId = instanceId;
    }

    @Override
    public void accept(McpTokenEvent event) {
        var target = new LinkedHashMap<String, String>();
        target.put("keyId", event.token().keyId());
        target.put("ownerId", event.token().ownerId());
        if (!event.ip().isEmpty()) target.put("ip", event.ip());
        if (!event.changes().isEmpty()) target.put("changes", String.join(",", event.changes().keySet()));
        var record = AuditRecord.started(McpIds.newId(), applicationId, event.token().id(), event.actorId(),
                "token." + event.action().name().toLowerCase(Locale.ROOT), target, event.time(), instanceId, null);
        sink.finish(record.finish(true, null, event.time()), false);
    }
}
