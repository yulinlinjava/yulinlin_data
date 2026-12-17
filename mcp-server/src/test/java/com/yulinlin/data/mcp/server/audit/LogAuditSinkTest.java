package com.yulinlin.data.mcp.server.audit;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import com.yulinlin.data.mcp.api.audit.AuditRecord;
import com.yulinlin.data.mcp.api.audit.AuditSink;
import com.yulinlin.data.mcp.api.contract.AuditSinkContract;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.junit.jupiter.api.Assertions.*;

class LogAuditSinkTest extends AuditSinkContract {
    /** 应用的 ObjectMapper 开了缩进也必须一行一条。 */
    private final ObjectMapper json = tools.jackson.databind.json.JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private final List<String> lines = new CopyOnWriteArrayList<>();

    @Override protected AuditSink sink() { return new LogAuditSink(json, lines::add); }

    @Override protected List<AuditRecord> recorded() {
        return lines.stream().map(line -> {
            try { return json.readValue(line, AuditRecord.class); }
            catch (Exception e) { throw new AssertionError(line, e); }
        }).toList();
    }

    @Test void eachEventIsOneJsonLine() {
        var sink = sink();
        var started = started("note", java.util.Map.of("text", "第一行\n第二行"));
        sink.begin(started);
        assertEquals(1, lines.size());
        assertFalse(lines.getFirst().contains("\n"), lines.getFirst());
        assertTrue(lines.getFirst().startsWith("{\"id\":\"" + started.id() + "\""), lines.getFirst());
        assertTrue(lines.getFirst().contains("\"state\":\"STARTED\""));
    }

    @Test void defaultConstructorWritesToAuditLogger() {
        assertEquals("yulinlin.mcp.audit", LogAuditSink.LOGGER);
        new LogAuditSink(new ObjectMapper()).finish(started("echo", java.util.Map.of()).finish(true, null, 1001), false);
    }
}
