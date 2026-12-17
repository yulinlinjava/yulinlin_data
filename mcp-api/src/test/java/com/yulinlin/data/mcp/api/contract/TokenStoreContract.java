package com.yulinlin.data.mcp.api.contract;

import com.yulinlin.data.mcp.api.store.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link TokenStore} 契约。实现模块继承并提供 {@link #store(String)}：同一 applicationId 多次调用必须共享数据
 * （模拟多实例），不同 applicationId 之间必须隔离。
 */
public abstract class TokenStoreContract {
    private static final Random RANDOM = new Random();

    /** 返回已 initialize 的存储。 */
    protected abstract TokenStore store(String applicationId);

    protected static String keyId() {
        var chars = "abcdefghijklmnopqrstuvwxyz0123456789";
        var b = new StringBuilder();
        for (int i = 0; i < 12; i++) b.append(chars.charAt(RANDOM.nextInt(chars.length())));
        return b.toString();
    }

    protected static McpToken.Builder token(String ownerId, String name, long createdAt) {
        return McpToken.builder().id(McpIds.newId()).keyId(keyId()).name(name).remark("备注").ownerId(ownerId).issuerId("admin")
                .status(McpTokenStatus.ACTIVE).scope(List.of("tool:echo:invoke")).tokenHash("hash-" + name)
                .createdAt(createdAt).updatedAt(createdAt).version(1);
    }

    @Test void roundTripsEveryField() {
        var store = store("contract-roundtrip");
        var token = token("reader", "client", 1000).expiresAt(9_000_000_000_000L)
                .scope(List.of("tool:echo:invoke", "tool:netdisk.*:invoke", "data:orders:read|write", "resource:file://docs/*:read"))
                .attributes(Map.of("tenant", "t1", "netdisk.root", "/a")).allowedIps(List.of("10.0.0.0/8", "192.168.1.1"))
                .rateLimit(30).previousHash("old").previousExpiresAt(5000).rotatedAt(4000).build();
        store.insert(token);
        var other = store("contract-roundtrip");
        assertEquals(token, other.findById(token.id()));
        assertEquals(token, other.findByKeyId(token.keyId()));
        assertNull(other.findById("missing"));
        assertNull(other.findByKeyId("zzzzzzzzzzzz"));
    }

    @Test void duplicateKeyIdIsRejected() {
        var store = store("contract-duplicate");
        var first = token("u", "a", 1000).build();
        store.insert(first);
        assertThrows(RuntimeException.class, () -> store.insert(token("u", "b", 1000).keyId(first.keyId()).build()));
        assertEquals("a", store.findByKeyId(first.keyId()).name());
    }

    @Test void updateIsOptimisticAndPreservesUsage() throws Exception {
        var a = store("contract-cas");
        var b = store("contract-cas");
        var base = token("u", "old", 1000).build();
        a.insert(base);
        a.markUsed(base.id(), 100_000, "10.0.0.1");
        assertTrue(a.update(base.toBuilder().name("first").updatedAt(2000).version(2).build(), 1));
        assertFalse(b.update(base.toBuilder().name("stale").version(2).build(), 1));
        var after = b.findById(base.id());
        assertEquals("first", after.name());
        assertEquals(2, after.version());
        assertEquals(2000, after.updatedAt());
        assertEquals(100_000, after.lastUsedAt());
        assertEquals("10.0.0.1", after.lastUsedIp());
        var barrier = new CountDownLatch(1);
        var wins = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (var store : List.of(a, b)) futures.add(pool.submit(() -> {
                barrier.await();
                if (store.update(after.toBuilder().remark("x").version(3).build(), 2)) wins.incrementAndGet();
                return null;
            }));
            barrier.countDown();
            for (var f : futures) f.get(10, TimeUnit.SECONDS);
        }
        assertEquals(1, wins.get());
        assertFalse(a.update(token("u", "ghost", 1).build(), 1), "不存在的令牌 update 返回 false");
    }

    @Test void usageIsMonotonicThrottledAndDoesNotTouchVersion() {
        var store = store("contract-usage");
        var token = token("u", "u", 1000).build();
        store.insert(token);
        store.markUsed(token.id(), 100_000, "1");
        store.markUsed(token.id(), 130_000, "2");
        assertEquals("1", store.findById(token.id()).lastUsedIp());
        store.markUsed(token.id(), 161_000, "3");
        store.markUsed(token.id(), 50_000, "4");
        var after = store.findById(token.id());
        assertEquals(161_000, after.lastUsedAt());
        assertEquals("3", after.lastUsedIp());
        assertEquals(1, after.version());
        assertEquals(1000, after.updatedAt());
        store.markUsed("missing", 200_000, "5");
    }

    @Test void queriesFilterByOwnerStatusKeywordAndPage() {
        var store = store("contract-query");
        long now = 10_000;
        var alpha = token("admin", "alpha", 1000).build();
        var beta = token("reader", "beta", 2000).status(McpTokenStatus.DISABLED).build();
        var gamma = token("admin", "gamma", 3000).expiresAt(now + 60_000).build();
        var revoked = token("reader", "delta", 4000).status(McpTokenStatus.REVOKED).build();
        for (var t : List.of(alpha, beta, gamma, revoked)) store.insert(t);
        assertEquals(4, store.count(new McpTokenQuery(null, null, null, 1, 20, now)));
        assertEquals(2, store.count(new McpTokenQuery("reader", null, null, 1, 20, now)));
        assertEquals(1, store.count(new McpTokenQuery(null, McpTokenStatus.DISABLED, null, 1, 20, now)));
        assertEquals(1, store.count(new McpTokenQuery(null, McpTokenStatus.REVOKED, null, 1, 20, now)));
        assertEquals(2, store.count(new McpTokenQuery(null, McpTokenStatus.ACTIVE, null, 1, 20, now)));
        assertEquals(1, store.count(new McpTokenQuery(null, McpTokenStatus.ACTIVE, null, 1, 20, now + 120_000)));
        assertEquals(List.of(gamma.id()), ids(store.list(new McpTokenQuery(null, McpTokenStatus.EXPIRED, null, 1, 20, now + 120_000))));
        assertEquals(1, store.count(new McpTokenQuery(null, null, "amm", 1, 20, now)), "名称模糊匹配");
        assertEquals(List.of(beta.id()), ids(store.list(new McpTokenQuery(null, null, beta.keyId(), 1, 20, now))), "keyId 精确匹配");
        assertEquals(List.of(revoked.id(), gamma.id()), ids(store.list(new McpTokenQuery(null, null, null, 1, 2, now))), "按 createdAt 倒序分页");
        assertEquals(List.of(beta.id(), alpha.id()), ids(store.list(new McpTokenQuery(null, null, null, 2, 2, now))));
        assertEquals(1, store.countUnrevoked("reader"));
        store.delete(beta.id());
        assertNull(store.findById(beta.id()));
        assertEquals(0, store.countUnrevoked("reader"));
    }

    @Test void listUpdatedSinceIsAscendingInclusiveAndLimited() {
        var store = store("contract-incremental");
        var a = token("u", "a", 1000).build();
        var b = token("u", "b", 2000).build();
        var c = token("u", "c", 3000).build();
        for (var t : List.of(c, a, b)) store.insert(t);
        assertEquals(List.of(a.id(), b.id(), c.id()), ids(store.listUpdatedSince(0, 10)));
        assertEquals(List.of(b.id(), c.id()), ids(store.listUpdatedSince(2000, 10)));
        assertEquals(List.of(a.id(), b.id()), ids(store.listUpdatedSince(0, 2)));
        assertEquals(List.of(), store.listUpdatedSince(3001, 10));
    }

    @Test void applicationsAreIsolated() {
        var token = token("u", "a", 1000).build();
        store("contract-app-a").insert(token);
        var other = store("contract-app-b");
        assertNull(other.findById(token.id()));
        assertNull(other.findByKeyId(token.keyId()));
        assertEquals(0, other.count(new McpTokenQuery(null, null, null, 1, 20, 0)));
        assertEquals(0, other.countUnrevoked("u"));
        assertEquals(List.of(), other.listUpdatedSince(0, 10));
        assertFalse(other.update(token.toBuilder().name("x").version(2).build(), 1));
        other.delete(token.id());
        assertNotNull(store("contract-app-a").findById(token.id()));
    }

    private static List<String> ids(List<McpToken> tokens) { return tokens.stream().map(McpToken::id).toList(); }
}
