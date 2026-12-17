package com.yulinlin.data.mcp.boot;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.AccountResolver;
import com.yulinlin.data.mcp.api.store.SettingStore;
import com.yulinlin.data.mcp.api.store.TokenStore;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.auth.McpAuthentication;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.auth.token.McpTokenService;
import com.yulinlin.data.mcp.auth.token.McpTokenService.Actor;
import com.yulinlin.data.mcp.auth.token.McpTokenService.IssueRequest;
import com.yulinlin.data.mcp.server.McpServer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 外部项目的最小接入：不引入 mcp-store-orm、security、starter(R)、Servlet，只提供内存版 TokenStore / SettingStore / AccountResolver，
 * 应用能启动并调用工具；缺少必需 Bean 时启动失败并给出说明。
 */
class McpMinimalSetupTest extends McpTestSupport {
    /** 可选模块的包：自动配置不能在方法签名里引用它们，否则类缺失时加载失败。 */
    static final List<String> OPTIONAL_PACKAGES = List.of("com.yulinlin.data.mcp.store", "com.yulinlin.data.security", "com.yulinlin.data.starter",
            "jakarta.servlet", "org.springframework.web");

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withClassLoader(new FilteredClassLoader("com.yulinlin.data.mcp.store", "com.yulinlin.data.security", "com.yulinlin.data.starter",
                    "jakarta.servlet", "org.springframework.web.servlet"))
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, ValidationAutoConfiguration.class, McpAutoConfiguration.class))
            .withPropertyValues("yulinlin.mcp.enabled=true", "yulinlin.mcp.application-id=demo");

    static ToolProvider echoTool() throws Exception {
        var echo = ToolDefinition.builder("echo").description("echo").readOnly(true).inputSchema(JSON.readTree("""
                {"type":"object","required":["n"],"properties":{"n":{"type":"integer"}},"additionalProperties":false}
                """)).handler((context, args) -> args).build();
        return () -> List.of(echo);
    }

    @Test void startsAndCallsToolsWithOnlyMemorySpis() throws Exception {
        var tool = echoTool();
        AccountResolver accounts = id -> new Account(id, id, Set.of(), Set.of("mcp:*"), null);
        runner.withBean(TokenStore.class, MemoryTokenStore::new)
                .withBean(SettingStore.class, MemorySettingStore::new)
                .withBean(AccountResolver.class, () -> accounts)
                .withBean(ToolProvider.class, () -> tool)
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(McpServer.class);
                    assertEquals(List.of(), optionalBeans(context), "不应装配可选模块的 Bean");

                    context.getBean(McpAuthentication.class).enable(true);
                    var issued = context.getBean(McpTokenService.class)
                            .issue(Actor.of(accounts.load("alice")), IssueRequest.of("cli"));
                    var server = context.getBean(McpServer.class);
                    var response = server.handle(request(issued.token()).body(
                            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"n\":7}}}"));
                    assertEquals(200, response.status(), () -> String.valueOf(response.body()));
                    JsonNode result = response.body().path("result");
                    assertFalse(result.path("isError").asBoolean(), result::toString);
                    assertEquals(7, result.path("structuredContent").path("data").path("n").asInt());
                });
    }

    @Test void missingRequiredStoreFailsStartupWithGuidance() {
        AccountResolver accounts = Account::of;
        runner.withBean(SettingStore.class, MemorySettingStore::new)
                .withBean(AccountResolver.class, () -> accounts)
                .run(context -> {
                    assertThat(context).hasFailed();
                    String messages = messages(context.getStartupFailure());
                    assertTrue(messages.contains(TokenStore.class.getName()), messages);
                    assertTrue(messages.contains("mcp-store-orm") && messages.contains("最小接入"), messages);
                });
    }

    @Test void missingAccountResolverFailsStartupWithGuidance() {
        runner.withBean(TokenStore.class, MemoryTokenStore::new)
                .withBean(SettingStore.class, MemorySettingStore::new)
                .run(context -> {
                    assertThat(context).hasFailed();
                    String messages = messages(context.getStartupFailure());
                    assertTrue(messages.contains(AccountResolver.class.getName()) && messages.contains("security"), messages);
                });
    }

    @Test void autoConfigurationSignaturesReferenceNoOptionalModule() {
        var offending = new ArrayList<String>();
        for (Method method : McpAutoConfiguration.class.getDeclaredMethods()) {
            var types = new ArrayList<Type>(List.of(method.getGenericParameterTypes()));
            types.add(method.getGenericReturnType());
            for (Type type : types)
                if (OPTIONAL_PACKAGES.stream().anyMatch(type.getTypeName()::contains)) offending.add(method.getName() + ": " + type.getTypeName());
        }
        for (var field : McpAutoConfiguration.class.getDeclaredFields())
            if (OPTIONAL_PACKAGES.stream().anyMatch(field.getGenericType().getTypeName()::contains)) offending.add(field.getName());
        assertEquals(List.of(), offending);
    }

    private static List<String> optionalBeans(ApplicationContext context) {
        var result = new ArrayList<String>();
        for (String name : context.getBeanDefinitionNames()) {
            Class<?> type = context.getType(name);
            if (type == null) continue;
            String typeName = type.getName();
            if (OPTIONAL_PACKAGES.stream().anyMatch(typeName::startsWith)
                    || typeName.startsWith("com.yulinlin.data.mcp.boot.web.") || typeName.startsWith("com.yulinlin.data.mcp.boot.security.SecurityContext"))
                result.add(name + "=" + typeName);
        }
        return result;
    }

    private static String messages(Throwable error) {
        var text = new StringBuilder();
        for (Throwable t = error; t != null; t = t.getCause()) text.append(t.getMessage()).append('\n');
        return text.toString();
    }
}
