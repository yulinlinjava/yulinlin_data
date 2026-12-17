# MCP 配置与协议

[文档首页](../README.md) / [MCP](README.md)

## 完整配置

```yaml
yulinlin:
  mcp:
    enabled: false                 # 默认不装配任何 MCP Bean
    application-id: my-service     # 开启时必填；稳定的应用标识，1–64 位字母、数字、_、-
    instance-id: local             # 同时运行的多个副本必须不同；同一副本重启保持不变
    instructions:                  # 连接时返回给模型的服务说明；不配时按令牌可用的工具自动生成，最长 8000 字符
    transport:
      path: /mcp                   # 外部客户端入口
      allowed-origins: []          # 默认只接受同源 Origin；不带 Origin 的非浏览器请求不受影响。管理接口共用这份配置
      max-request-bytes: 4MB       # 单次请求上限，范围 1B～64MB
      require-https: false         # true 时非本机请求必须 HTTPS；内网管理系统可以保持 false
    auth:
      token:
        max-ttl-days: 0            # 非管理员签发/续期的最长天数，0 不限
        max-per-owner: 50          # 每个账号未撤销令牌的上限，0 不限
        cache-seconds: 10          # 令牌与账号快照的内存缓存刷新间隔，0 关闭，最大 300
        max-rotate-grace-seconds: 604800  # 轮换宽限期上限，最大 30 天
      oauth:                       # 预留（第 4 阶段），当前不生效
        issuer:
        audience:
    management:
      path: /api/mcp               # 网页管理接口前缀
    store:                         # 需要 mcp-store-orm
      group:                       # 存放 MCP 自身数据的 JDBC 数据源组；单数据源可省略，多数据源必填
    tools:
      data:                        # 需要 mcp-tools-data，配置了 groups 才启用，见 data.md
        groups: []                 # 对 AI 可见的数据源组，"*" 为全部 JDBC / ES 数据源
        write-groups: []           # 可写的 JDBC 组，开放 data.execute
        max-rows: 1000             # data.query 单次最多返回的行数
        timeout: 30s               # 单次调用总时长（JDBC 事务超时 / ES 服务端超时）
        max-concurrency: 8         # 同时执行的数据工具调用数
        request-id-retention: 7d   # requestId 幂等记录保留时长
      script:                      # 需要 mcp-tools-script
        row-budget: 200000         # data.analyze 脚本内所有查询合计最多读取的行数，调大前评估内存
      ops:                         # 需要 mcp-tools-ops，三个开关默认关闭，见 ops.md
        command:
          enabled: false
          shell: /bin/bash
          max-concurrent: 4        # 每个实例的并发命令数
          max-command-bytes: 65536
          default-timeout-seconds: 3600 # 0 不限时，最大 604800
          max-output-bytes: 8388608     # 每个任务最多保存 8 MiB 输出
          audit-command: true      # 审计记录命令原文（最多 512 字符）；false 时只记录长度
          output-directory: mcp-data
          retention: 30d           # 已结束任务及其输出的保留时间
          max-memory-tasks: 2000   # 没有 TaskStore 时内存中最多保留的任务数
        process:
          enabled: false
        monitor:
          enabled: false
```

- 属性带校验，不合法（例如 `application-id` 含空格、`instructions` 超长、`max-request-bytes` 越界）会启动失败。
- `transport.path` 和 `management.path` 不能相同；和已有 Controller 路径冲突时 Spring MVC 会启动报错。
- 部署在反向代理后面时，由应用配置可信代理（如 `server.forward-headers-strategy`），以恢复正确的 scheme、host 和客户端 IP。模块不会自行信任客户端传来的转发头。

### 数据存储

引入 `mcp-store-orm` 时，下列表在启动时由 ORM `initializeSchema` 创建，遵循数据源自身的建表或校验策略，所有数据按 `application-id` 隔离：

| 表 | SPI | 内容 |
| --- | --- | --- |
| `yulinlin_mcp_token` | `TokenStore` | 令牌，只存 secret 的 SHA-256 |
| `yulinlin_mcp_setting` | `SettingStore` | 全局开关等设置 |
| `yulinlin_mcp_idempotency` | `IdempotencyStore` | 写工具 `requestId` 的幂等记录（`data.execute`、`data.analyze`、`command_execute`） |
| `yulinlin_mcp_task` | `TaskStore` | 后台任务（`command_execute`） |

