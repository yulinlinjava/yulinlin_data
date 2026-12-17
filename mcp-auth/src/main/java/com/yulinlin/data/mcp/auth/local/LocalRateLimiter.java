package com.yulinlin.data.mcp.auth.local;

import com.yulinlin.data.mcp.api.cluster.RateLimiter;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/** 单实例固定窗口限流（每分钟）。多实例时每个实例分别计数；需要全局限流时用 mcp-cluster-redis。 */
public final class LocalRateLimiter implements RateLimiter {
    private static final long WINDOW = 60_000L;
    private final Clock clock;
    private final Map<String, long[]> windows = new LinkedHashMap<>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, long[]> eldest) { return size() > 10_000; }
    };

    public LocalRateLimiter() { this(Clock.systemUTC()); }

    public LocalRateLimiter(Clock clock) { this.clock = clock; }

    @Override
    public Decision acquire(String key, int permitsPerMinute) {
        if (permitsPerMinute <= 0) return Decision.ALLOWED;
        long now = clock.millis(), window = now / WINDOW;
        synchronized (windows) {
            var counter = windows.computeIfAbsent(key, k -> new long[]{window, 0});
            if (counter[0] != window) { counter[0] = window; counter[1] = 0; }
            if (counter[1] >= permitsPerMinute) return new Decision(false, (window + 1) * WINDOW - now);
            counter[1]++;
            return Decision.ALLOWED;
        }
    }
}
