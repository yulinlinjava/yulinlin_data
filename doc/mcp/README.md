# MCP 接入

[文档首页](../README.md)

`com.yulinlin:yulinlin-mcp-spring-boot-starter:4.0` 让外部 AI 客户端（Claude、Cursor 等）通过 MCP 协议调用业务应用里的工具。模块与业务应用共用 Spring MVC 端口，复用应用已有的登录和用户体系，不包含页面、文件服务或独立账号体系。它是给外部项目导入的规范：核心只定义协议、权限、审计和存储接口，存储和工具都可以替换或按需引入。

## 模块

| 模块 | 作用 |
| --- | --- |
| `mcp-api` | 对外规范：`@McpTool` / `@McpPermission` / `@McpAudit` / `@McpPrompt`、`ToolDefinition`、`ToolProvider` / `ResourceProvider` / `PromptProvider`、`Permission`、`McpAuthorizer`、`McpToolException`、各存储 SPI。只依赖 Jackson |
| `mcp-server` | 协议实现：JSON-RPC、版本协商、请求链和工具链（Schema 校验、授权、审计、输出校验） |
| `mcp-auth` | 令牌签发、轮换、撤销，scope 解析，认证器链 |
| `mcp-store-orm` | 默认存储：令牌、全局开关、幂等记录、任务，写入框架 ORM 数据源 |
| `mcp-spring-boot-starter` | 自动配置、`/mcp` 端点、管理接口；业务项目只需引入它 |
| `mcp-tools-data` / `mcp-tools-script` | 可选：数据工具 `data.*`、服务端分析 `data.analyze`，内置模板 `data.safe_modify`、`data.analyze_table` |
| `mcp-tools-ops` | 可选：运维工具 `command_execute`、`task_*`、`process_*`、`server_info`，内置模板 `ops.diagnose_load` |

## 按任务阅读

| 要做的事 | 阅读 |
| --- | --- |
| 第一次把 MCP 接入一个 Spring Boot 应用 | [快速接入](integration.md)（必读，按步骤做） |
| 把业务方法暴露成 AI 可调用的工具 | [业务工具](tools.md) |
| 给用户提供可选的提示词模板（固化操作步骤） | [提示词模板](prompts.md) |
| 让 AI 运维服务器：执行命令和 sh 脚本、看进程（`mcp-tools-ops`） | [AI 运维](ops.md) |
| 让 AI 读取项目数据（JDBC / ES）、修改数据、在服务端做复杂分析（`mcp-tools-data`、`mcp-tools-script`） | [数据工具](data.md) |
| 签发、修改、轮换、撤销令牌，限制令牌能做什么 | [令牌管理](tokens.md) |
| 查配置项、管理接口、客户端协议、错误格式 | [配置与协议](configuration.md) |
| 替换存储、审计、授权、认证方式等默认实现 | [扩展点](extension.md) |

## 一次请求是怎么走的

```
外部 AI 客户端
  │  POST /mcp   Authorization: Bearer ylmcp_{keyId}_{secret}
  ▼
请求链 McpInterceptor
  FrameGuard（大小 / Content-Type / Accept / HTTPS / Origin，不查库）
  → ProtocolCodec（JSON-RPC、版本协商）
  → Authentication（认证器链 → Subject = 凭证 + 账号权限快照；全局开关；mcp:*:use）
  → RateLimit（令牌 rateLimit）
  → 方法路由（tools / resources / prompts）
  ▼
工具链 ToolInterceptor（tools/call）
  InputValidation（JSON Schema + Bean Validation，错误带字段路径）
  → Authorization（tool.permissions(args) 逐条：令牌 scope 覆盖 且 McpAuthorizer 判定账号拥有）
  → Audit（写工具同步 begin，失败则不执行；只读工具异步）
  → 以所属账号身份（SecurityContext）执行工具
  → OutputValidation（outputSchema）→ 审计结束
```

权限统一写成 `type:id:action`：调用工具需要 `tool:<工具名>:invoke`，工具还可以按参数追加权限，例如数据工具的 `data:orders:read`、运维工具的 `host:node-1:exec`。令牌的 scope 只能收窄，账号本身必须拥有权限（默认对接 security 模块 RBAC，权限码 `mcp:` + 三元组）。

## 给 AI 的硬性规则

接入时必须遵守：

- **必须**在工具内部继续做数据权限判断，例如订单归属、租户、目录范围。`tool:x:invoke` 只决定能不能调用这个工具。
- **必须**给使用 MCP 的账号授予 `mcp:use`，给管理员授予 `mcp:manage`，再按工具授予 `mcp:tool:<工具名>:invoke` 等权限码；框架没有默认放行，也没有超级管理员特判。
- **只使用**本目录文档和源码里确认存在的类、方法和配置，不要凭名称臆造 API。`mcp-api` 中标注 `@McpInternal` 的类不要直接依赖。
- **不要**把 `/api/mcp/**` 管理接口改成公开访问，也不要对它关闭 CSRF。只有 `/mcp` 是 Bearer 入口。
- **不要**在工具返回值外面再包一层 `R`，框架会自动把返回值放进 `structuredContent.data`。
- 业务错误抛 `McpToolException`（带错误码和字段路径），参数问题也可以抛 `IllegalArgumentException`；不要把内部堆栈或敏感数据放进错误信息。
- **不要**在日志、审计、异常信息里输出令牌明文。
- 默认只修改源码和文档，**不执行**编译、打包和测试，除非任务明确要求。
