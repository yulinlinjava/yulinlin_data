package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.annotation.McpPrompt;
import com.yulinlin.data.mcp.api.annotation.McpPromptArgument;
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.mcp.api.prompt.*;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.SettingStore;
import com.yulinlin.data.mcp.api.store.TokenStore;
import com.yulinlin.data.mcp.server.prompt.PromptRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** @McpPrompt 自动注册；prompts/list、prompts/get 的权限过滤（prompt:&lt;name&gt;:get + 模板要求的工具）与参数错误。 */
class McpPromptTest extends StarterTestSupport {
    public record Range(@McpPromptArgument(description = "开始日期") String from, @McpPromptArgument(required = false) String to) { }

    public static class Prompts {
        @McpTool(name = "ping", description = "读取服务状态", readOnly = true)
        public String ping() { return "ok"; }

        @McpPrompt(name = "order.review", title = "复核订单", description = "复核一个订单", tools = "ping")
        public String review(@McpPromptArgument(description = "订单号") String orderId,
                             @McpPromptArgument(name = "focus", required = false) String what) {
            return "复核订单 " + orderId + (what == null ? "" : "，重点：" + what);
        }

        @McpPrompt(name = "order.report", description = "生成订单报表")
        public List<PromptMessage> report(McpCallContext context, Range range) {
            return List.of(PromptMessage.user("统计 " + range.from() + " 到 " + (range.to() == null ? "今天" : range.to())),
                    PromptMessage.assistant(context == null ? "no-context" : "ok"));
        }
    }

    public static class BadPrompts {
        @McpPrompt(name = "bad", description = "参数类型不支持")
        public String bad(int count) { return ""; }
    }

