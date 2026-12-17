package com.yulinlin.data.mcp.tools.script;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.tools.data.DataService;
import com.yulinlin.data.mcp.tools.data.DataTestSupport;
import org.junit.jupiter.api.*;
import java.util.*;
import static com.yulinlin.data.mcp.tools.data.DataTestSupport.Stack.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 移植自旧 mcp-script 的 AnalyzeToolProviderTest，经完整链路调用。与旧行为的差异：
 * 写入不再要求 data.execute 工具权限，改为 writeGroup 的 data:{group}:write；脚本读取的组必须在 groups 中声明并逐个授权；
 * 错误以 isError 结果返回（INVALID_ARGUMENT / PERMISSION_DENIED / CONFLICT）。
 */
class AnalyzeToolTest extends DataTestSupport {
    static final String G = "mcp-test";
    Database db;
    ScriptSandbox sandbox;
    Stack stack;
    String admin;

    @BeforeEach void setup() throws Exception {
        db = new Database(true, G, "other");
        db.exec(G, "create table users(id varchar(8) primary key, level varchar(8))",
                "create table orders(user_id varchar(8), amount decimal(10,2))",
                "insert into users values ('u1','normal'),('u2','normal'),('u3','gold')",
                "insert into orders values ('u1',3000),('u1',500),('u2',100),('u3',50)");
        db.exec("other", "create table notes(id int)", "insert into notes values (1)");
        var data = new DataService(properties(List.of(G, "other"), List.of(G)), JSON, () -> null, new MemoryIdempotencyStore());
        data.initialize();
        sandbox = new ScriptSandbox(JSON);
        stack = new Stack(List.of(new AnalyzeTool(data, sandbox, new ScriptToolsProperties(), JSON)), List.of());
        admin = stack.token(null);
    }

    @AfterEach void teardown() {
        sandbox.close();
        db.close();
    }

    JsonNode call(String token, String json) throws Exception { return stack.call(token, AnalyzeTool.NAME, json); }

    int count(String sql) throws Exception { return (int) db.count(G, sql); }

    static final String LEVEL_SCRIPT = """
            const rows = query('mcp-test', `select u.id, u.level, coalesce(sum(o.amount), 0) as spent
              from users u left join orders o on o.user_id = u.id group by u.id, u.level order by u.id`);
            const levelFor = s => s >= 2000 ? 'silver' : 'normal';
            const changes = rows.filter(r => levelFor(r.spent) !== r.level && r.level !== 'gold')
                                .map(r => ({id: r.id, from: r.level, to: levelFor(r.spent)}));
            for (const c of changes) execute('mcp-test', 'update users set level = #{to} where id = #{id} and level = #{from}', c);
            return {changed: changes.length, ids: changes.map(c => c.id)};
            """;

    String args(String extra) throws Exception {
        return "{\"script\":" + JSON.writeValueAsString(LEVEL_SCRIPT) + ",\"groups\":[\"mcp-test\"]" + extra + "}";
    }

    @Test void readOnlyAnalysisReturnsOnlyTheResult() throws Exception {
        var out = data(call(admin, """
                {"groups": ["mcp-test"], "script": "const r = query('mcp-test', 'select user_id, sum(amount) as total from orders group by user_id order by total desc'); log('groups', r.length); return r[0];"}"""));
        assertEquals("u1", out.path("result").path("user_id").asText());
        assertEquals(3500, out.path("result").path("total").asInt());
        assertEquals("groups 3", out.path("logs").get(0).asText());
        assertEquals(1, out.path("queries").asInt());
        assertEquals("INVALID_ARGUMENT", errorCode(call(admin, args(""))), "没有 writeGroup 时不能 execute");
    }

    @Test void writeFlowPreviewThenCommitWithExpectation() throws Exception {
        var implicit = call(admin, args(",\"writeGroup\":\"mcp-test\""));
        assertEquals("INVALID_ARGUMENT", errorCode(implicit));
        assertEquals("dryRun", implicit.path("structuredContent").path("error").path("fields").get(0).path("path").asText());

        var preview = data(call(admin, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":true")));
        assertEquals(1, preview.path("totalAffectedRows").asInt());
        assertEquals("u1", preview.path("result").path("ids").get(0).asText());
        assertEquals(0, count("select count(*) from users where level = 'silver'"), "preview rolled back");

