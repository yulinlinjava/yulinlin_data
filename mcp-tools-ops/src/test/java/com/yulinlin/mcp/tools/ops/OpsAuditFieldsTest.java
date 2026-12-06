package com.yulinlin.mcp.tools.ops;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自 mcp-ops 的 OpsAuditTargetsTest：审计字段改由工具的 auditFields(args) 声明。 */
class OpsAuditFieldsTest {
    static final ObjectMapper JSON = new ObjectMapper();

    @Test void commandTextCwdAndInstanceAreRecorded() throws Exception {
        var target = new OpsAuditFields("server-01", true).of("command_execute",
                JSON.readTree("{\"command\":\"systemctl restart nginx\",\"cwd\":\"/opt\",\"requestId\":\"r1\"}"));
        assertEquals("server-01", target.get("instance"));
        assertEquals("systemctl restart nginx", target.get("command"));
        assertEquals("/opt", target.get("cwd"));
        assertEquals("r1", target.get("requestId"));
    }

    @Test void commandTextCanBeTurnedOffAndOtherToolsGetIdentifiers() throws Exception {
        var fields = new OpsAuditFields("server-01", false);
        var command = fields.of("command_execute", JSON.readTree("{\"command\":\"echo secret\"}"));
        assertFalse(command.containsKey("command"));
        assertEquals("11", command.get("commandLength"));
        assertEquals("abc", fields.of("task_output", JSON.readTree("{\"id\":\"abc\"}")).get("taskId"));
        var stop = fields.of("process_stop", JSON.readTree("{\"pid\":42,\"force\":true}"));
        assertEquals("42", stop.get("pid"));
        assertEquals("true", stop.get("force"));
        assertEquals(Map.of("instance", "server-01"), fields.of("server_info", JSON.readTree("{}")));
    }

    @Test void longValuesAreLimited() throws Exception {
        var target = new OpsAuditFields("n", true).of("command_execute", JSON.valueToTree(Map.of("command", "x".repeat(2000))));
        assertEquals(OpsAuditFields.MAX_VALUE, target.get("command").length());
    }
}
