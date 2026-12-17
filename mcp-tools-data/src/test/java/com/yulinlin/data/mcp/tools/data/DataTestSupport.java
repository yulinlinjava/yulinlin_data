package com.yulinlin.data.mcp.tools.data;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.core.loadbalan.RandomLoadBalance;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.factory.WrapperFactoryImpl;
import com.yulinlin.data.core.wrapper.impl.*;
import com.yulinlin.data.jdbc.h2.H2Session;
import com.yulinlin.data.jdbc.h2.coder.H2CoderManager;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.ErrorCode;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.resource.ResourceProvider;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.McpServerProperties;
import org.h2.jdbcx.JdbcDataSource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import static org.junit.jupiter.api.Assertions.*;

/** 数据工具测试支持（以 test-jar 提供给 mcp-tools-script）：H2 数据源组、内存幂等存储、调用上下文、完整的令牌 + McpServer 组装。 */
public class DataTestSupport extends McpTestSupport {

    /** 每个组一个独立的 H2 内存库，挂到全局 SessionUtil 路由上；close 时恢复原路由。 */
    public static class Database implements AutoCloseable {
        private final RouteSession previous = SessionUtil.route();
        private final Map<String, JdbcDataSource> sources = new LinkedHashMap<>();
        private final List<H2Session> sessions = new ArrayList<>();

        /** lowerCase：H2 是否把未加引号的标识符转成小写（影响结果里的列名）。 */
        public Database(boolean lowerCase, String... groups) {
            var route = RouteSession.builder().proxyService(EntityProxyService.newInstance()).build();
            route.setLoadBalance(new RandomLoadBalance());
            route.setWrapperFactory(WrapperFactoryImpl.newInstance(InsertWrapper.class, UpdateWrapper.class,
                    DeleteWrapper.class, SelectWrapper.class, GroupWrapper.class));
            for (String group : groups) {
                var ds = new JdbcDataSource();
                ds.setURL("jdbc:h2:mem:data_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1"
                        + (lowerCase ? ";DATABASE_TO_LOWER=TRUE" : ""));
                var session = new H2Session(ds);
                session.setCoderManager(new H2CoderManager());
                session.setGroup(group);
                session.setProxyService(EntityProxyService.newInstance());
                route.registerSession(session);
                sources.put(group, ds);
                sessions.add(session);
            }
            new SessionUtil(route);
        }

        public void exec(String group, String... statements) throws Exception {
            try (var c = sources.get(group).getConnection(); var s = c.createStatement()) {
                for (String sql : statements) s.execute(sql);
            }
        }

        public long count(String group, String sql) throws Exception {
            try (var c = sources.get(group).getConnection(); var s = c.createStatement(); var rs = s.executeQuery(sql)) {
                rs.next();
                return rs.getLong(1);
            }
        }

        @Override public void close() {
            sessions.forEach(session -> session.getThreadPoolExecutor().shutdownNow());
            new SessionUtil(previous);
        }
    }

    /** 内存幂等存储，语义同 IdempotencyStoreContract。 */
    public static class MemoryIdempotencyStore implements IdempotencyStore {
        public final ConcurrentMap<String, IdempotencyRecord> rows = new ConcurrentHashMap<>();
        @Override public IdempotencyRecord find(String key) { return rows.get(key); }
        @Override public boolean claim(IdempotencyRecord record) { return rows.putIfAbsent(record.key(), record) == null; }
        @Override public void complete(String key, String result) {
            rows.computeIfPresent(key, (k, r) -> new IdempotencyRecord(r.key(), r.tool(), r.credentialId(), r.requestHash(), result, r.createdAt(), r.expiresAt()));
        }
        @Override public boolean release(String key) {
            var r = rows.get(key);
            return r != null && r.result() == null && rows.remove(key, r);
        }
        @Override public long deleteExpired(long now) {
            long before = rows.size();
            rows.values().removeIf(r -> r.expiresAt() < now);
            return before - rows.size();
        }
    }

    /** 不收窄范围、账号拥有全部权限的调用方。 */
    public static Subject subject(String credentialId) {
        return new Subject(new Credential("token", credentialId, credentialId, "admin", Scope.unrestricted(), null, 0), ADMIN);
    }

    public static McpCallContext ctx(String credentialId) {
        return new McpCallContext("test", "node-1", "request", subject(credentialId), "data.execute", false);
    }

    public static DataToolsProperties properties(List<String> groups, List<String> writeGroups) {
        var p = new DataToolsProperties();
        p.setGroups(new ArrayList<>(groups));
        p.setWriteGroups(new ArrayList<>(writeGroups));
        return p;
    }

    /** 断言是 INVALID_ARGUMENT 且字段路径为 path，返回异常便于继续检查消息。 */
    public static McpToolException assertInvalid(String path, org.junit.jupiter.api.function.Executable action) {
        var e = assertThrows(McpToolException.class, action);
        assertEquals(ErrorCode.INVALID_ARGUMENT, e.code(), e::getMessage);
        assertEquals(List.of(path), e.fields().stream().map(f -> f.path()).toList(), e::getMessage);
        return e;
    }

    /** 完整链路：令牌签发 / 认证 → McpServer（Schema 校验、授权、审计）→ 工具 / 资源。 */
    public static class Stack {
        public final TokenEnv env = new TokenEnv(new TestAuthorizer(), new TestAccounts(), null);
        public final McpServer server;
        private int id;

        public Stack(List<? extends ToolProvider> tools, List<? extends ResourceProvider> resources) {
            var properties = new McpServerProperties();
            properties.setApplicationId("test");
            server = McpServer.builder(JSON, properties).subjectResolver(env.auth).authorizer(env.authorizer)
                    .toolProviders(tools).resourceProviders(resources).auditSink(new RecordingAuditSink()).build();
        }

        /** 账号 admin 的权限由 env.authorizer 决定；scope 为 null 表示不收窄。 */
        public String token(List<String> scope) { return env.issue(ADMIN, "t" + (++id), scope).token(); }

        public JsonNode rpc(String token, String method, Object params) throws Exception {
            var body = new LinkedHashMap<String, Object>();
            body.put("jsonrpc", "2.0");
            body.put("id", ++id);
            body.put("method", method);
            body.put("params", params);
            var response = server.handle(request(token).body(JSON.writeValueAsString(body)));
            var node = response.body() == null ? JSON.createObjectNode() : response.body().deepCopy();
            if (node.isObject()) ((tools.jackson.databind.node.ObjectNode) node).put("_status", response.status());
            return node;
        }

        /** tools/call 的 result（isError 时 structuredContent.error 有错误码）。 */
        public JsonNode call(String token, String tool, String argumentsJson) throws Exception {
            var result = rpc(token, "tools/call", Map.of("name", tool, "arguments", JSON.readTree(argumentsJson)));
            assertTrue(result.has("result"), result::toString);
            return result.get("result");
        }

        public static String errorCode(JsonNode result) {
            return result.path("isError").asBoolean() ? result.path("structuredContent").path("error").path("code").asText() : null;
        }

        public static JsonNode data(JsonNode result) {
            assertFalse(result.path("isError").asBoolean(), result::toString);
            return result.path("structuredContent").path("data");
        }
    }
}