        var mismatch = call(admin, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":false,\"expectAffectedRows\":2"));
        assertEquals("CONFLICT", errorCode(mismatch));
        assertTrue(mismatch.path("structuredContent").path("error").path("message").asText().contains("预期影响 2 行"));

        var done = data(call(admin, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":false,\"expectAffectedRows\":1,\"requestId\":\"lv-1\"")));
        assertTrue(done.path("committed").asBoolean());
        assertEquals(1, count("select count(*) from users where level = 'silver'"));
        var replay = data(call(admin, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":false,\"expectAffectedRows\":1,\"requestId\":\"lv-1\"")));
        assertTrue(replay.path("replayed").asBoolean());
    }

    @Test void writingRequiresTheGroupWritePermission() throws Exception {
        String reader = stack.token(List.of("data.*", "data:mcp-test:read"));
        assertEquals("PERMISSION_DENIED", errorCode(call(reader, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":true"))));
        assertFalse(call(reader, "{\"groups\":[\"mcp-test\"],\"script\":\"return query('mcp-test', 'select count(*) as c from users')[0].c;\"}")
                .path("isError").asBoolean(), "只读分析只需要读权限");

        stack.env.authorizer.denied.add("data:mcp-test:write");
        assertEquals("PERMISSION_DENIED", errorCode(call(admin, args(",\"writeGroup\":\"mcp-test\",\"dryRun\":true"))), "账号没有写权限");
    }

    @Test void eachDeclaredGroupIsAuthorizedAndUndeclaredGroupsAreUnreachable() throws Exception {
        String onlyTest = stack.token(List.of("data.*", "data:mcp-test:read"));
        assertEquals("PERMISSION_DENIED", errorCode(call(onlyTest,
                "{\"groups\":[\"mcp-test\",\"other\"],\"script\":\"return 1;\"}")), "声明了没有权限的组");

        var undeclared = call(onlyTest, "{\"groups\":[\"mcp-test\"],\"script\":\"return query('other', 'select id from notes');\"}");
        assertEquals("INVALID_ARGUMENT", errorCode(undeclared), "脚本访问未声明的组");
        assertTrue(undeclared.path("structuredContent").path("error").path("message").asText().contains("groups"));

        var both = data(call(admin, "{\"groups\":[\"mcp-test\",\"other\"],\"script\":"
                + "\"return query('mcp-test', 'select count(*) as c from users')[0].c + query('other', 'select count(*) as c from notes')[0].c;\"}"));
        assertEquals(4, both.path("result").asInt());
        assertEquals("INVALID_ARGUMENT", errorCode(call(admin, "{\"script\":\"return 1;\"}")), "groups 必填");
    }

    @Test void scriptErrorRollsBackEarlierWrites() throws Exception {
        var e = call(admin, """
                {"script": "execute('mcp-test', 'update users set level = #{l} where id = #{id}', {l: 'x', id: 'u1'}); throw new Error('人工放弃');",
                 "groups": ["mcp-test"], "writeGroup": "mcp-test", "dryRun": false, "expectAffectedRows": -1}""");
        assertEquals("INVALID_ARGUMENT", errorCode(e));
        assertTrue(e.path("structuredContent").path("error").path("message").asText().contains("人工放弃"));
        assertEquals(0, count("select count(*) from users where level = 'x'"));
    }

    @Test void toolIsNotReadOnlyWhenWriteGroupsExist() throws Exception {
        var tools = stack.rpc(admin, "tools/list", Map.of()).path("result").path("tools");
        var tool = tools.get(0);
        assertEquals(AnalyzeTool.NAME, tool.path("name").asText());
        assertFalse(tool.path("annotations").path("readOnlyHint").asBoolean());
        assertTrue(tool.path("inputSchema").path("properties").has("writeGroup"));
        assertTrue(tool.path("inputSchema").path("properties").has("requestId"));
        assertEquals(List.of("script", "groups"), JSON.convertValue(tool.path("inputSchema").path("required"), List.class));
        assertTrue(tool.path("description").asText().contains("query(group, command, params)"));
        assertEquals(List.of("data:a:read", "data:b:read", "data:w:read", "data:w:write"),
                AnalyzeTool.permissions(JSON.readTree("{\"groups\":[\"a\",\"b\"],\"writeGroup\":\"w\"}")).stream().map(Object::toString).toList());
    }
}
