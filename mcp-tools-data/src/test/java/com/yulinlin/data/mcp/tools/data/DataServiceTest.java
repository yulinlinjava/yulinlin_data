package com.yulinlin.data.mcp.tools.data;

import com.yulinlin.data.mcp.api.error.ErrorCode;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.tools.data.DataService.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自旧 mcp-data 的 McpDataServiceTest；参数错误改为带字段路径的 INVALID_ARGUMENT，幂等改用 IdempotencyStore。 */
@SuppressWarnings("unchecked")
class DataServiceTest extends DataTestSupport {
    static final String G = "mcp-test";
    Database db;
    DataToolsProperties properties;
    MemoryIdempotencyStore idempotency;
    DataService data;

    @BeforeEach
    void setUp() throws Exception {
        db = new Database(false, G);
        db.exec(G, "create table orders (id bigint primary key, status varchar(20), amount decimal(12,2), note varchar(50), created_at timestamp)",
                "comment on table orders is '订单'");
        for (int i = 1; i <= 10; i++)
            db.exec(G, "insert into orders values (" + i + ", '" + (i % 2 == 0 ? "paid" : "new") + "', " + i + ".50, "
                    + (i == 3 ? "null" : "'n" + i + "'") + ", timestamp '2026-11-0" + Math.min(i, 9) + " 10:00:00')");
        properties = properties(List.of("*"), List.of(G));
        properties.setMaxRows(5);
        idempotency = new MemoryIdempotencyStore();
        data = new DataService(properties, JSON, null, idempotency);
        data.initialize();
    }

    @AfterEach void tearDown() { db.close(); }

    private long count(String where) throws Exception { return db.count(G, "select count(*) from orders where " + where); }

    @Test
    void sourcesAndSchemaDescribeTheProjectDataSources() {
        var sources = (List<Map<String, Object>>) data.describeSources(g -> true, g -> true).get("sources");
        assertEquals(1, sources.size());
        assertEquals(G, sources.get(0).get("group"));
        assertEquals("jdbc", sources.get(0).get("type"));
        assertEquals(true, sources.get(0).get("writable"));
        assertTrue(String.valueOf(sources.get(0).get("database")).startsWith("H2"));
        assertEquals(false, ((List<Map<String, Object>>) data.describeSources(g -> true, g -> false).get("sources")).get(0).get("writable"),
                "没有写权限时 writable=false");
        assertEquals(List.of(), data.describeSources(g -> false, g -> true).get("sources"), "没有读权限的组不列出");

        var tables = (List<Map<String, Object>>) data.schema(G, null).get("tables");
        assertTrue(tables.stream().anyMatch(t -> "ORDERS".equals(t.get("name")) && "订单".equals(t.get("comment"))));
        var detail = (List<Map<String, Object>>) data.schema(G, "order").get("tables");
        assertEquals(List.of("ID"), detail.get(0).get("primaryKey"));
        assertInvalid("group", () -> data.schema("missing", null));
    }

    @Test
    void queryReturnsTypedValuesNullColumnsAndTruncates() {
        var params = new HashMap<String, Object>();
        params.put("ids", List.of(3L, 4L));
        var result = data.query(G, "select id, amount, note, created_at from orders where id in (#{ids}) order by id", params, 100);
        assertEquals(List.of("ID", "AMOUNT", "NOTE", "CREATED_AT"), result.get("columns"));
        var rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(3L, rows.get(0).get("ID"));
        assertEquals(3.5, rows.get(0).get("AMOUNT"));
        assertTrue(rows.get(0).containsKey("NOTE"));
        assertNull(rows.get(0).get("NOTE"));
        assertEquals("2026-11-03 10:00:00", rows.get(0).get("CREATED_AT"));
        assertEquals(false, result.get("truncated"));

        var all = data.query(G, "select id from orders order by id", Map.of(), 100);
        assertEquals(5, all.get("rowCount"));
        assertEquals(true, all.get("truncated"));
        assertEquals(2, data.query(G, "select id from orders", Map.of(), 2).get("rowCount"));
    }

