package com.yulinlin.mcp.server.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.mcp.api.audit.AuditRecord;
import com.yulinlin.mcp.api.audit.AuditSink;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 默认审计：写到 logger {@value #LOGGER}（INFO），每个事件一行 JSON（AuditRecord 全部字段）。
 * 写工具会有 STARTED 与结束两行，只读工具只有结束一行；按 id 关联。日志的落盘、轮转、采集交给应用的日志配置。
 */
public final class LogAuditSink implements AuditSink {
    public static final String LOGGER = "yulinlin.mcp.audit";
    private static final Logger log = LoggerFactory.getLogger(LOGGER);
    private final ObjectMapper json;
    private final Consumer<String> writer;

    public LogAuditSink(ObjectMapper json) { this(json, log::info); }

    /** 测试或自定义输出使用。 */
    public LogAuditSink(ObjectMapper json, Consumer<String> writer) {
        this.json = Objects.requireNonNull(json);
        this.writer = Objects.requireNonNull(writer);
    }

    @Override
    public void begin(AuditRecord started) { writer.accept(line(started)); }

    @Override
    public void finish(AuditRecord finished, boolean begun) { writer.accept(line(finished)); }

    private String line(AuditRecord record) {
        try {
            return json.writer().without(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT).writeValueAsString(record);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("审计记录无法序列化", e);
        }
    }
}