    ApplicationContextRunner runner(java.util.function.Supplier<?> bean) {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(McpAutoConfiguration.class))
                .withPropertyValues("yulinlin.mcp.enabled=true", "yulinlin.mcp.application-id=test")
                .withBean(ObjectMapper.class, () -> JSON)
                .withBean(TokenStore.class, MemoryTokenStore::new)
                .withBean(SettingStore.class, MemorySettingStore::new)
                .withBean(com.yulinlin.data.mcp.api.store.IdempotencyStore.class, McpAnnotatedToolTest.NoIdempotency::new)
                .withBean(com.yulinlin.data.mcp.api.store.TaskStore.class, McpAnnotatedToolTest.NoTasks::new)
                .withBean(McpAuthorizer.class, TestAuthorizer::new)
                .withBean(AccountResolver.class, () -> id -> com.yulinlin.data.mcp.boot.security.Accounts.of(new User(id)))
                .withBean("businessPrompts", Object.class, bean::get);
    }

    static Subject subject() { return new Subject(new Credential("token", "credential", "c", "admin", null, Map.of(), 0), admin()); }

    @Test void annotatedPromptsAreRegisteredWithArgumentsFromParametersAndRecords() {
        runner(Prompts::new).run(c -> {
            assertThat(c).hasNotFailed();
            var registry = c.getBean(PromptRegistry.class);
            assertFalse(registry.isEmpty());
            var provider = registry.find("order.review").orElseThrow();
            var prompts = provider.list(subject());
            var review = prompts.stream().filter(p -> p.name().equals("order.review")).findFirst().orElseThrow();
            assertEquals("复核订单", review.title());
            assertEquals(List.of(new PromptArgument("orderId", "订单号", true), new PromptArgument("focus", null, false)), review.arguments());
            assertEquals(List.of("ping"), provider.requiredTools("order.review"));
            var report = prompts.stream().filter(p -> p.name().equals("order.report")).findFirst().orElseThrow();
            assertEquals(List.of("from", "to"), report.arguments().stream().map(PromptArgument::name).toList());

            var result = provider.get(subject(), "order.review", Map.of("orderId", "o-1", "focus", "退款"));
            assertEquals("复核一个订单", result.description());
            assertEquals(List.of(PromptMessage.user("复核订单 o-1，重点：退款")), result.messages());
            assertEquals(2, provider.get(subject(), "order.report", Map.of("from", "2026-11-01")).messages().size());
            assertThrows(IllegalArgumentException.class, () -> provider.get(subject(), "order.review", Map.of()));
            assertThrows(IllegalArgumentException.class, () -> provider.get(subject(), "order.review", Map.of("orderId", "o", "x", "1")));
        });
    }

    @Test void invalidSignatureFailsStartup() {
        runner(BadPrompts::new).run(c -> assertThat(c).hasFailed());
    }

    @Test void withoutPromptsTheMethodsAreNotAvailable() throws Exception {
        try (var f = new Fixture()) {
            f.rpc(LIST).andExpect(jsonPath("$.error.code").value(-32601));
        }
    }

    static final String LIST = """
            {"jsonrpc":"2.0","id":1,"method":"prompts/list","params":{}}
            """;

    static String get(String name, String arguments) {
        return """
            {"jsonrpc":"2.0","id":2,"method":"prompts/get","params":{"name":"%s","arguments":%s}}
            """.formatted(name, arguments);
    }

    /** 两个模板：read 要求只读工具 echo，write 要求写工具 note。 */
    static PromptProvider provider() {
        return new PromptProvider() {
            public List<PromptDescriptor> list(Subject subject) {
                return List.of(new PromptDescriptor("read", "只读", List.of(new PromptArgument("q", "问题", true))),
                        new PromptDescriptor("write", "写入", List.of()));
            }
            public boolean handles(String name) { return name.equals("read") || name.equals("write"); }
            public List<String> requiredTools(String name) { return name.equals("read") ? List.of("echo") : List.of("note"); }
            public PromptResult get(Subject subject, String name, Map<String, String> arguments) {
                if (name.equals("read") && arguments.get("q") == null) throw new IllegalArgumentException("缺少必填参数: q");
                var context = McpCallContext.current();
                return new PromptResult(null, List.of(PromptMessage.user(name + ":" + arguments.get("q") + ":" + (context == null ? "-" : context.accountId()))));
            }
        };
    }

    @Test void listAndGetRequirePromptPermissionAndTheToolsTheyUse() throws Exception {
        try (var f = new Fixture()) {
            f.prompts.register(provider());
            f.rpc("""
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"t","version":"1"}}}
                """).andExpect(jsonPath("$.result.capabilities.prompts.listChanged").value(false));
            f.rpc(LIST).andExpect(jsonPath("$.result.prompts.length()").value(2))
                    .andExpect(jsonPath("$.result.prompts[0].arguments[0].required").value(true));
            f.rpc(get("read", "{\"q\":\"x\"}")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.messages[0].role").value("user"))
                    .andExpect(jsonPath("$.result.messages[0].content.text").value("read:x:admin"));
            f.rpc(get("read", "{}")).andExpect(jsonPath("$.error.code").value(-32602));
            f.rpc(get("missing", "{}")).andExpect(jsonPath("$.error.code").value(-32602));

            // @readonly 覆盖 prompt:*:get 和只读工具 echo，不覆盖写工具 note
            f.scope(List.of("@readonly"));
            f.rpc(LIST).andExpect(jsonPath("$.result.prompts.length()").value(1)).andExpect(jsonPath("$.result.prompts[0].name").value("read"));
            f.rpc(get("write", "{}")).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value(-32003));

            // 只有工具权限、没有 prompt 权限：看不到模板
            f.scope(List.of("echo", "note"));
            f.rpc(LIST).andExpect(jsonPath("$.result.prompts").isEmpty());
            f.rpc(get("read", "{\"q\":\"x\"}")).andExpect(status().isForbidden());

            f.scope(List.of("echo", "note", "prompt:read|write:get"));
            f.rpc(LIST).andExpect(jsonPath("$.result.prompts.length()").value(2));

            // 账号失去工具权限时模板随之不可见
            f.authorizer.denied.add("tool:note:invoke");
            f.rpc(LIST).andExpect(jsonPath("$.result.prompts.length()").value(1));
            f.rpc(get("write", "{}")).andExpect(status().isForbidden());
        }
    }
}