    @Test
    void queryRejectsWritesAndTextSubstitutionWithFieldPaths() throws Exception {
        assertInvalid("command", () -> data.query(G, "delete from orders where id = 1", Map.of(), 5));
        assertInvalid("command", () -> data.query(G, "select * from ${t}", Map.of(), 5));
        assertInvalid("command", () -> data.query(G, "select * from orders where status = '#{s}'", Map.of("s", "x"), 5));
        assertInvalid("params", () -> data.query(G, "select * from orders where id = #{id}", Map.of(), 5));
        var error = assertThrows(IllegalArgumentException.class, () -> data.query(G, "select * from no_such_table", Map.of(), 5));
        assertTrue(error.getMessage().startsWith("执行失败"));
        assertEquals(10, count("1=1"));
    }

    @Test
    void executeDryRunCommitMismatchAndReplay() throws Exception {
        var ctx = ctx("cred");
        var update = List.of(new Statement("update orders set status = #{to} where status = #{from}", Map.of("to", "done", "from", "paid")),
                new Statement("select count(*) as c from orders where status = 'done'", Map.of()));

        var dry = data.execute(ctx, G, update, true, null, null);
        assertEquals(5L, ((Number) dry.get("totalAffectedRows")).longValue());
        assertEquals(false, dry.get("committed"));
        var results = (List<Map<String, Object>>) dry.get("results");
        assertEquals(5L, ((List<Map<String, Object>>) results.get(1).get("rows")).get(0).get("C"));
        assertEquals(0, count("status = 'done'"));

        assertInvalid("expectAffectedRows", () -> data.execute(ctx, G, update, false, null, null));
        var mismatch = assertThrows(McpToolException.class, () -> data.execute(ctx, G, update, false, 4L, null));
        assertEquals(ErrorCode.CONFLICT, mismatch.code());
        assertTrue(mismatch.getMessage().contains("已全部回滚"));
        assertEquals(0, count("status = 'done'"));

        var done = data.execute(ctx, G, update, false, 5L, "req-1");
        assertEquals(true, done.get("committed"));
        assertEquals(5, count("status = 'done'"));
        assertNotNull(idempotency.rows.values().iterator().next().result(), "提交后保存结果");
        var replay = data.execute(ctx, G, update, false, 5L, "req-1");
        assertEquals(true, replay.get("replayed"));
        var reused = assertThrows(McpToolException.class, () -> data.execute(ctx, G,
                List.of(new Statement("delete from orders where id = 1", Map.of())), false, 1L, "req-1"));
        assertEquals(ErrorCode.CONFLICT, reused.code());
        assertEquals(10, count("1=1"));
        assertEquals(true, data.execute(ctx("other"), G, update, false, 0L, "req-1").get("committed"), "requestId 按凭证隔离");

        var unknown = data.execute(ctx, G, List.of(new Statement("update orders set note = #{n} where id = 1", mapOf("n", null))), false, -1L, null);
        assertTrue(String.valueOf(unknown.get("warning")).contains("expectAffectedRows=-1"));
        assertEquals(1, count("id = 1 and note is null"));
    }

    @Test
    void failedExecutionReleasesRequestId() throws Exception {
        var delete = List.of(new Statement("delete from orders where id = 1", Map.of()));
        assertThrows(McpToolException.class, () -> data.execute(ctx("c"), G, delete, false, 2L, "req-2"));
        assertTrue(idempotency.rows.isEmpty(), "未提交时释放编号");
        assertEquals(true, data.execute(ctx("c"), G, delete, false, 1L, "req-2").get("committed"));
        assertEquals(9, count("1=1"));
    }

