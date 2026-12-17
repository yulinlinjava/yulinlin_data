package com.yulinlin.data.mcp.auth.token;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.cluster.InvalidationBus;
import com.yulinlin.data.mcp.api.store.McpToken;
import com.yulinlin.data.mcp.api.store.TokenStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;

/**
 * 令牌全量内存缓存，认证热路径不查库（不存在的 keyId 也不会打到数据库）。
 * <ul>
 *   <li>首次使用时整表加载；之后后台线程每隔 ttl 按 updatedAt 增量加载；</li>
 *   <li>本实例修改后调用 {@link #refresh} 立即重读该行，并经 {@link InvalidationBus} 通知其他实例；</li>
 *   <li>ttl &lt;= 0 时不缓存，每次直接按 keyId 查库。</li>
 * </ul>
 */
@McpInternal
public final class McpTokenCache implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(McpTokenCache.class);
    private static final int PAGE = 500;
    /** 增量窗口回看，容忍多实例之间的时钟偏差。 */
    private static final long SKEW = 5_000L;

    private final TokenStore store;
    private final long ttlMillis;
    private final Map<String, McpToken> byKeyId = new ConcurrentHashMap<>();
    private final AutoCloseable subscription;
    private ScheduledExecutorService refresher;
    private volatile boolean loaded;
    private volatile long maxUpdatedAt;

    public McpTokenCache(TokenStore store, InvalidationBus bus, long ttlMillis) {
        this.store = Objects.requireNonNull(store);
        this.ttlMillis = ttlMillis;
        this.subscription = ttlMillis > 0 && bus != null ? bus.subscribe(InvalidationBus.TOKEN, this::refresh) : null;
    }

    public boolean enabled() { return ttlMillis > 0; }

    public McpToken get(String keyId) {
        if (!enabled()) return store.findByKeyId(keyId);
        if (!loaded) load();
        return byKeyId.get(keyId);
    }

    /** 立即整表加载并开始后台增量刷新（启动时调用，避免第一个请求承担加载）。 */
    public synchronized void start() {
        if (!enabled()) return;
        load();
        if (refresher == null) {
            refresher = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("mcp-token-cache").factory());
            refresher.scheduleWithFixedDelay(this::refreshQuietly, ttlMillis, ttlMillis, TimeUnit.MILLISECONDS);
        }
    }

    /** 重读单个令牌（本实例修改后、或收到其他实例的失效通知）。 */
    public void refresh(String keyId) {
        if (!enabled() || keyId == null) return;
        var token = store.findByKeyId(keyId);
        if (token == null) byKeyId.remove(keyId);
        else put(token);
    }

    /** 增量加载 updatedAt 在上次之后变化的令牌。 */
    public synchronized void refreshUpdated() {
        if (!loaded) { load(); return; }
        long since = Math.max(0, maxUpdatedAt - SKEW);
        while (true) {
            var rows = store.listUpdatedSince(since, PAGE);
            for (var token : rows) put(token);
            if (rows.size() < PAGE) break;
            long last = rows.getLast().updatedAt();
            if (last <= since) break; // 同一毫秒超过一页：等下一轮
            since = last;
        }
    }

    private synchronized void load() {
        if (loaded) return;
        var all = new HashMap<String, McpToken>();
        long max = 0, since = 0;
        while (true) {
            var rows = store.listUpdatedSince(since, PAGE);
            for (var token : rows) { all.put(token.keyId(), token); max = Math.max(max, token.updatedAt()); }
            if (rows.size() < PAGE) break;
            // 同一毫秒的行超过一页（实际不会发生）时跳过该毫秒，避免死循环
            since = Math.max(since + 1, rows.getLast().updatedAt());
        }
        byKeyId.clear();
        byKeyId.putAll(all);
        maxUpdatedAt = max;
        loaded = true;
    }

    private void put(McpToken token) {
        byKeyId.put(token.keyId(), token);
        if (token.updatedAt() > maxUpdatedAt) maxUpdatedAt = token.updatedAt();
    }

    private void refreshQuietly() {
        try { refreshUpdated(); }
        catch (RuntimeException e) { log.warn("MCP 令牌缓存刷新失败，继续使用旧数据", e); }
    }

    @Override
    public synchronized void close() {
        if (refresher != null) refresher.shutdownNow();
        if (subscription != null) {
            try { subscription.close(); } catch (Exception ignored) { }
        }
    }
}
