package com.yulinlin.data.mcp.boot;

import com.fasterxml.jackson.annotation.*;
import tools.jackson.databind.*;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.*;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 移植自旧 mcp 模块 McpAnnotatedToolTest：经 McpAutoConfiguration 自动注册 @McpTool，再经 ToolInvoker 完整工具链调用。
 * 与旧行为的差异：参数错误不再抛 IllegalArgumentException，而是 isError + INVALID_ARGUMENT 结果；返回值按 JSON 比较。
 */
class McpAnnotatedToolTest extends StarterTestSupport {
    static class NoIdempotency implements IdempotencyStore {
        public IdempotencyRecord find(String key) { return null; }
        public boolean claim(IdempotencyRecord record) { return true; }
        public void complete(String key, String result) { }
        public boolean release(String key) { return false; }
        public long deleteExpired(long now) { return 0; }
    }
    static class NoTasks implements TaskStore {
        public void insert(TaskRecord task) { }
        public TaskRecord find(String id) { return null; }
        public boolean update(TaskRecord task, long expectedVersion) { return false; }
        public List<TaskRecord> list(String accountId, String state, int page, int size) { return List.of(); }
        public long deleteFinishedBefore(long cutoff, List<String> finishedStates) { return 0; }
    }

    ApplicationContextRunner runner(java.util.function.Supplier<?> supplier) {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(McpAutoConfiguration.class))
            .withPropertyValues("yulinlin.mcp.enabled=true", "yulinlin.mcp.application-id=test")
            .withBean(ObjectMapper.class, () -> JSON)
            .withBean(TokenStore.class, MemoryTokenStore::new)
            .withBean(SettingStore.class, MemorySettingStore::new).withBean(IdempotencyStore.class, NoIdempotency::new)
            .withBean(TaskStore.class, NoTasks::new)
            .withBean(McpAuthorizer.class, TestAuthorizer::new)
            .withBean(AccountResolver.class, () -> id -> com.yulinlin.data.mcp.boot.security.Accounts.of(new User(id)))
            .withBean("businessTools", Object.class, supplier::get);
    }

    static Subject subject() {
        return new Subject(new Credential("token", "credential", "c", "admin", null, Map.of("tenant", "t1"), 0), admin());
    }

    /** 经完整工具链调用；成功返回 data，失败返回 error 节点（带 isError 标记）。 */
    static JsonNode call(ApplicationContext c, String name, String arguments) throws Exception {
        var server = c.getBean(McpServer.class);
        var tool = server.tools().find(name).orElseThrow();
        var result = server.invoker().call(subject(), tool, JSON.readTree(arguments), "request");
        if (result.path("isError").asBoolean()) return result.path("structuredContent");
        return result.path("structuredContent").path("data");
    }

    static void assertInvalid(ApplicationContext c, String name, String arguments) throws Exception {
        var result = call(c, name, arguments);
        assertEquals("INVALID_ARGUMENT", result.path("error").path("code").asText(), () -> name + " " + arguments + " -> " + result);
    }

    public record Item(@NotBlank @Schema(description = "商品编号", example = "item-1") String id) { }
    public record Request(
        @NotBlank @JsonProperty("order_id") @Schema(description = "业务订单编号", example = "order-1") String id,
        @Valid @NotEmpty @Size(max = 3) @Schema(description = "订单商品") List<Item> items,
        @Min(1) @Max(10) @Schema(description = "最多返回条数", defaultValue = "2") Integer limit) { }
    public record Result(@Schema(description = "订单编号") String id, @Schema(description = "实际条数") int count) { }
    public record Page<T>(@Schema(description = "结果列表") List<T> items) { }

    public static class Tools {
        final AtomicInteger calls = new AtomicInteger();
        @McpTool(name = "orders", description = "查询订单", readOnly = true)
        public Page<Result> query(Request request) { calls.incrementAndGet(); return new Page<>(List.of(new Result(request.id(), request.limit() == null ? 2 : request.limit()))); }
        @McpTool(name = "ping", description = "读取服务状态", readOnly = true)
        public String ping() { return "ok"; }
        @McpTool(name = "nothing", description = "无返回值示例") public void nothing() { }
    }

    @Test void automaticallyRegistersDtosGenericsAnnotationsAndNoArgumentMethods() {
        var service = new Tools();
        runner(() -> service).run(c -> {
            assertThat(c).hasNotFailed();
            var registry = c.getBean(ToolRegistry.class);
            var orders = registry.find("orders").orElseThrow();
            JsonNode input = orders.inputSchema();
            assertEquals("业务订单编号", input.path("properties").path("order_id").path("description").asText());
            assertTrue(input.path("required").toString().contains("order_id"));
            assertEquals("order-1", input.path("properties").path("order_id").path("examples").get(0).asText());
            assertTrue(input.toString().contains("商品编号")); assertFalse(input.path("properties").has("id"));
            assertEquals(2, input.path("properties").path("limit").path("default").asInt());
            assertTrue(orders.outputSchema().toString().contains("订单编号"));
            assertTrue(orders.readOnly());
            assertFalse(registry.find("nothing").orElseThrow().readOnly());
            var value = call(c, "orders", "{\"order_id\":\"o\",\"items\":[{\"id\":\"i\"}]}");
            assertEquals(2, value.path("items").get(0).path("count").asInt());
            assertEquals("o", value.path("items").get(0).path("id").asText());
            assertEquals("ok", call(c, "ping", "{}").asText());
            assertTrue(call(c, "nothing", "{}").isNull());
            assertInvalid(c, "ping", "{\"extra\":1}");
            for (String bad : List.of("{\"order_id\":\"o\",\"items\":[]}", "{\"order_id\":\" \",\"items\":[{\"id\":\"i\"}]}",
                    "{\"order_id\":\"o\",\"items\":[{\"id\":\" \"}]}", "{\"order_id\":\"o\",\"items\":[{\"id\":\"i\"}],\"limit\":11}",
                    "{\"order_id\":\"o\",\"items\":[{\"id\":\"i\"}],\"extra\":1}"))
                assertInvalid(c, "orders", bad);
            // 字段路径指向具体位置
            var error = call(c, "orders", "{\"order_id\":\"o\",\"items\":[{\"id\":\" \"}]}").path("error");
            assertTrue(error.path("fields").toString().contains("items[0].id"), error::toString);
            // Bean Validation 的路径同样使用 JSON 字段名（@JsonProperty("order_id")），与 Schema 校验一致
            var blank = call(c, "orders", "{\"order_id\":\" \",\"items\":[{\"id\":\"i\"}]}").path("error");
            assertEquals("order_id", blank.path("fields").get(0).path("path").asText(), blank::toString);
            assertEquals(1, service.calls.get());
        });
    }

    public interface Contract { String execute(Item input); }
    public static class Proxied implements Contract {
        @McpTool(name = "proxied", description = "代理方法", readOnly = true)
        public String execute(Item input) { return input.id(); }
    }

    @Test void invokesJdkAndClassProxiesInsteadOfBypassingAdvice() {
        for (boolean classProxy : new boolean[]{false, true}) {
            var advice = new AtomicInteger(); var factory = new ProxyFactory(new Proxied()); factory.setProxyTargetClass(classProxy);
            factory.addAdvice((org.aopalliance.intercept.MethodInterceptor) invocation -> { advice.incrementAndGet(); return invocation.proceed(); });
            runner(factory::getProxy).run(c -> {
                assertThat(c).hasNotFailed(); int before = advice.get();
                assertEquals("id", call(c, "proxied", "{\"id\":\"id\"}").asText());
                assertEquals(before + 1, advice.get());
            });
        }
    }

    public static class ContextTools {
        @McpTool(name = "whoami", description = "读取调用方与令牌属性", readOnly = true)
        public String whoami(McpCallContext context, Item item) {
            return context.credentialId() + ":" + item.id() + ":" + (McpCallContext.current() == context) + ":" + context.attribute("tenant");
        }
        @McpTool(name = "context_only", description = "只要上下文", readOnly = true)
        public String contextOnly(McpCallContext context) { return context.accountId(); }
    }
    public static class TwoContexts {
        @McpTool(name = "two", description = "两个上下文参数") public String result(McpCallContext a, McpCallContext b) { return ""; }
    }

    @Test void callContextCanBeInjectedNextToTheRequestDto() {
        runner(ContextTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            assertEquals("credential:i:true:t1", call(c, "whoami", "{\"id\":\"i\"}").asText());
            assertEquals("admin", call(c, "context_only", "{}").asText());
            var registry = c.getBean(ToolRegistry.class);
            assertFalse(registry.all().stream().map(t -> t.descriptor().toString()).anyMatch(s -> s.contains("McpCallContext")));
            assertNull(McpCallContext.current());
        });
        runner(TwoContexts::new).run(c -> assertThat(c).hasFailed());
    }

    public static class Duplicate {
        @McpTool(name = "same", description = "a") public String first() { return "a"; }
        @McpTool(name = "same", description = "b") public String second() { return "b"; }
    }
    public static class Dynamic {
        @McpTool(name = "dynamic", description = "不能推断") public Object result() { return null; }
    }
    public static class ManyArgs {
        @McpTool(name = "many", description = "参数过多") public String result(Item one, Item two) { return ""; }
    }

    @Test void invalidContractsAndDuplicateNamesFailStartup() {
        runner(Duplicate::new).run(c -> assertThat(c).hasFailed());
        runner(Dynamic::new).run(c -> assertThat(c).hasFailed());
        runner(ManyArgs::new).run(c -> assertThat(c).hasFailed());
        runner(Dynamic::new).withPropertyValues("yulinlin.mcp.enabled=false")
            .run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(ToolRegistry.class));
    }

    public static class Base<T> {
        @McpTool(name = "inherited", description = "继承的泛型方法", readOnly = true) public T echo(T request) { return request; }
    }
    public static class Inherited extends Base<Item> { }
    public static class Mutable {
        private String value;
        @NotBlank @Schema(description = "通过 setter 绑定的属性") public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
    }
    public static class MutableTools {
        @McpTool(name = "mutable", description = "普通 JavaBean", readOnly = true) public Mutable echo(Mutable request) { return request; }
    }

    @Test void inheritedGenericMethodsAndMutableBeansUseResolvedPropertyTypes() {
        runner(Inherited::new).run(c -> {
            assertThat(c).hasNotFailed();
            assertEquals("i", call(c, "inherited", "{\"id\":\"i\"}").path("id").asText());
        });
        runner(MutableTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            assertEquals("v", call(c, "mutable", "{\"value\":\"v\"}").path("value").asText());
            assertInvalid(c, "mutable", "{\"value\":\" \"}");
        });
    }

    public static class Node {
        @Schema(description = "节点名称") public String name;
        @Valid @Schema(description = "子节点") public List<Node> children;
        @JsonIgnore public String secret;
    }
    public static class Recursive {
        @McpTool(name = "tree", description = "树结构", readOnly = true) public Node tree(Node node) { return node; }
    }
    public record Dictionary(@Valid @NotEmpty Map<String, Item> entries) { }
    public static class DictionaryTools {
        @McpTool(name = "dictionary", description = "明确值类型的映射", readOnly = true)
        public Map<String, Item> query(Dictionary request) { return request.entries(); }
    }

    @Test void typedMapsDescribeAndValidateDynamicValues() {
        runner(DictionaryTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            assertEquals("i", call(c, "dictionary", "{\"entries\":{\"key\":{\"id\":\"i\"}}}").path("key").path("id").asText());
            assertInvalid(c, "dictionary", "{\"entries\":{}}");
            assertInvalid(c, "dictionary", "{\"entries\":{\"key\":{\"id\":\" \"}}}");
            var nested = call(c, "dictionary", "{\"entries\":{\"key\":{\"id\":\" \"}}}").path("error");
            assertEquals("entries.key.id", nested.path("fields").get(0).path("path").asText(), nested::toString);
        });
    }

    @Test void recursiveDtosUseLocalReferencesAndIgnoredFieldsStayHidden() {
        runner(Recursive::new).run(c -> {
            assertThat(c).hasNotFailed();
            var data = call(c, "tree", "{\"name\":\"root\",\"children\":[{\"name\":\"child\"}]}");
            assertEquals("child", data.path("children").get(0).path("name").asText(), data::toString);
            var tool = c.getBean(ToolRegistry.class).find("tree").orElseThrow();
            assertFalse(tool.descriptor().toString().contains("secret"));
            // 与旧实现兼容：引用类型的数组元素允许 null，输入、输出两个方向都能通过校验
            var withNull = call(c, "tree", "{\"name\":\"root\",\"children\":[null]}");
            assertTrue(withNull.path("children").get(0).isNull(), withNull::toString);
        });
    }

    /** swagger-annotations 2.2.47 起 defaultValue 的缺省值是 "##default"，不能被当成默认值。 */
    public record Plain(@NotBlank @Schema(description = "没有默认值") String name,
                        @Schema(description = "数字默认值", defaultValue = "5", allowableValues = {"5", "10"}) Integer size,
                        @Schema(description = "状态", allowableValues = {"open", "closed"}) String state) { }
    public static class PlainTools {
        @McpTool(name = "plain", description = "普通参数", readOnly = true) public String plain(Plain request) { return request.name(); }
    }

    @Test void schemaDefaultSentinelIsIgnoredAndLiteralsFollowFieldTypes() {
        runner(PlainTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            var input = c.getBean(ToolRegistry.class).find("plain").orElseThrow().inputSchema();
            var properties = input.path("properties");
            assertFalse(input.toString().contains("##default"), input::toString);
            assertFalse(properties.path("name").has("default"), input::toString);
            assertTrue(properties.path("size").path("default").isIntegralNumber(), input::toString);
            assertTrue(properties.path("size").toString().contains("10"), input::toString);
            assertEquals("open", properties.path("state").path("enum").get(0).asString(), input::toString);
            assertFalse(input.path("additionalProperties").asBoolean(true), input::toString);
            assertEquals("n", call(c, "plain", "{\"name\":\"n\",\"size\":10}").asString());
            assertEquals("n", call(c, "plain", "{\"name\":\"n\",\"size\":null,\"state\":null}").asString());
            assertInvalid(c, "plain", "{\"name\":\"n\",\"size\":7}");
            assertInvalid(c, "plain", "{\"name\":\"n\",\"state\":\"x\"}");
        });
    }

    /** 手写 Schema：动态类型也能注册；返回值 Schema 由框架包装成 {data, warning}。 */
    public static class HandwrittenTools {
        @McpTool(name = "raw", description = "手写参数与返回值 Schema", readOnly = true,
                inputSchema = "{\"type\":\"object\",\"properties\":{\"q\":{\"type\":\"string\",\"description\":\"查询词\"}},\"required\":[\"q\"],\"additionalProperties\":false}",
                outputSchema = "classpath:mcp/raw-output.json")
        public Object raw(JsonNode arguments) { return Map.of("echo", arguments.path("q").asString()); }
    }

    @Test void handwrittenSchemasReplaceGeneratedOnes() {
        runner(HandwrittenTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            var tool = c.getBean(ToolRegistry.class).find("raw").orElseThrow();
            assertEquals("查询词", tool.inputSchema().path("properties").path("q").path("description").asString());
            var data = tool.outputSchema().path("properties").path("data");
            assertTrue(data.toString().contains("#/$defs/Echo"), tool.outputSchema()::toString);
            assertTrue(tool.outputSchema().path("$defs").has("Echo"), tool.outputSchema()::toString);
            assertEquals("hi", call(c, "raw", "{\"q\":\"hi\"}").path("echo").asString());
            assertInvalid(c, "raw", "{}");
        });
    }

    public static class BadHandwritten {
        @McpTool(name = "bad", description = "根不是 object", inputSchema = "{\"type\":\"string\"}") public String bad(JsonNode a) { return ""; }
    }

    /** SchemaCustomizer：既能调整生成器（为动态类型提供定义），也能按工具改写结果。 */
    public static class CustomizedTools {
        @McpTool(name = "customized", description = "自定义", readOnly = true) public JsonNode customized(Item item) { return JSON.createObjectNode(); }
    }

    @Test void schemaCustomizersAdjustGenerationAndResults() {
        runner(BadHandwritten::new).run(c -> assertThat(c).hasFailed());
        runner(CustomizedTools::new).run(c -> assertThat(c).hasFailed());
        com.yulinlin.data.mcp.server.schema.SchemaCustomizer customizer = new com.yulinlin.data.mcp.server.schema.SchemaCustomizer() {
            @Override public void configure(com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder builder) {
                builder.forTypesInGeneral().withCustomDefinitionProvider((type, context) -> JsonNode.class.isAssignableFrom(type.getErasedType())
                        ? new com.github.victools.jsonschema.generator.CustomDefinition(JSON.createObjectNode().put("type", "object")) : null);
            }
            @Override public void customize(String tool, Direction direction, tools.jackson.databind.node.ObjectNode schema) {
                if (direction == Direction.INPUT) schema.put("description", tool + " 参数");
            }
        };
        runner(CustomizedTools::new).withBean(com.yulinlin.data.mcp.server.schema.SchemaCustomizer.class, () -> customizer).run(c -> {
            assertThat(c).hasNotFailed();
            var tool = c.getBean(ToolRegistry.class).find("customized").orElseThrow();
            assertEquals("customized 参数", tool.inputSchema().path("description").asString());
            assertTrue(call(c, "customized", "{\"id\":\"i\"}").isObject());
        });
    }

    public static class PermissionTools {
        @McpTool(name = "order_cancel", description = "取消订单")
        @com.yulinlin.data.mcp.api.annotation.McpPermission("data:orders:write")
        @com.yulinlin.data.mcp.api.annotation.McpPermission("order:{/id}:cancel")
        @com.yulinlin.data.mcp.api.annotation.McpAudit(fields = "/id")
        public String cancel(Item item) { return "cancelled " + item.id(); }
    }

    @Test void declaredPermissionsAreCheckedPerArgumentAndDeniedAsToolError() {
        runner(PermissionTools::new).run(c -> {
            assertThat(c).hasNotFailed();
            var authorizer = (TestAuthorizer) c.getBean(McpAuthorizer.class);
            assertEquals("cancelled a", call(c, "order_cancel", "{\"id\":\"a\"}").asText());
            authorizer.denied.add("order:b:cancel");
            assertEquals("PERMISSION_DENIED", call(c, "order_cancel", "{\"id\":\"b\"}").path("error").path("code").asText());
            assertEquals("cancelled a", call(c, "order_cancel", "{\"id\":\"a\"}").asText());
            var tool = c.getBean(ToolRegistry.class).find("order_cancel").orElseThrow();
            assertEquals(List.of(Permission.tool("order_cancel"), Permission.of("data", "orders", "write"), Permission.of("order", "a", "cancel")),
                    tool.permissions(JSON.readTree("{\"id\":\"a\"}")));
            assertEquals(Map.of("id", "a"), tool.auditFields(JSON.readTree("{\"id\":\"a\"}")));
        });
    }
}
