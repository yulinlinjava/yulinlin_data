# MCP 快速接入

[文档首页](../README.md) / [MCP](README.md)

业务项目引入 MCP、做一些配置，外部 AI 就能通过 MCP 调用这个应用。先选场景：

| 想让 AI 做什么 | 引入 | 读完本页后再读 |
| --- | --- | --- |
| 调用业务方法（查订单、改状态等） | `mcp-spring-boot-starter` | [业务工具](tools.md) |
| 运维这台服务器：执行命令和 sh 脚本、看进程、看服务器信息 | + `mcp-tools-ops` | [AI 运维](ops.md) |
| 读取项目数据（JDBC / ES）、修改数据 | + `mcp-tools-data` | [数据工具](data.md) |
| 在服务端做大数据量、跨表跨库的分析 | + `mcp-tools-data` + `mcp-tools-script` | [数据工具](data.md#data-analyze) |

几类能力可以同时引入。starter 本身不带任何工具，工具都来自你写的 `@McpTool` 或上面的可选模块。

无论哪个场景，都先按顺序完成以下 7 步。前 5 步是代码和配置，后 2 步是运行时操作。

## 前提

- JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、框架 4.0。
- yulinlin 全家桶场景：应用已经选好登录模块（security-jwt，或自定义 `ISecurityManager`），并接入了至少一个 ORM 数据源。见[安全模块选型](../security/modules.md)。
- 不用 yulinlin 的 security 或 ORM 时也能接入，需要自己提供几个 Bean，见[不使用全家桶](#不使用全家桶)。

## 1. 引入依赖

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-spring-boot-starter</artifactId>
    <version>4.0</version>
</dependency>
<!-- 默认存储：令牌、全局开关、幂等记录、任务写入 ORM 数据源 -->
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-store-orm</artifactId>
    <version>4.0</version>
</dependency>
```

starter 对 `mcp-store-orm`、`security`、`starter`（`R`）、`spring-webmvc` 的依赖都是 optional，自动配置按类是否存在装配。按场景再加 `mcp-tools-ops`、`mcp-tools-data`、`mcp-tools-script`（同一版本），各自的配置见对应文档。

## 2. 最小配置

```yaml
yulinlin:
  mcp:
    enabled: true              # 只控制模块是否装配
    application-id: my-service # 必填，稳定不变，1–64 位字母、数字、_、-
    instance-id: node-1        # 可选，默认 local；多副本部署时每个副本不同
    store:
      group: h2                # 存放 MCP 自身数据的 JDBC 数据源组；只有一个数据源时可省略
```

- `enabled: true` 只表示注册 Bean。还有一个**全局开关**保存在 `SettingStore`（默认表 `yulinlin_mcp_setting`），新库默认关闭，需要在第 6 步打开。
- `application-id` 用来隔离数据，改了就相当于换了一套空数据（令牌、开关、任务都看不到了）。
- 启动时由 ORM 自动建表：`yulinlin_mcp_token`（令牌）、`yulinlin_mcp_setting`（全局开关）、`yulinlin_mcp_idempotency`（写工具的 requestId）、`yulinlin_mcp_task`（后台任务）。
- 调用审计默认不落库，写到 logger `yulinlin.mcp.audit`（一行一个 JSON），见[审计](extension.md#审计)。

全部配置项见[配置](configuration.md#完整配置)。

## 3. 授予权限

默认授权器 `RbacMcpAuthorizer` 读取账号权限码中以 `mcp:` 开头的部分（security 模块的 `IUserDetails` 权限）：

| 权限码 | 含义 |
| --- | --- |
| `mcp:use` | 可以使用 MCP：签发自己的令牌、用令牌连接。等价于 `mcp:mcp:*:use` |
| `mcp:manage` | 管理所有人的令牌、为他人签发、设置令牌 `attributes`、启停 MCP、查看审计、查看其他令牌创建的后台任务 |
| `mcp:tool:<工具名>:invoke` | 调用某个工具，例如 `mcp:tool:order_query:invoke`；每段都支持 `*` 通配和 `\|` 备选，例如 `mcp:tool:order.*:invoke` |
| `mcp:data:<组>:read\|write` | 数据工具按数据源组的权限，见[数据工具](data.md#权限) |
| `mcp:host:<instance-id>:<action>` | 运维工具按实例的权限，见[AI 运维](ops.md#权限) |
| `mcp:prompt:<模板名>:get` | 获取提示词模板，例如 `mcp:prompt:data.*:get`，见[提示词模板](prompts.md#权限) |
| `mcp:*` | 全部 MCP 权限 |

规则：

- 一次工具调用需要的每条权限都要同时满足：**令牌 scope 覆盖** 且 **所属账号当前拥有**。管理员身份也不能越过令牌的 scope。
- `mcp:manage` 不包含 `mcp:use` 或工具权限。只有管理权限的账号可以管理令牌、暂停 MCP，但给自己签发令牌仍然需要 `mcp:use`。
- 工具权限不代替数据权限。工具内部仍要按业务规则判断能访问哪些数据。
- 账号快照按 `yulinlin.mcp.auth.token.cache-seconds` 缓存；授权器只读内存快照，不查库。

权限判断不想用 RBAC 权限码时，提供自己的 `McpAuthorizer` Bean，见[扩展点](extension.md#授权mcpauthorizer)。

## 4. 放行 `/mcp` 入口

`/mcp` 用 Bearer 令牌认证，由 MCP 模块自己完成，不走网页登录。

- 使用框架自带拦截器时，`/mcp` 已经通过 `@ApiPublic` 放行，不需要额外配置。
- 项目自己接入了 Spring Security 过滤器链（自定义 `ISecurityManager`）时，需要在已有配置中加上：

```java
http.authorizeHttpRequests(a -> a.requestMatchers("/mcp").permitAll())
    .csrf(c -> c.ignoringRequestMatchers("/mcp"));
```

注意：

- **只放行 `/mcp`**。`/api/mcp/**` 是管理接口，必须继续要求网页登录和 CSRF 防护。
- 项目自定义的认证 Filter 不能提前消费或拒绝 `/mcp` 的 `Authorization: Bearer` 请求头。

## 5. 注册业务工具

给 Spring Bean 的方法加 `@McpTool`：

```java
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.security.auth.SecurityContext;
import org.springframework.stereotype.Component;

@Component
public class OrderTools {
    private final OrderService orders;
    public OrderTools(OrderService orders) { this.orders = orders; }

    @McpTool(name = "order_query", description = "按编号查询当前用户有权查看的订单", readOnly = true)
    public OrderResult query(OrderRequest request) {
        return orders.findVisible(SecurityContext.getUserId(), request.id());
    }
}
```

DTO 写法、上下文参数、按参数追加权限（`@McpPermission`）、审计字段（`@McpAudit`）等详见[业务工具](tools.md)。想给用户提供固定操作步骤的菜单，用 `@McpPrompt` 注册[提示词模板](prompts.md)。

如果希望 AI 直接读取项目数据（JDBC、Elasticsearch）或在服务端做数据分析，引入 `mcp-tools-data` 并配置 `yulinlin.mcp.tools.data.groups: ["*"]`，见 [数据工具](data.md)。

## 6. 启用并签发令牌（运行时）

以下请求都需要网页登录身份，写请求必须带 `X-MCP-Action: mcp-management` 请求头：

```http
PUT /api/mcp
X-MCP-Action: mcp-management
Content-Type: application/json

{"enabled": true}
```

```http
POST /api/mcp/credentials
X-MCP-Action: mcp-management
Content-Type: application/json

{"name": "我的 AI 助手", "scope": ["order_query"], "expiresAt": null}
```

响应里的 `data.token` 就是令牌明文，**只返回这一次**。完整接口和参数见[令牌管理](tokens.md#管理接口)。

管理接口需要 security + starter（`R`）+ spring-webmvc，且容器里有 `ISecurityManager` Bean；任一条件不满足时不注册管理接口，`/mcp` 照常工作，此时可以在 Java 里调用 `McpTokenService` 签发（见[令牌管理](tokens.md#java-调用)）。

## 7. 配置外部客户端

客户端连接地址为 `https://你的域名/mcp`（内网管理系统也可以用 HTTP），并需要配置请求头：

```http
Authorization: Bearer ylmcp_xxxxxxxxxxxx_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
```

以 Claude Code 为例，可以用命令添加：

```bash
claude mcp add --transport http my-service https://你的域名/mcp --header "Authorization: Bearer ylmcp_xxx"
```

或写进项目根目录的 `.mcp.json`（其他支持 Streamable HTTP 的客户端格式类似）：

```json
{
  "mcpServers": {
    "my-service": {
      "type": "http",
      "url": "https://你的域名/mcp",
      "headers": { "Authorization": "Bearer ylmcp_xxx" }
    }
  }
}
```

令牌是密钥，不要提交进代码仓库；共享配置里用环境变量（如 `"Bearer ${MCP_TOKEN}"`）代替明文。

客户端必须支持自定义 Bearer 请求头。目前不支持 OAuth 自动发现，只支持 OAuth 的客户端暂时无法直接接入。协议细节见[客户端协议](configuration.md#客户端协议)。

## 不使用全家桶

外部项目只需引入 `mcp-spring-boot-starter` 并设置 `yulinlin.mcp.enabled=true`、`application-id`。按场景提供 Bean：

| 场景 | 应用需要提供的 Bean |
| --- | --- |
| 同时引入 `mcp-store-orm` + `security`（yulinlin 全家桶） | 无 |
| 不引入 `mcp-store-orm` | `TokenStore`、`SettingStore`（必需）；`IdempotencyStore`、`TaskStore` 可选（实验性） |
| 不引入 `security` | `AccountResolver`（按 accountId 加载账号与权限码） |
| 可选替换 | `AuditSink`（默认 `LogAuditSink`）、`AuditQuery`（提供后才有审计 / 用量接口）、`McpAuthorizer`（默认 RBAC）、`RateLimiter`、`InvalidationBus`、`McpAuthenticator`（追加认证器） |

- 缺少必需 Bean 时启动失败，错误信息列出缺少的类型，不会在第一次调用时才报错。
- Servlet 端点需要 Servlet Web 应用 + spring-webmvc；非 Web 应用仍可直接调用 `McpServer`。
- 自己实现存储时，测试类继承 `mcp-api` test-jar 里的契约基类（`TokenStoreContract` 等），与 ORM 实现跑同一组用例，见[扩展点](extension.md#存储)。

## 接入检查清单

- [ ] 依赖版本与应用一致（4.0）；使用默认存储时引入了 `mcp-store-orm`
- [ ] 配置了 `enabled`、稳定的 `application-id`；多副本时每个副本 `instance-id` 不同；多数据源时配置了 `store.group`
- [ ] 账号授予了 `mcp:use`、需要的工具权限（`mcp:tool:...:invoke`）；管理员授予了 `mcp:manage`
- [ ] 只放行了 `/mcp`，`/api/mcp/**` 仍然需要登录和 CSRF
- [ ] 业务全局异常处理里映射了 `IllegalArgumentException`（见[响应与错误格式](tokens.md#response-format)）
- [ ] 每个工具内部都做了数据权限判断
- [ ] 只引入需要的可选模块；引入 `mcp-tools-ops` 时只在需要的机器上打开命令开关，并按[安全建议](ops.md#安全建议)使用专门的系统账号和运维令牌
- [ ] 全局开关已打开，令牌已签发，客户端已配置
