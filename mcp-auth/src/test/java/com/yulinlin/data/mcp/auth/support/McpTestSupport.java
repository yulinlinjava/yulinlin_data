package com.yulinlin.data.mcp.auth.support;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.audit.*;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.*;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import com.yulinlin.data.mcp.auth.McpAuthProperties;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.local.LocalInvalidationBus;
import com.yulinlin.data.mcp.auth.token.*;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.stream.Stream;

/** mcp-auth 与 starter 测试共用：内存存储（记录调用线程）、可开关的授权器、可调时钟、令牌环境。 */
public class McpTestSupport {
    public static final ObjectMapper JSON = tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    public static final Account ADMIN = Account.of("admin"), READER = Account.of("reader");

    /** 每个内存存储记录 "方法@线程名"，用于断言热路径没有同步访问存储。 */
    public static class Probe {
        public final List<String> calls = new CopyOnWriteArrayList<>();
        protected void hit(String method) { calls.add(method + "@" + Thread.currentThread().getName()); }
        public List<String> callsOn(String thread) { return calls.stream().filter(c -> c.endsWith("@" + thread)).toList(); }
    }

    /** use / manage / invoke 分别控制 mcp:*:use、mcp:*:manage、tool:*:invoke；其他权限由 other 控制。 */
    public static class TestAuthorizer implements McpAuthorizer {
        public volatile boolean use = true, manage = true, invoke = true, other = true;
        public final Set<String> denied = ConcurrentHashMap.newKeySet();
        @Override public boolean check(Account account, Permission p) {
            if (denied.contains(p.toString())) return false;
            if (p.equals(Permission.MCP_USE)) return use;
            if (p.equals(Permission.MCP_MANAGE)) return manage;
            if (p.type().equals("tool") && p.action().equals("invoke")) return invoke;
            return other;
        }
    }

