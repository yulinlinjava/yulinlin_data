# MCP 业务工具

[文档首页](../README.md) / [MCP](README.md)

外部 AI 只能看到 `tools/list` 返回的工具定义：名称、说明、`inputSchema`、`outputSchema`、`annotations`。它读不到项目文档、Java 注释或 Swagger 页面，所以**工具和字段的说明必须写进注解或 Schema 里**。

推荐用 `@McpTool` 注册工具。动态结构或特殊序列化的场景，在 `@McpTool` 上[手写 Schema](#手写-schema) 即可；需要完全自己控制工具定义时才用[显式注册](#显式注册)。

## 用注解注册

给 Spring 单例 Bean 的 public 方法加 `@McpTool`，用 Java DTO 定义参数和返回值，用 `@Schema` 写字段说明：

```java
import com.yulinlin.data.mcp.api.annotation.McpAudit;
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.security.auth.SecurityContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Component;

@Component
public class OrderTools {
    private final OrderService orders;

    public OrderTools(OrderService orders) {
        this.orders = orders;
    }

    @McpTool(name = "order_query", description = "按编号查询当前用户有权查看的订单", readOnly = true)
    @McpAudit(fields = "/id")
    public OrderResult query(OrderRequest request) {
        // 工具权限不代替数据权限，这里仍要按当前用户过滤
        return orders.findVisible(SecurityContext.getUserId(), request.id());
    }

    @Schema(description = "订单查询参数")
    public record OrderRequest(
        @NotBlank
        @Schema(description = "业务订单编号，不是数据库内部行号", example = "order-123")
        String id
    ) {}

    @Schema(description = "订单查询结果")
    public record OrderResult(
        @Schema(description = "业务订单编号") String id,
        @Schema(description = "pending 待支付；paid 已支付；closed 已关闭",
                allowableValues = {"pending", "paid", "closed"}) String status
    ) {}
}
```

要点：

- AI 传的参数就是 DTO 本身，例如 `{"id":"order-123"}`，不会再包一层 `request`。
- 返回值会自动放进 `structuredContent.data`。**不要**再返回 `R<OrderResult>`。
- 工具在令牌**所属账号**的身份下执行（引入 security 时绑定到 `SecurityContext`），`SecurityContext.getUserId()` 返回的就是这个账号。调用结束或抛异常后身份会恢复，不会创建网页会话，也不会传给子线程。
- 调用经过 Spring 代理，所以事务、AOP 拦截器照常生效。

### 注解

| 注解 | 说明 |
| --- | --- |
| `@McpTool` | `name`：工具名，1–128 位字母、数字或 `_.-`，全局唯一，重复会导致启动失败；建议用 `业务.动作` 或 `业务_动作` 风格，方便令牌按前缀授权（如 `order.*`）。`description`：必填，写清楚做什么、什么时候用、会不会修改数据、结果里的 id 接下来传给哪个工具。`title`：可选展示名。`readOnly`（默认 false）、`destructive`（默认 true，只读工具忽略）、`idempotent`、`openWorld`：映射到协议的 annotations；`readOnly=true` 的工具审计异步写入，可以被令牌范围 `@readonly` 覆盖。`inputSchema` / `outputSchema`：可选，手写的参数 / 返回值 Schema（JSON 文本或 `classpath:` 资源），留空时自动生成，见[手写 Schema](#手写-schema) |
| `@McpPermission` | 除 `tool:<name>:invoke` 外还需要的权限，可重复。id 里可以用 `{JSON Pointer}` 引用参数，例如 `@McpPermission("order:{/shopId}:write")`；引用的参数缺失或不是标量时返回 INVALID_ARGUMENT |
| `@McpAudit` | 写进审计 target 的参数字段（JSON Pointer，例如 `/id`）。只列可以公开展示的标识，不要记录命令原文、文件内容、令牌。未声明时审计不记录任何参数 |

`@McpPermission` 声明的权限和工具权限一样：令牌 scope 必须覆盖、账号必须拥有（RBAC 权限码 `mcp:order:shop-1:write`、`mcp:order:*:write`）。

### 方法签名

方法最多接收两个参数：

- **一个请求 DTO**（可选）：参数 Schema 由它生成。
- **一个 `McpCallContext`**（可选）：框架会自动注入，不会出现在参数 Schema 里。

```java
@McpTool(name = "file.list", description = "列出目录下的文件", readOnly = true)
public List<FileItem> list(ListRequest request, McpCallContext context) {
    String root = context.attribute("file.root");   // 令牌上的业务属性
    if (root == null) throw McpToolException.permissionDenied("该令牌未授权任何目录");
    return files.list(root, request.path());
}
```

无参方法、只有 `McpCallContext` 的方法，以及返回 `void` 的方法都支持。

### `McpCallContext`

`com.yulinlin.data.mcp.api.McpCallContext`：

| 方法 | 说明 |
| --- | --- |
| `subject()` | 调用方：凭证（`Credential`：type、id、name、accountId、scope、attributes、rateLimit）+ 账号权限快照（`Account`） |
| `credentialId()` / `accountId()` / `account()` | 令牌 id（或其他认证方式的凭证 id）、所属账号 |
| `attribute(key)` / `attributes()` | 令牌上的业务属性，由管理员签发时设置，框架只透传不解释 |
| `applicationId()` / `instanceId()` | 当前应用和实例 |
| `requestId()` | 本次请求的追踪 id（与写工具的幂等 `requestId` 参数无关） |
| `tool()` / `readOnly()` | 当前工具名、是否只读 |
| `McpCallContext.current()` | 静态方法，在工具调用链里的任意位置获取当前上下文；不在工具调用中时返回 null |

`attributes` 适合做数据范围限制，例如租户、目录、项目，用法见[业务属性](tokens.md#业务属性attributes)。约定一个键名，在工具中读取并校验即可。缺少属性时应当拒绝，而不是放开全部数据。

## 自动生成 Schema 的规则

Schema 由 [victools jsonschema-generator](https://github.com/victools/jsonschema-generator) 生成（JSON Schema 2020-12），框架在它的 Jackson、Jakarta Validation、Swagger 模块之上补了几条规则（见下）。需要改动时有三条路，按影响范围从小到大：在 `@McpTool` 上[手写 Schema](#手写-schema)、注册 [`SchemaCustomizer`](#schemacustomizer)、[显式注册](#显式注册)整个工具。

| 来源 | 自动处理 |
| --- | --- |
| 普通 JavaBean / record | 按 Jackson 可读写属性生成字段，支持 getter/setter 和 record |
| 嵌套、递归 DTO，`List<Item>`、`Page<Item>`，`Map<String, 明确类型>` | 保留具体泛型，生成嵌套结构或本地 `$defs` / `$ref`；也支持已绑定类型的泛型父类方法 |
| `@JsonProperty`、`@JsonIgnore` | 沿用 JSON 字段名和忽略规则；命名策略跟随应用的 ObjectMapper |
| 枚举、`Optional`、`UUID`、日期时间 | 枚举生成 enum（遵循 `@JsonValue` / `@JsonProperty`）；`Optional` 按内部类型；UUID、日期时间按字符串 |
| `@Schema` | description、title、example/examples、defaultValue、allowableValues、required/requiredMode、nullable、数值范围、字符串长度、pattern、format、deprecated |
| Bean Validation | 请求 DTO 自动校验，不需要 `@Validated`；嵌套对象需要 `@Valid`，集合元素写在类型参数上（`List<@Valid Item>`，Hibernate Validator 9 已不推荐写在集合本身）。校验失败返回 INVALID_ARGUMENT，`fields` 里是字段路径 |

- `@NotNull`、`@NotBlank`、`@NotEmpty` 会生成必填。`@Size`、`@Min`、`@Max`、`@DecimalMin`、`@DecimalMax` 等会转换成 Schema 约束。只使用 Default 校验组。
- 引用类型字段和引用类型的数组 / 集合元素默认允许 null，基本类型不允许 null。
- `@Schema(defaultValue=...)` 只是说明，不会自动填值，默认行为要在代码里实现。swagger-annotations 2.2.47 起没写 defaultValue 时注解返回 `"##default"`，框架会忽略它。
- `defaultValue`、`allowableValues`、`example(s)` 按字段类型写成 JSON 值：数字字段写数字，String / 枚举等写字符串，集合和 DTO 字段要写 JSON 文本。
- 字段的业务含义必须自己写 `description`，框架不会猜。

以下类型无法自动准确描述，遇到会启动失败，不会静默发布任意结构：

动态 `Object`、`JsonNode`、非 String 键的 Map、原始集合、未绑定泛型、抽象或多态 DTO、自定义序列化（`@JsonSerialize` / `@JsonDeserialize` / 改变形状的 `@JsonFormat`）、`byte[]`。

这时改为手写 Schema，或用 `SchemaCustomizer` 给这个类型提供定义。

### 手写 Schema

在 `@McpTool` 上写 `inputSchema` / `outputSchema`，该方向不再自动生成，也不经过 `SchemaCustomizer`。值可以直接写 JSON，也可以写 `classpath:` 开头的资源路径：

```java
@McpTool(name = "report_query", description = "按条件查询报表", readOnly = true,
        inputSchema = "classpath:mcp/report-query-input.json",
        outputSchema = "classpath:mcp/report-query-output.json")
public Map<String, Object> query(JsonNode arguments) { ... }
```

- `inputSchema` 的根必须是 `"type": "object"`。手写了参数 Schema 时，方法参数可以是 `JsonNode`、`Map` 或 `Object`。
- `outputSchema` 只描述返回值本身，框架会包装成 `{"data": ..., "warning": ...}`。返回值 Schema 根上的 `$defs` 会提到外层，引用要写成 `#/$defs/...`，不能用 `#`。
- 两个方向互不影响，可以只手写其中一个。参数仍然先按 Schema 校验，再经 Jackson 绑定和 Bean Validation。

### SchemaCustomizer

注册 `com.yulinlin.data.mcp.server.schema.SchemaCustomizer` Bean，可以调整所有自动生成的 Schema。多个时按 `@Order` 执行。

```java
@Bean
SchemaCustomizer moneySchema() {
    return new SchemaCustomizer() {
        // 生成器创建时调用一次：追加 victools 模块、给某个类型提供固定定义等
        @Override public void configure(SchemaGeneratorConfigBuilder builder) {
            builder.forTypesInGeneral().withCustomDefinitionProvider((type, context) ->
                    type.getErasedType() == Money.class
                            ? new CustomDefinition(context.getGeneratorConfig().createObjectNode()
                                    .put("type", "string").put("description", "金额，单位元，两位小数"))
                            : null);
        }
        // 每个工具的 Schema 生成后调用；OUTPUT 方向拿到的是返回值本身的 Schema（包装前）
        @Override public void customize(String tool, Direction direction, ObjectNode schema) {
            if ("order_query".equals(tool) && direction == Direction.INPUT)
                schema.withObject("/properties/status").put("description", "pending 待支付；paid 已支付");
        }
    };
}
```

`configure` 里注册的类型定义优先于框架的兜底检查，所以也可以用它让 `JsonNode`、`Object` 这类类型通过生成。

### 发现范围

- 只扫描 Spring **单例** Bean，不扫描 prototype、request、session 作用域的 Bean。
- 不会自动暴露 Controller 或 Service 的所有方法，只注册加了 `@McpTool` 的方法。
- 使用 JDK 动态代理的 Bean，工具方法必须声明在接口上，否则启动时会报错提示。

## 写好说明

AI 完全依靠 Schema 理解工具，说明写得越清楚，调用越准确：

- **工具说明**：做什么、何时用、是否修改数据、后续要调用哪个工具。
- **输入字段**：含义、单位、范围、是否必填、省略时的默认行为、示例。
- **输出字段**：含义、类型、单位，null 或缺省代表什么。
- **枚举和关联**：每个状态值的含义；返回的 id 应该传给哪个工具。

## 显式注册

只想替换 Schema 时用上面的[手写 Schema](#手写-schema)即可。需要完全自己控制工具定义时（参数绑定、权限、审计字段都自己写），注册 `ToolProvider` Bean，用 `ToolDefinition.builder` 构造。同名工具与 `@McpTool` 冲突时启动报错。

```java
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;

@Bean
ToolProvider orderTools(ObjectMapper json, OrderService orders) throws Exception {
    var input = json.readTree("""
        {
          "type": "object",
          "description": "订单查询参数。",
          "properties": {
            "shopId": {"type": "string", "description": "店铺编号。"},
            "id": {"type": "string", "description": "业务订单编号。", "minLength": 1, "maxLength": 64}
          },
          "required": ["shopId", "id"],
          "additionalProperties": false
        }
        """);
    var output = json.readTree("""
        {
          "type": "object",
          "properties": {
            "data": {
              "type": "object",
              "properties": {
                "id": {"type": "string", "description": "业务订单编号。"},
                "status": {"type": "string", "enum": ["pending", "paid", "closed"]}
              },
              "required": ["id", "status"]
            },
            "warning": {"type": "string", "description": "可选完成警告；操作可能已成功，不要自动重试。"}
          },
          "required": ["data"]
        }
        """);
    var tool = ToolDefinition.builder("order_query")
        .description("按订单编号查询当前用户可以访问的订单")
        .readOnly(true)
        .inputSchema(input)
        .outputSchema(output)
        // 除 tool:order_query:invoke 外，按参数追加的权限
        .permissions(args -> List.of(Permission.of("shop", args.path("shopId").asString(), "read")))
        .auditFields(args -> Map.of("orderId", args.path("id").asString()))
        // 默认的参数绑定：input 就是参数 JsonNode
        .handler((context, input1) -> {
            JsonNode args = (JsonNode) input1;
            return orders.findVisible(context.accountId(), args.get("id").asString());
        })
        .build();
    return () -> List.of(tool);
}
```

- 参数按 JSON Schema Draft 2020-12 校验，支持嵌套、数组、`$defs` / 本地 `$ref`、组合条件，不加载远程 Schema。是否拒绝未知字段由 `additionalProperties` 决定。
- `permissions(args)` 在参数通过 Schema 校验后、执行前逐条校验；参数无法确定权限时抛 `IllegalArgumentException`，返回 INVALID_ARGUMENT。
- `outputSchema` 描述的是**完整的** `{"data": ..., "warning": ...}` 对象，不只是 data 部分。输出校验发生在业务执行之后，校验失败时只读工具返回 UNAVAILABLE、写工具返回 OUTCOME_UNKNOWN，不代表业务已回滚。不传 outputSchema 时不校验输出，但 AI 就无法知道返回字段的含义。
- 可以覆盖 `instructions(Set<String> visibleTools)`，给连接时的 [instructions](configuration.md#服务说明instructions) 补充一段使用说明。参数是当前令牌能看到的工具名；本 Provider 的工具一个都不可见时返回 null，避免 AI 读到讲自己用不了的工具的说明。`mcp-tools-data`、`mcp-tools-ops` 就是这样提供各自说明的。
- 资源（`resources/list`、`resources/read`）用 `ResourceProvider` 注册，读取权限由 `permissions(uri)` 声明（默认 `resource:<uri>:read`），例如数据工具的表结构资源用 `data:{group}:read`。

## 调用结果与错误

| 情况 | 返回 |
| --- | --- |
| 成功 | `result.structuredContent.data` 为返回值，`result.content` 同时给出 JSON 文本；审计完成状态保存失败时附带 `warning` |
| 未知工具、缺少工具名 | JSON-RPC error `-32602` |
| 没有工具基础权限（`tool:<name>:invoke`） | HTTP 403，error `-32003` |
| 参数不符合 Schema、按参数追加的权限不满足、业务错误 | `result.isError: true`，`structuredContent.error` 见下 |

工具层错误的格式：

```json
{"isError": true, "structuredContent": {"error": {
  "code": "INVALID_ARGUMENT",
  "message": "参数不符合 inputSchema",
  "fields": [{"path": "statements[1].sql", "reason": "只允许 INSERT / UPDATE / DELETE / MERGE 和查询"}],
  "retryable": false,
  "hint": "按 inputSchema 修正 fields 中列出的参数后再调用"}}}
```

| code | 含义 | 抛出方式 |
| --- | --- | --- |
| `INVALID_ARGUMENT` | 参数不合法，`fields` 给出字段路径 | `McpToolException.invalidArgument(path, reason)`；`IllegalArgumentException` 也会映射到它（不带字段） |
| `PERMISSION_DENIED` | scope 不覆盖或账号没有按参数追加的权限，或业务拒绝 | `McpToolException.permissionDenied(msg)` |
| `NOT_FOUND` | 对象不存在 | `McpToolException.notFound(msg)` |
| `CONFLICT` | 状态冲突、requestId 已用于不同参数、预期影响行数不符（已回滚） | `McpToolException.conflict(msg)` |
| `RATE_LIMITED` | 并发或频率超限，带 `retryAfterMs` | `McpToolException.rateLimited(msg, ms)` |
| `UNAVAILABLE` | 操作没有执行，可以稍后重试（例如审计 begin 失败） | `McpToolException.unavailable(msg)` |
| `OUTCOME_UNKNOWN` | 操作可能已经执行，先查询确认，不要自动重试 | `McpToolException.outcomeUnknown(msg)` |

其他未预期的异常：写工具返回 OUTCOME_UNKNOWN，只读工具返回 UNAVAILABLE，消息不包含异常原文（堆栈写服务端日志）。给 AI 看的错误信息应该说明原因和下一步怎么做，不要包含内部堆栈或敏感数据。
