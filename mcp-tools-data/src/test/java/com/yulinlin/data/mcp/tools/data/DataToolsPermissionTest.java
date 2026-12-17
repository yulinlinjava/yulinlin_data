package com.yulinlin.data.mcp.tools.data;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.yulinlin.data.mcp.tools.data.DataTestSupport.Stack.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 经完整链路（令牌认证 → Schema 校验 → 授权 → 工具 / 资源）验证数据源组级权限：
 * data:{group}:read / write 由令牌 scope 收窄、由账号权限（McpAuthorizer）兜底；配置的 groups 只是可见上限。
 */
class DataToolsPermissionTest extends DataTestSupport {
    Database db;
    Stack stack;
    MemoryIdempotencyStore idempotency = new MemoryIdempotencyStore();

    @BeforeEach void setUp() throws Exception {
        db = new Database(true, "g1", "g2", "hidden");
        for (String g : List.of("g1", "g2", "hidden"))
            db.exec(g, "create table orders (id bigint primary key, owner varchar(20))", "insert into orders values (1, '" + g + "')");
        stack = stack(idempotency);
    }

    @AfterEach void tearDown() { db.close(); }

    Stack stack(MemoryIdempotencyStore store) {
        var data = new DataService(properties(List.of("g1", "g2"), List.of("g1")), JSON, null, store);
        data.initialize();
        // DataAccess 与服务端工具链使用同一个 McpAuthorizer（Stack 中的 TestAuthorizer）
        var access = new DataAccess((account, permission) -> current.env.authorizer.check(account, permission));
        current = new Stack(List.of(new DataTools(data, access, JSON)), List.of(new DataSchemaResources(data, access, JSON)));
        return current;
    }

    private Stack current;

    static String query(String group) { return "{\"group\":\"" + group + "\",\"command\":\"select owner from orders\"}"; }

    List<String> groups(String token) throws Exception {
        var sources = data(stack.call(token, "data.sources", "{}")).path("sources");
        var result = new ArrayList<String>();
        sources.forEach(s -> result.add(s.path("group").asText()));
        return result;
    }

    @Test void twoTokensEachReadOnlyTheirOwnGroup() throws Exception {
        String a = stack.token(List.of("data.*", "data:g1:read")), b = stack.token(List.of("data.*", "data:g2:read"));

        assertEquals(List.of("g1"), groups(a));
        assertEquals(List.of("g2"), groups(b));

        assertEquals("g1", data(stack.call(a, "data.query", query("g1"))).path("rows").get(0).path("owner").asText());
        assertEquals("g2", data(stack.call(b, "data.query", query("g2"))).path("rows").get(0).path("owner").asText());
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(a, "data.query", query("g2"))));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(b, "data.query", query("g1"))));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(a, "data.schema", "{\"group\":\"g2\"}")));
        assertFalse(stack.call(a, "data.schema", "{\"group\":\"g1\"}").path("isError").asBoolean());
    }

    @Test void resourcesFollowTheSameGroupPermission() throws Exception {
        String a = stack.token(List.of("data.*", "data:g1:read"));
        var listed = stack.rpc(a, "resources/list", Map.of()).path("result").path("resources");
        assertEquals(1, listed.size(), listed::toString);
        assertEquals("data://g1/schema", listed.get(0).path("uri").asText());

        var table = stack.rpc(a, "resources/read", Map.of("uri", "data://g1/schema/ORDERS"));
        var text = JSON.readTree(table.path("result").path("contents").get(0).path("text").asText());
        assertEquals("orders", text.path("tables").get(0).path("name").asText());
        assertEquals(List.of("id", "owner"), names(text.path("tables").get(0).path("columns")));

        assertEquals(403, stack.rpc(a, "resources/read", Map.of("uri", "data://g2/schema")).path("_status").asInt());
        var missing = stack.rpc(a, "resources/read", Map.of("uri", "data://g1/schema/nope"));
        assertTrue(missing.has("error"), missing::toString);
    }

    @Test void accountPermissionsStillApplyToUnrestrictedTokens() throws Exception {
        String token = stack.token(null);
        stack.env.authorizer.denied.add("data:g2:read");
        assertEquals(List.of("g1"), groups(token));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(token, "data.query", query("g2"))));
    }

    @Test void configuredGroupsAreTheUpperLimit() throws Exception {
        String token = stack.token(null);
        assertEquals(List.of("g1", "g2"), groups(token), "hidden 不在 groups 中");
        var result = stack.call(token, "data.query", query("hidden"));
        assertEquals("INVALID_ARGUMENT", errorCode(result));
        assertEquals("group", result.path("structuredContent").path("error").path("fields").get(0).path("path").asText());
    }

    @Test void writesNeedTheGroupWritePermission() throws Exception {
        String reader = stack.token(List.of("data.*", "data:g1:read")), writer = stack.token(List.of("data.*", "data:g1:read|write"));
        String delete = "{\"group\":\"g1\",\"dryRun\":true,\"statements\":[{\"sql\":\"delete from orders where id = 1\"}]}";
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(reader, "data.execute", delete)));
        assertEquals(1, data(stack.call(writer, "data.execute", delete)).path("totalAffectedRows").asInt());

        var sources = data(stack.call(writer, "data.sources", "{}")).path("sources");
        assertTrue(sources.get(0).path("writable").asBoolean());
        assertFalse(data(stack.call(reader, "data.sources", "{}")).path("sources").get(0).path("writable").asBoolean());

        var bad = stack.call(writer, "data.execute",
                "{\"group\":\"g1\",\"dryRun\":true,\"statements\":[{\"sql\":\"delete from orders where id = 1\"},{\"sql\":\"truncate table orders\"}]}");
        assertEquals("INVALID_ARGUMENT", errorCode(bad));
        assertEquals("statements[1].sql", bad.path("structuredContent").path("error").path("fields").get(0).path("path").asText());
        assertEquals(1, db.count("g1", "select count(*) from orders"));
    }

    @Test void requestIdIsOnlyOfferedWithAnIdempotencyStore() throws Exception {
        String token = stack.token(null);
        assertTrue(executeSchema(token).path("properties").has("requestId"));
        String committed = "{\"group\":\"g1\",\"dryRun\":false,\"expectAffectedRows\":1,\"requestId\":\"r-1\","
                + "\"statements\":[{\"sql\":\"update orders set owner = 'x' where id = 1\"}]}";
        assertEquals(1, data(stack.call(token, "data.execute", committed)).path("totalAffectedRows").asInt());
        assertTrue(data(stack.call(token, "data.execute", committed)).path("replayed").asBoolean());

        stack = stack(null);
        String other = stack.token(null);
        var schema = executeSchema(other);
        assertFalse(schema.path("properties").has("requestId"));
        assertEquals("INVALID_ARGUMENT", errorCode(stack.call(other, "data.execute", committed)), "Schema 不允许 requestId");
    }

    JsonNode executeSchema(String token) throws Exception {
        for (var tool : stack.rpc(token, "tools/list", Map.of()).path("result").path("tools"))
            if (tool.path("name").asText().equals("data.execute")) return tool.path("inputSchema");
        throw new AssertionError("data.execute 未注册");
    }

    static List<String> names(JsonNode array) {
        var list = new ArrayList<String>();
        array.forEach(n -> list.add(n.path("name").asText()));
        return list;
    }
}