**调用审计不落库**：默认 `LogAuditSink` 把每次调用写成一行 JSON，输出到 logger `yulinlin.mcp.audit`，由应用的日志系统收集和保留。需要入库或查询时提供自己的 `AuditSink` / `AuditQuery`，见[审计](extension.md#审计)。

同一应用的多个实例共享令牌、开关和任务元数据，但输出文件和进程控制归属于各自实例。这不是分布式任务调度器。不引入 `mcp-store-orm` 时，各 SPI 由应用提供，见[存储](extension.md#存储)。

## 管理接口

接口使用网页登录身份，返回框架的 `R` 包装，完整列表见[令牌管理](tokens.md#管理接口)。

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/mcp` | 登录 | 返回 `enabled`、`manager`、`canUse` |
| PUT | `/api/mcp` | `mcp:manage` | `{"enabled":true}` 启用或暂停 MCP |
| GET | `/api/mcp/tools` | 登录 | 当前账号有权限的工具目录 |
| GET | `/api/mcp/audit` | `mcp:manage` | 审计查询，只在有 `AuditQuery` Bean 时注册 |
| `*` | `/api/mcp/credentials/**` | 登录 / `mcp:manage` | 令牌管理 |

- 注册条件：引入了 `security`、`starter`（`R`）、`spring-webmvc`，并且容器里有 `ISecurityManager` Bean。缺任何一项都不注册管理接口，`/mcp` 照常工作。
- 所有请求都校验 Origin（同源或 `transport.allowed-origins`）；写请求必须带 `X-MCP-Action: mcp-management`。这个请求头只是防跨站标识，不是登录凭证。管理接口不要求 HTTPS。
- MCP 令牌**不能**用来访问管理接口。
- `McpException`（401/403/404/409/429）由管理接口自己转换成带状态码的 `R`；`IllegalArgumentException` 交给业务的全局异常处理，映射方法见[令牌管理](tokens.md#response-format)。`/mcp` 协议入口不受影响，它自己处理异常，始终返回协议要求的状态码（如 401 + `WWW-Authenticate: Bearer`）。
- Origin 被拒绝时会记录一条 WARN 日志，包含 `Origin`、`serverName`、`serverPort`、`scheme`，用来排查代理配置。日志不会记录 Authorization。

### 服务说明（instructions）

客户端连接时会先调用 `initialize`，返回里的 `instructions` 会被客户端放进模型上下文，是 AI 最先看到的一段说明，不需要 AI 知道任何额外接口。

- **不配置**：由三部分自动拼成：通用开头（应用名、可用工具数、参数以 `tools/list` 为准）、各工具模块按**当前令牌在 `tools/list` 里能看到的工具**补充的一段、通用结尾（写操作结果不确定时先查询确认）。核心模块不认识任何具体工具，只有引入了的模块、并且令牌能用它的工具时，才会出现对应段落。例如引入 `mcp-tools-data` 且令牌能用 `data.*` 时，会说明先调 `data.sources` 再调 `data.schema`；能用 `data.execute` 时会说明先预演再执行；引入 `mcp-tools-ops` 且令牌能用命令工具时，会说明用 `task_get` 跟进后台任务。业务的 `ToolProvider` 也可以覆盖 `instructions(visibleTools)` 补充自己的段落，见[业务工具](tools.md)。
- **配置了**：原样返回配置的内容，不自动生成。适合写业务背景，例如：

```yaml
yulinlin:
  mcp:
    instructions: |
      这是订单系统的 MCP 服务。金额单位为分，时间为北京时间。
      查数据先调 data.sources 和 data.schema；改数据先 dryRun 预演并让用户确认。
```

配置后会完全替换自动生成的内容，需要的话把工具使用顺序也写进去。这段文字所有有效令牌都能看到，不要放敏感信息。每个工具的详细用法仍然以 `tools/list` 里的说明为准。

## 客户端协议

入口为 `POST /mcp`，采用无会话的 JSON Streamable HTTP 和 JSON-RPC 2.0。`GET` / `DELETE` 返回 405（`Allow: POST`），不提供 SSE 流。

| 项 | 支持情况 |
| --- | --- |
| 方法 | `initialize`、`notifications/*`（返回 202）、`server/discover`、`ping`、`tools/list`、`tools/call`；有 `ResourceProvider` 时 `resources/list`、`resources/read`；有 `PromptProvider` 或 `@McpPrompt` 时 `prompts/list`、`prompts/get`（见[提示词模板](prompts.md)） |
| 协议版本 | `2025-03-26`、`2025-06-18`、`2025-11-25`、`2026-07-28` |
| 能力声明 | 始终声明 `tools`；只有存在资源 / 模板时才声明 `resources`、`prompts`（例如引入 `mcp-tools-data` 后有 `data://` 资源和内置模板） |
| 认证 | `Authorization: Bearer <令牌>`，可以通过 [`McpAuthenticator`](extension.md#认证方式mcpauthenticator) 扩展 |
| 不支持 | OAuth 自动发现、GET SSE、旧版 HTTP+SSE、交互式输入（elicitation）、协议级 tasks 扩展、订阅 |

请求头：

```http
Authorization: Bearer ylmcp_<keyId>_<secret>
Content-Type: application/json
Accept: application/json, text/event-stream
MCP-Protocol-Version: 2025-06-18
```

示例：

```json
{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"example-client","version":"1.0"}}}
{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"order_query","arguments":{"id":"order-123"}}}
```

### 2026-07-28 客户端

新版采用逐请求元数据，可直接调用工具，不需要 `initialize`。查询服务能力示例：

```http
POST /mcp
Authorization: Bearer <令牌>
Content-Type: application/json
Accept: application/json, text/event-stream
MCP-Protocol-Version: 2026-07-28
Mcp-Method: server/discover
```

```json
{"jsonrpc":"2.0","id":1,"method":"server/discover","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}}}}
```

每次请求都携带 `_meta` 中的版本与客户端能力，`clientInfo` 可选；`Mcp-Method` 必须与 method 一致。`tools/call`、`prompts/get` 还需 `Mcp-Name` 与 params.name 一致（`resources/read` 为 params.uri），支持协议规定的 Base64 编码。缺失或矛盾的镜像头返回 HTTP 400 / `-32020`，缺失必需元数据返回 HTTP 400 / `-32602`。

`server/discover` 返回支持版本、工具能力和当前令牌适用的 instructions。新版成功结果增加 `resultType: "complete"` 和 `_meta["io.modelcontextprotocol/serverInfo"]`。未实现的方法返回 HTTP 404 / `-32601`；未知版本返回 HTTP 400 / `-32022`，附 `error.data.requested`、`error.data.supported`，供客户端选择兼容版本重试。

在 `2026-07-28` 协议下，框架为 `server/discover`、`tools/list`、`prompts/list`、`resources/list`、`resources/read` 的完整成功结果统一补充缓存提示，空列表也包含这两个字段。业务通过 `MethodHandler` 注册 `resources/templates/list` 时同样生效。框架默认不注册该方法。

业务方只需通过 `PromptProvider`、`ResourceProvider` 或自定义处理器返回业务数据。协议层在 `result` 中写入以下字段。

```json
{"ttlMs":0,"cacheScope":"private"}
```

`ttlMs: 0` 表示响应立即过期，客户端再次需要时可重新获取。`cacheScope: "private"` 表示只能在相同授权上下文内复用，不能跨令牌共享。HTTP 响应保留 `Cache-Control: no-store`。这些提示不创建服务端数据缓存，也不影响 `auth.token.cache-seconds` 令牌认证缓存。

`2025` 系列协议响应、`tools/call`、`prompts/get`、`ping` 和 JSON-RPC 错误均不添加这两个字段。

如果新版 Python MCP SDK 自动模式在 `tools/list` 报缺少 `ttlMs` / `cacheScope`，说明部署的服务端不是当前版本；更新服务端依赖并重新构建、部署。临时使用客户端 `mode="legacy"` 可走旧协议。字段要求见[缓存规范](https://modelcontextprotocol.io/specification/2026-07-28/server/utilities/caching)。

旧版客户端继续使用 initialize；即使在旧式初始化中请求新版版本号，也会协商回已支持的旧版 `2025-11-25`，后续按协商版本请求。不会通过旧式初始化宣称新版协议。权限、令牌范围、审计和 HTTP 状态保护在两套协议中保持相同。

支持范围是 JSON 请求响应；不支持 MRTR、订阅流、OAuth 或协议级 tasks。内置工具没有声明 `x-mcp-header` 参数镜像，不提供该自定义 Schema 功能。规范依据：[版本协商](https://modelcontextprotocol.io/specification/2026-07-28/basic/versioning)、[HTTP 传输](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http)、[服务发现](https://modelcontextprotocol.io/specification/2026-07-28/server/discover)。

### 错误格式

错误分两层。**协议错误**（认证、权限、请求格式）返回 JSON-RPC `error` 和对应 HTTP 状态；**工具错误**（参数、业务、数据权限）返回 HTTP 200 的正常结果，`isError: true`，错误详情在 `structuredContent.error`：

```json
{"jsonrpc":"2.0","id":2,"result":{
  "isError": true,
  "content": [{"type":"text","text":"INVALID_ARGUMENT: 参数不合法"}],
  "structuredContent": {"error": {
    "code": "INVALID_ARGUMENT",
    "message": "参数不合法",
    "fields": [{"path": "statements[0].sql", "reason": "UPDATE 必须带 WHERE"}],
    "retryable": false,
    "hint": "修正参数后重试"
  }}}}
```

| `code` | 含义 | AI 应该怎么做 |
| --- | --- | --- |
| `INVALID_ARGUMENT` | 参数不符合 Schema 或业务校验，`fields` 给出字段路径 | 按字段修正后重试 |
| `PERMISSION_DENIED` | 缺少按参数追加的权限（如 `data:orders:read`、`host:node-1:exec`） | 换参数或请用户授权，不要重试 |
| `NOT_FOUND` | 目标不存在或无权查看 | 先查询确认 |
| `CONFLICT` | 状态冲突，例如 `requestId` 对应不同参数、任务在其他实例 | 按提示处理 |
| `RATE_LIMITED` | 工具自身的并发或配额限制，带 `retryAfterMs` | 等待后重试 |
| `UNAVAILABLE` | 依赖暂不可用；未知异常发生在只读工具里；审计开始记录失败（工具未执行） | 可以稍后重试 |
| `OUTCOME_UNKNOWN` | 写工具发生未知异常或输出不符合 `outputSchema`，操作可能已经完成 | **不要自动重试**，先查询确认当前状态 |

工具抛 `McpToolException` 时原样使用；抛 `IllegalArgumentException` 视为 `INVALID_ARGUMENT`；其他异常按工具是否只读归为 `UNAVAILABLE` 或 `OUTCOME_UNKNOWN`，详细堆栈只写服务端日志。

协议错误码：

| JSON-RPC code | HTTP | 含义 |
| --- | --- | --- |
| `-32700` / `-32600` | 400 | JSON 解析失败 / 请求格式错误 |
| `-32601` | 200（新版 404） | 方法不存在 |
| `-32602` | 200 / 400 | 参数错误，例如未知工具名；新版协议缺少必需元数据时为 400 |
| `-32020` / `-32022` | 400 | 新版协议镜像头缺失或矛盾 / 协议版本不支持 |
| `-32001` | 401 | 令牌无效、过期、禁用、撤销，或所属账号失去 `mcp:use`；附 `WWW-Authenticate: Bearer` |
| `-32003` | 403 | MCP 已暂停、Origin 或 HTTPS 校验失败、IP 不在白名单、令牌或账号没有该工具的 `tool:<名>:invoke`，或看不到该提示词模板 |
| `-32029` | 429 | 超过令牌限流（`rateLimit`），`error.data.retryAfterSeconds` |
| `-32603` | 500 | 服务端内部错误 |

### HTTP 状态码

| 状态 | 含义 |
| --- | --- |
| 200 | 正常、工具错误（`isError: true`），或 JSON-RPC 参数错误 |
| 202 | 通知（`notifications/*`） |
| 400 | JSON 解析失败、请求格式错误、协议版本不支持 |
| 401 | 认证失败，见上表 |
| 403 | 见上表 |
| 404 | 新版协议请求了未实现的 RPC 方法 |
| 405 | 不是 POST |
| 413 / 415 / 406 | 请求过大 / Content-Type 不是 JSON / Accept 不接受 JSON |
| 429 | 超过令牌限流或入口限流 |

入口还叠加了 `@ApiLimit(count=180, interval="1m", by=IP)`。反向代理可以再加请求大小和速率限制。

## 可选工具模块

starter 自己不带任何工具，工具由可选模块或业务的 `@McpTool` 提供：

| 模块 | 工具 | 启用配置 | 说明 |
| --- | --- | --- | --- |
| `mcp-tools-ops` | `command_execute`、`task_*`、`process_*`、`server_info` | `tools.ops.command.enabled`、`tools.ops.process.enabled`、`tools.ops.monitor.enabled` | [AI 运维](ops.md) |
| `mcp-tools-data` | `data.sources`、`data.schema`、`data.query`、`data.execute`；资源 `data://{group}/schema` | `tools.data.groups` / `tools.data.write-groups` | [数据工具](data.md) |
| `mcp-tools-script` | `data.analyze` | 引入即启用（需要 `mcp-tools-data` 已启用） | [数据工具](data.md#data-analyze) |

## 保留与容量

- 有 `IdempotencyStore` 时，每小时清理一次过期的幂等记录（首次在启动约 1 分钟后）。
- `mcp-tools-ops` 按 `tools.ops.command.retention` 定期清理本实例已结束的任务和输出文件；没有 `TaskStore` 时内存中最多保留 `max-memory-tasks` 条。
- 令牌数量受 `auth.token.max-per-owner` 限制，不会被自动清理；撤销的令牌保留到手动删除。
- 审计由 `AuditSink` 决定去向，默认写日志，保留周期由日志系统决定。审计默认不保存参数原文、令牌或工具输出；工具可以通过 `@McpAudit` / `auditFields` 声明要记录的字段，例如数据工具记录数据源组和 SQL / 命令 / 脚本的开头（不记录参数值），运维工具记录命令原文。
- 审计只有开始没有结束（`started`）表示结果未确认，不能据此自动重试写操作。
