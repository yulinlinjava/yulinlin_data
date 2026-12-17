package com.yulinlin.data.mcp.boot;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 设计要求：缓存命中时只读工具调用 0 次同步查库，写工具调用只有审计 begin 一次同步写入。
 * 内存存储记录"方法@线程"，断言请求线程上没有任何令牌 / 账号 / 设置访问；最近使用时间由后台线程 mcp-token-usage 写入。
 * 默认审计写日志不查库；这里用记录型 AuditSink 断言只读调用不触发同步的 begin。
 */
class McpCacheHitTest extends StarterTestSupport {
    static final String READ = "{\"jsonrpc\":\"2.0\",\"id\":%d,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"n\":%d}}}";
    static final String WRITE = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"note\",\"arguments\":{\"text\":\"x\"}}}";

    @Test void readOnlyToolCallsOnCacheHitDoNoSynchronousStoreAccess() throws Exception {
        try (var f = new Fixture(60)) {
            String thread = Thread.currentThread().getName();
            // 预热：开关与账号首次加载（令牌缓存已在 start() 整表加载）
            f.handle(READ.formatted(0, 0));
            clear(f);
            for (int i = 1; i <= 20; i++) {
                var body = f.handle(READ.formatted(i, i));
                assertFalse(body.path("result").path("isError").asBoolean(), body::toString);
                assertEquals(i, body.path("result").path("structuredContent").path("data").path("n").asInt());
            }
            f.handle("{\"jsonrpc\":\"2.0\",\"id\":99,\"method\":\"tools/list\"}");
            assertEquals(List.of(), f.tokens.callsOn(thread), "token store");
            assertEquals(List.of(), f.accounts.callsOn(thread), "account resolver");
            assertEquals(List.of(), f.settings.callsOn(thread), "setting store");
            assertTrue(f.audit.callsOn(thread).stream().noneMatch(c -> c.startsWith("begin@")), "只读工具不调用 begin");
            assertEquals(21, f.audit.events.stream().filter(r -> r.tool().equals("echo")).count(), "每次只读调用一条结束事件（含预热）");
            assertEquals(21, f.calls.get());
        }
    }

    @Test void writeToolCallDoesExactlyOneSynchronousAuditBegin() throws Exception {
        try (var f = new Fixture(60)) {
            String thread = Thread.currentThread().getName();
            f.handle(READ.formatted(0, 0));
            clear(f);
            var body = f.handle(WRITE);
            assertFalse(body.path("result").path("isError").asBoolean(), body::toString);
            assertEquals(List.of("begin@" + thread, "finish@" + thread), f.audit.callsOn(thread));
            assertEquals(List.of(), f.tokens.callsOn(thread));
            assertEquals(List.of(), f.accounts.callsOn(thread));
            assertEquals(List.of(), f.settings.callsOn(thread));
        }
    }

    @Test void localTokenChangesTakeEffectImmediatelyDespiteCache() throws Exception {
        try (var f = new Fixture(60)) {
            f.handle(READ.formatted(0, 0));
            f.service.disable(f.actor(), f.tokenId);
            assertEquals(401, f.server.handle(request(f.token).body(READ.formatted(1, 1))).status());
            f.service.enable(f.actor(), f.tokenId);
            f.scope(List.of("other.*"));
            assertEquals(403, f.server.handle(request(f.token).body(READ.formatted(2, 2))).status());
        }
    }

    private static void clear(Fixture f) {
        f.tokens.calls.clear();
        f.accounts.calls.clear();
        f.settings.calls.clear();
        f.audit.calls.clear();
    }
}
