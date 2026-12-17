package com.yulinlin.data.mcp.tools.data;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自旧 DataAuditTargetsTest：审计字段改由各数据工具的 ToolDefinition.auditFields(args) 提供（等同 @McpAudit）。 */
class DataAuditFieldsTest extends DataTestSupport {
    final DataTools tools = new DataTools(new DataService(properties(List.of("*"), List.of("biz")), JSON, null, null),
            new DataAccess((account, permission) -> true), JSON);

    Map<String, String> audit(String tool, String args) throws Exception {
        return tools.tools().stream().filter(t -> t.name().equals(tool)).findFirst().orElseThrow().auditFields(JSON.readTree(args));
    }

    @Test
    void recordsGroupCommandAndWriteControlsButNotParameterValues() throws Exception {
        var query = audit("data.query", "{\"group\":\"biz\",\"command\":\"select * from t where id = #{id}\",\"params\":{\"id\":\"secret\"}}");
        assertEquals("biz", query.get("group"));
        assertEquals("select * from t where id = #{id}", query.get("command"));
        assertFalse(query.containsValue("secret"));

        var execute = audit("data.execute", "{\"group\":\"biz\",\"dryRun\":true,\"expectAffectedRows\":3,\"statements\":[{\"sql\":\"delete from t where id = 1\"}]}");
        assertEquals("true", execute.get("dryRun"));
        assertEquals("3", execute.get("expectAffectedRows"));
        assertEquals("1", execute.get("statements"));
        assertEquals("delete from t where id = 1", execute.get("sql0"));

        assertEquals(Map.of(), audit("data.sources", "{}"));
        assertEquals(Map.of(), DataAuditFields.of(null));
        String longSql = "select '" + "x".repeat(600) + "'";
        assertEquals(501, DataAuditFields.of(JSON.createObjectNode().put("command", longSql)).get("command").length(), "超长内容截断");
    }

    @Test
    void toolsDeclareGroupPermissions() throws Exception {
        var query = tools.tools().stream().filter(t -> t.name().equals("data.query")).findFirst().orElseThrow();
        assertEquals(List.of("tool:data.query:invoke", "data:biz:read"),
                query.permissions(JSON.readTree("{\"group\":\"biz\"}")).stream().map(Object::toString).toList());
        var execute = tools.tools().stream().filter(t -> t.name().equals("data.execute")).findFirst().orElseThrow();
        assertEquals(List.of("tool:data.execute:invoke", "data:biz:write"),
                execute.permissions(JSON.readTree("{\"group\":\"biz\"}")).stream().map(Object::toString).toList());
        assertFalse(execute.readOnly());
        assertTrue(query.readOnly());
    }
}
