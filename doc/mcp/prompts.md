# MCP 提示词模板

[文档首页](../README.md) / [MCP](README.md)

提示词模板（MCP prompts）是服务端提供的预设提示词。客户端会把它们列成菜单（例如在 Claude 里输入 `/`），用户选一个、填几个参数，客户端就把生成的提示词发给 AI。适合把业务专家的操作步骤固化下来，例如“排查订单异常：先查订单、再查支付流水、最后给出结论”。

和工具的区别：工具由 AI 自己决定何时调用；模板由用户主动选择，用来引导 AI 按固定步骤使用工具。

## 用注解注册

给 Spring Bean 的方法加 `@McpPrompt`，starter 会自动注册（与 `@McpTool` 使用同一个扫描器）：

```java
import com.yulinlin.data.mcp.api.annotation.McpPrompt;
import com.yulinlin.data.mcp.api.annotation.McpPromptArgument;

@Component
public class OrderPrompts {
    @McpPrompt(name = "order.diagnose", title = "排查订单异常", description = "按固定步骤排查一个订单的异常",
               tools = {"order_query", "data.query"})
    public String diagnose(@McpPromptArgument(description = "订单号") String orderId,
                           @McpPromptArgument(description = "看到的现象", required = false) String symptom) {
        return """
            请排查订单 %s 的异常%s。
            1. 用 order_query 查订单当前状态；
            2. 用 data.query 查该订单的支付流水和退款记录；
            3. 对比后给出结论和依据，任何修改都先征得我同意。
            """.formatted(orderId, symptom == null ? "" : "（现象：" + symptom + "）");
    }
}
```

| `@McpPrompt` 属性 | 说明 |
| --- | --- |
| `name` | 模板名，1–128 位字母、数字或 `_.-`，全局唯一 |
| `description` | 必填，显示在客户端菜单里 |
| `title` | 可选的展示名称 |
| `tools` | 模板引导 AI 使用的工具。调用方必须**能调用其中每个工具**，模板才会出现在列表里；工具没有注册（例如没开启对应模块）时模板也不可见 |

方法签名：

| 参数 | 说明 |
| --- | --- |
| `String` 参数（任意个） | 每个是一个模板参数，名称取 `@McpPromptArgument(name)` 或 Java 参数名（框架默认用 `-parameters` 编译） |
| 一个 record | 每个 `String` 组件是一个模板参数，组件上同样可以加 `@McpPromptArgument` |
| `McpCallContext` | 可选，调用方的账号、凭证和 `attributes` |

模板参数都是字符串（MCP 协议规定）。没有 `@McpPromptArgument` 的参数默认必填；空白字符串视为未传。缺少必填参数或传了未声明的参数时，客户端收到 JSON-RPC `-32602`。

返回值可以是 `String`（一条 user 消息）、`PromptMessage`、`List<PromptMessage>`（例如 user + assistant 的示例对话）或 `PromptResult`。签名不合法、模板重名时启动失败。

## 实现 `PromptProvider`

模板需要动态生成（例如按租户读取配置）时，实现 `PromptProvider` Bean：

```java
@Component
public class TenantPrompts implements PromptProvider {
    public List<PromptDescriptor> list(Subject subject) {
        return List.of(new PromptDescriptor("tenant.weekly", "租户周报", "生成本租户的周报", List.of()));
    }
    public boolean handles(String name) { return name.equals("tenant.weekly"); }
    public List<String> requiredTools(String name) { return List.of("data.query"); }
    public PromptResult get(Subject subject, String name, Map<String, String> arguments) {
        String tenant = subject.credential().attributes().get("tenant");
        return new PromptResult(null, List.of(PromptMessage.user("请按以下口径生成租户 " + tenant + " 的周报……")));
    }
}
```

`PromptProvider` 是稳定的扩展点。自己的实现可以继承 `mcp-api` test-jar 里的 `PromptProviderContract` 跑契约测试，见[扩展点](extension.md#契约测试)。

## 权限

调用方要看到并获取一个模板，需要同时满足：

1. `prompt:<模板名>:get` 被令牌 scope 覆盖，并且账号拥有（RBAC 权限码 `mcp:prompt:<模板名>:get`，支持 `*` 和 `|`，例如 `mcp:prompt:data.*:get`）；
2. 模板要求的每个工具（`tools` / `requiredTools`）都已注册，并且调用方能调用（`tool:<工具名>:invoke`，同样要 scope 覆盖且账号拥有）。

- 令牌 scope 为 `*` 时不收窄；`@readonly` 覆盖所有 `prompt:*:get`，但不覆盖写工具，所以引导写工具的模板（如 `data.safe_modify`）对 `@readonly` 令牌不可见。
- 只写工具名的 scope（例如 `["data.query"]`）不包含任何模板，需要另外写上 `prompt:...:get`。
- 模板本身不执行任何操作，AI 按模板调用工具时，每次调用仍按工具和数据权限单独授权。

## 内置模板

| 模板 | 模块 | 要求的工具 | 参数 | 内容 |
| --- | --- | --- | --- | --- |
| `data.safe_modify` | `mcp-tools-data`（配置了 `write-groups`） | `data.schema`、`data.query`、`data.execute` | `group`、`change` | 确认表结构 → 查出并抽样受影响数据 → `dryRun=true` 预演 → 告知影响行数并等待确认 → 带 `expectAffectedRows` 正式执行 → 失败或结果未知时先核对，不自动重试 |
| `data.analyze_table` | `mcp-tools-data` | `data.schema`、`data.query` | `group`、`table`、`question`（可选） | 确认字段含义 → 用聚合查询计算 → 数据量大时用 `data.analyze` → 结论附依据 |
| `ops.diagnose_load` | `mcp-tools-ops`（打开 `process.enabled`） | `server_info`、`process_list` | `symptom`（可选） | 只读收集 CPU、内存、磁盘和进程信息，可以用只读命令确认；任何变更只作为建议，等用户同意 |

内置模板由 `DataPrompts`、`OpsPrompts` Bean 提供，都带 `@ConditionalOnMissingBean`，可以注册同类型 Bean 替换。工具说明里仍保留关键安全规则（例如 `data.execute` 必须先预演），模板只是把完整步骤写清楚。

## 协议

- 只有存在模板（`PromptProvider` Bean 或 `@McpPrompt` 方法）时，`initialize` / `server/discover` 才声明 `prompts` 能力，`prompts/list`、`prompts/get` 才可用；否则返回 `-32601`。
- `prompts/list` 不分页，只返回调用方可见的模板，包含 `name`、`title`、`description`、`arguments[{name, description, required}]`。
- `prompts/get` 的 `arguments` 必须是字符串值的对象。看不到的模板返回 HTTP 403 / `-32003`，不存在的模板或参数错误返回 `-32602`。
- 新版协议（2026-07-28）请求头 `Mcp-Name` 必须与 `params.name` 一致，见[客户端协议](configuration.md#客户端协议)。
