package com.yulinlin.data.mcp.server.interceptor;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.cluster.RateLimiter;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpResponse;
import java.io.IOException;
import java.util.Objects;

/** 按凭证上的 rateLimit（次 / 分钟）限流；0 表示不限。 */
@McpInternal
public final class RateLimitInterceptor implements McpInterceptor {
    private final RateLimiter limiter;

    public RateLimitInterceptor(RateLimiter limiter) { this.limiter = Objects.requireNonNull(limiter); }

    @Override public int order() { return RATE_LIMIT; }

    @Override
    public McpResponse intercept(McpExchange exchange, Chain chain) throws IOException {
        var credential = exchange.requireSubject().credential();
        if (credential.rateLimit() > 0) {
            var decision = limiter.acquire("credential:" + credential.id(), credential.rateLimit());
            if (!decision.allowed()) throw McpException.rateLimited(Math.max(1, (decision.retryAfterMs() + 999) / 1000));
        }
        return chain.proceed(exchange);
    }
}