    public static class Time extends Clock {
        public volatile long now = 1000;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(now); }
        @Override public long millis() { return now; }
    }

    /** 语义与 OrmTokenStore 一致：version 乐观锁、markUsed 单调且每分钟一次。 */
    public static class MemoryTokenStore extends Probe implements TokenStore {
        public final ConcurrentMap<String, McpToken> rows = new ConcurrentHashMap<>();
        @Override public McpToken findById(String id) { hit("findById"); return id == null ? null : rows.get(id); }
        @Override public McpToken findByKeyId(String keyId) {
            hit("findByKeyId");
            return rows.values().stream().filter(t -> t.keyId().equals(keyId)).findFirst().orElse(null);
        }
        private Stream<McpToken> where(McpTokenQuery q) {
            return rows.values().stream().filter(t -> q.ownerId() == null || q.ownerId().equals(t.ownerId()))
                    .filter(t -> q.keyword() == null || t.name().contains(q.keyword()) || t.keyId().equals(q.keyword()))
                    .filter(t -> q.status() == null || t.effectiveStatus(q.now()) == q.status());
        }
        @Override public List<McpToken> list(McpTokenQuery q) {
            hit("list");
            return where(q).sorted(Comparator.comparingLong(McpToken::createdAt).reversed().thenComparing(McpToken::id, Comparator.reverseOrder()))
                    .skip((long) (q.page() - 1) * q.size()).limit(q.size()).toList();
        }
        @Override public long count(McpTokenQuery q) { hit("count"); return where(q).count(); }
        @Override public List<McpToken> listUpdatedSince(long since, int limit) {
            hit("listUpdatedSince");
            return rows.values().stream().filter(t -> t.updatedAt() >= since).sorted(Comparator.comparingLong(McpToken::updatedAt)).limit(limit).toList();
        }
        @Override public long countUnrevoked(String ownerId) {
            hit("countUnrevoked");
            return rows.values().stream().filter(t -> t.ownerId().equals(ownerId) && t.status() != McpTokenStatus.REVOKED).count();
        }
        @Override public synchronized void insert(McpToken t) {
            hit("insert");
            if (rows.values().stream().anyMatch(r -> r.keyId().equals(t.keyId())) || rows.putIfAbsent(t.id(), t) != null)
                throw new IllegalStateException("duplicate");
        }
        @Override public synchronized boolean update(McpToken t, long expected) {
            hit("update");
            var old = rows.get(t.id());
            if (old == null || old.version() != expected) return false;
            rows.put(t.id(), t.toBuilder().lastUsedAt(old.lastUsedAt()).lastUsedIp(old.lastUsedIp()).build());
            return true;
        }
        @Override public synchronized void markUsed(String id, long at, String ip) {
            hit("markUsed");
            var old = rows.get(id);
            if (old != null && old.lastUsedAt() <= at - 60_000L) rows.put(id, old.toBuilder().lastUsedAt(at).lastUsedIp(ip).build());
        }
        @Override public void delete(String id) { hit("delete"); rows.remove(id); }
    }

    public static class MemorySettingStore extends Probe implements SettingStore {
        public final ConcurrentMap<String, String> values = new ConcurrentHashMap<>();
        @Override public String get(String key) { hit("get"); return values.get(key); }
        @Override public void put(String key, String value) { hit("put"); values.put(key, value); }
    }

    /** 记录事件的审计：begin 可设置为失败；同时实现 AuditQuery（按 id 取最新状态）。 */
    public static class RecordingAuditSink extends Probe implements AuditSink, AuditQuery {
        public final List<AuditRecord> events = new CopyOnWriteArrayList<>();
        public volatile boolean failBegin;

        @Override public void begin(AuditRecord started) {
            hit("begin");
            if (failBegin) throw new IllegalStateException("audit down");
            events.add(started);
        }

        @Override public void finish(AuditRecord finished, boolean begun) { hit("finish"); events.add(finished); }

        @Override public List<AuditRecord> list(AuditCriteria q) {
            var latest = new LinkedHashMap<String, AuditRecord>();
            for (var r : events) latest.put(r.id(), r);
            return latest.values().stream()
                    .filter(r -> q.credentialId() == null || q.credentialId().equals(r.credentialId()))
                    .filter(r -> q.accountId() == null || q.accountId().equals(r.accountId()))
                    .filter(r -> q.tool() == null || q.tool().equals(r.tool()))
                    .sorted(Comparator.comparingLong(AuditRecord::startedAt).reversed())
                    .skip((long) (q.page() - 1) * q.size()).limit(q.size()).toList();
        }
    }

    /** 计数的账号解析器。 */
    public static class TestAccounts extends Probe implements AccountResolver {
        private final Function<String, Account> loader;
        public TestAccounts() { this(Account::of); }
        public TestAccounts(Function<String, Account> loader) { this.loader = loader; }
        @Override public Account load(String id) { hit("load"); return loader.apply(id); }
    }

    /** 令牌服务 + 认证的完整组装。默认关闭缓存，以便测试立即看到变化。 */
    public static class TokenEnv {
        public final MemoryTokenStore tokens = new MemoryTokenStore();
        public final MemorySettingStore settings = new MemorySettingStore();
        public final List<McpTokenEvent> events = new CopyOnWriteArrayList<>();
        public final Time time = new Time();
        public final TestAuthorizer authorizer;
        public final TestAccounts accounts;
        public final McpAuthProperties properties = new McpAuthProperties();
        public final LocalInvalidationBus bus = new LocalInvalidationBus();
        public final McpTokenService service;
        public final TokenAuthenticator authenticator;
        public final McpAuthentication auth;

        public TokenEnv() { this(new TestAuthorizer(), new TestAccounts(), null); }

        public TokenEnv(TestAuthorizer authorizer, TestAccounts accounts, java.util.function.Predicate<String> toolExists) {
            this.authorizer = authorizer;
            this.accounts = accounts;
            properties.getToken().setCacheSeconds(0);
            service = service(tokens, toolExists);
            authenticator = new TokenAuthenticator(service, time);
            auth = new McpAuthentication(List.of(authenticator), accounts, authorizer, settings, bus, 0, time);
            auth.enable(true);
        }

        public McpTokenService service(TokenStore store, java.util.function.Predicate<String> toolExists) {
            return McpTokenService.builder(store, accounts, authorizer).toolExists(toolExists).config(properties.getToken())
                    .events(events::add).bus(bus).clock(time).build();
        }

        public McpTokenService.Actor actor(Account account) { return McpTokenService.Actor.of(account); }

        public McpTokenView.Issued issue(Account account, String name, List<String> scope) {
            return service.issue(actor(account), new McpTokenService.IssueRequest(name, null, null, null, scope, null, null, null));
        }

        public Subject login(String token) { return auth.authenticate(request(token)); }
    }

    public static TestRequest request(String token) {
        var r = new TestRequest();
        if (token != null) r.header("Authorization", "Bearer " + token);
        return r;
    }

    /** 可变的 McpRequest 测试实现。 */
    public static class TestRequest implements McpRequest {
        public String method = "POST", remoteAddress = "127.0.0.1", scheme = "http", serverName = "localhost", contentType = "application/json";
        public boolean secure;
        public int port = 80;
        public byte[] body = new byte[0];
        private final Map<String, List<String>> headers = new LinkedHashMap<>();

        public TestRequest header(String name, String value) {
            headers.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(value);
            return this;
        }
        public TestRequest body(String json) { body = json.getBytes(StandardCharsets.UTF_8); return this; }
        public TestRequest remote(String ip) { remoteAddress = ip; return this; }

        @Override public String method() { return method; }
        @Override public List<String> headers(String name) { return headers.getOrDefault(name.toLowerCase(Locale.ROOT), List.of()); }
        @Override public String remoteAddress() { return remoteAddress; }
        @Override public boolean secure() { return secure; }
        @Override public String scheme() { return scheme; }
        @Override public String serverName() { return serverName; }
        @Override public int serverPort() { return port; }
        @Override public String contextPath() { return ""; }
        @Override public String contentType() { return contentType; }
        @Override public long contentLength() { return body.length; }
        @Override public InputStream body() { return new ByteArrayInputStream(body); }
    }
}
