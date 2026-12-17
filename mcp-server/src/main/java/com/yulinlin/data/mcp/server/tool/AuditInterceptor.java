package com.yulinlin.data.mcp.server.tool;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.audit.AuditRecord;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.store.McpIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 写工具：执行前同步调用 AuditSink.begin，抛异常就拒绝执行；只读工具：结束后调用一次 finish。
 * finish 的异常只记日志。
 */
@McpInternal
public final class AuditInterceptor implements ToolInterceptor {
    private static final Logger log = LoggerFactory.getLogger(AuditInterceptor.class);
    private final AuditSink sink;
    private final Clock clock;

    public AuditInterceptor(AuditSink sink, Clock clock) {
        this.sink = Objects.requireNonNull(sink);
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    @Override public int order() { return AUDIT; }

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        var tool = invocation.tool();
        var context = invocation.context();
        var record = AuditRecord.started(McpIds.newId(), context.applicationId(), context.credentialId(), context.accountId(),
                tool.name(), target(tool.auditFields(invocation.arguments())), clock.millis(), context.instanceId(), context.requestId());
        boolean begun = false;
        if (!tool.readOnly()) {
            try {
                sink.begin(record);
                begun = true;
            } catch (RuntimeException e) {
                log.warn("MCP 审计写入失败，拒绝执行写工具 {}", tool.name(), e);
                throw McpToolException.unavailable("审计不可用，未执行工具");
            }
        }
        try {
            Object value = chain.proceed(invocation);
            finish(record.finish(true, null, clock.millis()), begun);
            return value;
        } catch (Exception e) {
            finish(record.finish(false, ToolErrors.classify(e, tool.readOnly()).code().name(), clock.millis()), begun);
            throw e;
        }
    }

    private void finish(AuditRecord record, boolean begun) {
        try { sink.finish(record, begun); }
        catch (RuntimeException e) { log.warn("MCP 审计结束状态提交失败 tool={}", record.tool(), e); }
    }

    /** 最多 16 项，键 128、值 512 字符。 */
    private static Map<String, String> target(Map<String, String> fields) {
        var target = new LinkedHashMap<String, String>();
        fields.entrySet().stream().filter(e -> e.getKey() != null && e.getValue() != null).limit(16).forEach(e ->
                target.put(e.getKey().substring(0, Math.min(e.getKey().length(), 128)), e.getValue().substring(0, Math.min(e.getValue().length(), 512))));
        return target;
    }
}
