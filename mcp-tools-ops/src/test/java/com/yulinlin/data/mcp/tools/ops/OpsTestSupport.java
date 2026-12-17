package com.yulinlin.data.mcp.tools.ops;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.McpServerProperties;
import java.io.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import static org.junit.jupiter.api.Assertions.*;

/** 运维工具测试支持：内存幂等存储、调用上下文、完整的令牌 + McpServer 组装。 */
public class OpsTestSupport extends McpTestSupport {
    public static final String NODE = "node-1";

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

    public static Subject subject(String credentialId) {
        return new Subject(new Credential("token", credentialId, credentialId, "admin", Scope.unrestricted(), null, 0), ADMIN);
    }

    public static McpCallContext ctx(String credentialId) {
        return new McpCallContext("test", NODE, "request", subject(credentialId), "command_execute", false);
    }

    /** 完整链路：令牌签发 / 认证 → McpServer（Schema 校验、授权、审计、输出校验）→ 工具。 */
    public static class Stack {
        public final TokenEnv env = new TokenEnv(new TestAuthorizer(), new TestAccounts(), null);
        public final RecordingAuditSink audit = new RecordingAuditSink();
        public final McpServer server;
        private int id;

        public Stack(List<? extends ToolProvider> tools) {
            var properties = new McpServerProperties();
            properties.setApplicationId("test");
            properties.setInstanceId(NODE);
            server = McpServer.builder(JSON, properties).subjectResolver(env.auth).authorizer(env.authorizer)
                    .toolProviders(tools).auditSink(audit).build();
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

        public JsonNode call(String token, String tool, String argumentsJson) throws Exception {
            var result = rpc(token, "tools/call", Map.of("name", tool, "arguments", JSON.readTree(argumentsJson)));
            assertTrue(result.has("result"), result::toString);
            return result.get("result");
        }

        public JsonNode tools(String token) throws Exception { return rpc(token, "tools/list", Map.of()).path("result").path("tools"); }

        public static String errorCode(JsonNode result) {
            return result.path("isError").asBoolean() ? result.path("structuredContent").path("error").path("code").asText() : null;
        }

        public static JsonNode data(JsonNode result) {
            assertFalse(result.path("isError").asBoolean(), result::toString);
            return result.path("structuredContent").path("data");
        }
    }

    /** 不启动真实进程：finish() 之前一直“运行”，输出为构造时给定的字节。 */
    public static class FakeProcess extends Process {
        public final CountDownLatch done = new CountDownLatch(1);
        public final AtomicInteger consumed = new AtomicInteger();
        final InputStream input;
        public FakeProcess(String output) {
            input = new ByteArrayInputStream(output.getBytes()) {
                @Override public synchronized int read(byte[] b, int off, int len) {
                    int n = super.read(b, off, len);
                    if (n > 0) consumed.addAndGet(n);
                    return n;
                }
            };
        }
        public void finish() { done.countDown(); }
        public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
        public InputStream getInputStream() { return input; }
        public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        public int waitFor() throws InterruptedException { done.await(); return 0; }
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException { return done.await(timeout, unit); }
        public int exitValue() { if (isAlive()) throw new IllegalThreadStateException(); return 0; }
        public void destroy() { finish(); }
        public Process destroyForcibly() { finish(); return this; }
        public boolean isAlive() { return done.getCount() != 0; }
        public long pid() { return 987654321L; }
        public Stream<ProcessHandle> descendants() { return Stream.empty(); }
    }
}