    @Test
    void requestIdNeedsAnIdempotencyStore() {
        var without = new DataService(properties, JSON, null, null);
        assertFalse(without.requestIdSupported());
        assertInvalid("requestId", () -> without.execute(ctx("c"), G,
                List.of(new Statement("delete from orders where id = 1", Map.of())), false, 1L, "req-1"));
    }

    @Test
    void invalidStatementsPointAtTheStatement() throws Exception {
        var statements = List.of(new Statement("delete from orders where id = 1", Map.of()),
                new Statement("drop table orders", Map.of()));
        var e = assertInvalid("statements[1].sql", () -> data.execute(ctx("c"), G, statements, true, null, null));
        assertTrue(e.getMessage().contains("不支持的语句类型"));
        assertInvalid("statements[0].sql", () -> data.execute(ctx("c"), G, List.of(new Statement("delete from orders", Map.of())), true, null, null));
        assertInvalid("statements[0].params", () -> data.execute(ctx("c"), G,
                List.of(new Statement("delete from orders where id = #{id}", Map.of())), true, null, null));
        assertEquals(10, count("1=1"));
    }

    @Test
    void failingStatementRollsBackWholeTransaction() throws Exception {
        var statements = List.of(new Statement("delete from orders where id = 1", Map.of()),
                new Statement("insert into orders(id, status) values (2, 'dup')", Map.of()));
        var error = assertInvalid("statements[1].sql", () -> data.execute(ctx("c"), G, statements, false, 2L, null));
        assertTrue(error.getMessage().startsWith("第 1 条语句失败"));
        assertEquals(10, count("1=1"));
    }

    @Test
    void readOnlyGroupsCannotWrite() {
        var readOnly = new DataService(properties(List.of("*"), List.of()), JSON, null, null);
        assertFalse(readOnly.writeEnabled());
        assertInvalid("group", () -> readOnly.execute(ctx("c"), G,
                List.of(new Statement("delete from orders where id = 1", Map.of())), true, null, null));
    }

    @Test
    void unknownConfiguredGroupFailsStartup() {
        var broken = new DataService(properties(List.of("nope"), List.of()), JSON, null, null);
        assertThrows(IllegalStateException.class, broken::initialize);
    }

    @Test
    void scriptScopeReadsDeclaredGroupsAndWritesInOneTransaction() throws Exception {
        var analysis = data.script(ctx("c"), Set.of(G), null, false, null, null, "s", 1000, scope -> {
            var rows = scope.query(G, "select id from orders", Map.of());
            assertEquals(10, rows.size(), "脚本不按 maxRows 截断");
            assertThrows(IllegalArgumentException.class, () -> scope.execute(G, "delete from orders where id = 1", Map.of()));
            return Map.of("result", rows.size());
        });
        assertEquals(10, analysis.get("result"));
        data.script(ctx("c"), Set.of(), null, false, null, null, "s", 1000, scope -> {
            var e = assertThrows(IllegalArgumentException.class, () -> scope.query(G, "select 1", Map.of()));
            assertTrue(e.getMessage().contains("groups"), "未声明的组不能读");
            return Map.of();
        });
        assertThrows(IllegalArgumentException.class, () -> data.script(ctx("c"), Set.of(G), null, false, null, null, "s", 3,
                scope -> Map.of("result", scope.query(G, "select id from orders", Map.of()))), "超过行数预算");

        var dry = data.script(ctx("c"), Set.of(), G, true, null, null, "s", 1000, scope -> {
            long n = scope.execute(G, "delete from orders where id <= #{max}", Map.of("max", 3));
            var left = scope.queryOne(G, "select count(*) as c from orders", Map.of());
            return Map.of("result", List.of(n, left.get("C")));
        });
        assertEquals(List.of(3L, 7L), dry.get("result"));
        assertEquals(3L, ((Number) dry.get("totalAffectedRows")).longValue());
        assertEquals(10, count("1=1"));
    }

    private static Map<String, Object> mapOf(String key, Object value) {
        var map = new HashMap<String, Object>();
        map.put(key, value);
        return map;
    }
}
