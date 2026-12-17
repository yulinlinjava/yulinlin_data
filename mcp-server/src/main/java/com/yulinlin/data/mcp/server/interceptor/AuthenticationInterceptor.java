package com.yulinlin.data.mcp.server.interceptor;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.security.SubjectResolver;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.McpResponse;
import java.io.IOException;
import java.util.Objects;

/** 产出 Subject（凭证 + 账号权限快照）。缓存由 SubjectResolver 实现负责。 */
@McpInternal
public final class AuthenticationInterceptor implements McpInterceptor {
    private final SubjectResolver resolver;

    public AuthenticationInterceptor(SubjectResolver resolver) { this.resolver = Objects.requireNonNull(resolver); }

    @Override public int order() { return AUTHENTICATION; }

    @Override
    public McpResponse intercept(McpExchange exchange, Chain chain) throws IOException {
        exchange.subject(Objects.requireNonNull(resolver.authenticate(exchange.request()), "subject"));
        return chain.proceed(exchange);
    }
}
