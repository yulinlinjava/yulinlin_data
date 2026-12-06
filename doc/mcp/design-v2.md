# MCP v2 架构设计（全新重写，不兼容旧实现）

在线文档：https://claude.ai/artifact/Tu1Z89ptpQC832HBCqEBmR （本文件是实施用的精简版）

## 模块
| 模块 | 职责 | 依赖 | 取代 |
|---|---|---|---|
| mcp-api | @McpTool/@McpPermission/@McpAudit/@McpPrompt/@McpPromptArgument、ToolDefinition(builder)、ToolProvider/ResourceProvider/PromptProvider/TaskProvider、Permission、Subject、Account、McpAuthorizer、McpCallContext、McpToolException+ErrorCode、AuditSink、RateLimiter、InvalidationBus、TaskLease、各存储 SPI | 仅 Jackson（+ jakarta.validation-api 注解） | mcp 里的接口 |
| mcp-server | JSON-RPC 编解码、版本协商（搬 McpProtocol）、MethodHandler 路由、McpInterceptor 请求链、ToolInterceptor 工具链、SchemaGenerator（搬 JavaToolSchemas）、Schema 校验 | mcp-api | McpTransport/McpProtocol/McpToolRegistry/JavaToolSchemas |
| mcp-auth | 令牌签发/轮换/撤销（搬 McpTokenService）、认证器链、scope 解析、权限求值、IP 规则、本地限流 | mcp-api | token/*, McpAuthentication, McpScope |
| mcp-store-orm | 专用表：yulinlin_mcp_token / _setting / _idempotency / _task（审计不落库） | mcp-api, jdbc | OrmMcpStore, OrmMcpTokenStore, McpRecordEntity |
| mcp-cluster-redis | 分布式限流、失效广播、任务租约（第四阶段） | mcp-api, cache-redis | — |
| mcp-spring-boot-starter | Servlet 传输适配、自动配置、管理 REST | mcp-api/server/auth；mcp-store-orm、security、starter(R)、spring-webmvc 为 optional，按类装配 | McpAutoConfiguration, McpManagementController |
| mcp-tools-data | data.sources / data.schema / data.query / data.execute，表结构 resources（data://{group}/schema[/{table}]） | mcp-api, core（jdbc 可选） | mcp-data（已移出构建，目录待手动删除） |
| mcp-tools-script | data.analyze（GraalJS 沙箱） | mcp-tools-data | mcp-script（已移出构建，目录待手动删除） |
| mcp-tools-ops | 运维工具：command_execute / task_* / process_* / server_info，命令任务（TaskProvider 类型 command） | mcp-api | mcp-ops（已删除） |

包名 `com.yulinlin.mcp.<模块>`（api/server/auth/store/cluster/boot/tools.data/tools.script/tools.ops），不跨 jar 共用包。

## 请求管线
请求级 McpInterceptor（@Order）：FrameGuard(大小/Content-Type/Accept/HTTPS/Origin，不查库，最先) → ProtocolCodec → Authentication(产出 Subject=凭证+账号+权限快照；按凭证缓存；全局开关也缓存) → RateLimit(RateLimiter SPI) → Router(MethodHandler)。
工具级 ToolInterceptor（@Order）：InputValidation(JSON Schema + Bean Validation，返回字段路径) → Authorization(tool.permissions(args) 逐条：scope 覆盖 且 McpAuthorizer.check) → Audit(写工具同步 begin，失败拒绝执行；只读工具异步) → Invoke(McpCallContext + SecurityContext) → OutputValidation → 异步 finish。
```java
public interface McpInterceptor { McpResponse intercept(McpExchange exchange, Chain chain); }
public interface ToolInterceptor { Object around(ToolInvocation invocation, ToolChain chain) throws Exception; }
```

## 能力
Tools(tools/list, tools/call)、Resources(resources/list, resources/read)、Prompts(prompts/list, prompts/get)、Tasks(第三阶段)。工具 hints: readOnly/destructive/idempotent/openWorld 映射到协议 annotations。每个工具自己声明 permissions(args) 与 auditFields(args)。注解扫描用 BeanPostProcessor。Provider 可按可见能力贡献 instructions。

## 权限
Permission = type:id:action。`tool:data.query:invoke`、`data:orders:read|write`、`host:node-1:exec`、`resource:data://orders/*:read`、`mcp:*:use|manage`。scope 写法支持 `*` 通配（每段）与 `@readonly`。单一 SPI：`McpAuthorizer.check(Account, Permission)`，默认实现对接 security 模块 RBAC（权限码 `mcp:` + 三元组，另有简写 `mcp:use`、`mcp:manage`、`mcp:*`）。配置是上限，令牌 scope 只能收窄；签发时逐项校验账号自身有该权限。

## 数据工具（mcp-tools-data / mcp-tools-script）
- 权限：data.schema / data.query 需要 `data:{group}:read`，data.execute 需要 `data:{group}:write`；data.analyze 的参数 `groups` 声明脚本要读的组，逐个要求 `data:{g}:read`，带 `writeGroup` 时另需 `data:{w}:read` 与 `data:{w}:write`，脚本访问未声明的组报错。RBAC 写法 `mcp:data:orders:read`。
- `yulinlin.mcp.tools.data.groups`（`*` 为全部）与 `write-groups` 只是上限；data.sources 只列出调用方有读权限的组，`writable` 同时要求组可写且调用方有写权限。
- 字段级错误：参数问题返回 INVALID_ARGUMENT + fields，例如 `group`、`command`、`params`、`statements[1].sql`、`statements[0].params`、`expectAffectedRows`、`dryRun`；影响行数与预期不符返回 CONFLICT（已回滚）。
- requestId 幂等使用 `IdempotencyStore`（key 按凭证隔离，保留 `request-id-retention`，失败未提交时 `release`）；容器里没有 IdempotencyStore 时 inputSchema 不出现 requestId，说明里提示改为先查询核对。
- 表结构资源：`ResourceProvider.permissions(uri)` 声明读取权限（默认 `resource:<uri>:read`），表结构资源用 `data:{group}:read`，与工具一致；resources/list 只列出每组的清单资源，不查库。

## 运维工具（mcp-tools-ops）
- 开关 `tools.ops.command.enabled` / `process.enabled` / `monitor.enabled` 默认全部关闭。
- 权限按实例（`yulinlin.mcp.instance-id`）：server_info → `host:{instance}:read`；process_list → `host:{instance}:process-read`；process_stop → `host:{instance}:process-stop`；command_execute、task_cancel → `host:{instance}:exec`。task_list / task_get / task_output 只要工具权限，只能看当前凭证的任务；看或取消其他凭证的任务需要 `mcp:*:manage`（scope 覆盖且账号拥有）。RBAC 写法 `mcp:host:node-1:exec`。
- 任务模型：`CommandTasks implements TaskProvider`（类型 `command`）。记录写 `TaskStore`（先落库再启动进程），input = {command, cwd, timeoutSeconds}，result = {startedAt, finishedAt, pid, exitCode, outputTruncated, runId}，leaseOwner = instanceId。没有 TaskStore 时用内存（`max-memory-tasks`），工具说明注明“重启后丢失”。重启时本实例活跃任务标为 unknown，不重跑、不按旧 PID 发信号。
- requestId：任务 id = digest(凭证 id + requestId)，幂等 key `ops.command:<id>`，需要 IdempotencyStore；相同参数返回已有任务，不同参数 CONFLICT；准入失败（存储不可用、并发超限 RATE_LIMITED）释放占用。
- 输出 `output-directory/application-id/instance-id/output/{id}.log`（`TaskOutputResolver` 可替换），`retention` 后清理；task_output / task_cancel 打到其他实例返回 CONFLICT。
- 审计字段：instance；command_execute 记录 command（512 字符，`audit-command=false` 时只记 commandLength）、cwd、timeoutSeconds、requestId；task_* 记录 taskId；process_stop 记录 pid、force。

## 存储与审计
目标：缓存命中时只读调用 0 次同步查库；写调用只有审计 begin 一次同步调用。审计默认不落库：LogAuditSink 写 logger `yulinlin.mcp.audit`，一行一个 JSON（AuditRecord：id, applicationId, credentialId, accountId, tool, state, target, startedAt, finishedAt, durationMs, errorCode, instanceId, requestId）；写工具 begin 同步调用，抛异常拒绝执行。可选 `AuditQuery` SPI：应用提供实现时管理端才注册审计列表与令牌用量接口。全局开关存 SettingStore。令牌缓存按 updatedAt 增量加载 + InvalidationBus。SPI 契约测试基类在 mcp-api test-jar（TokenStoreContract / SettingStoreContract / IdempotencyStoreContract / AuditSinkContract）。

## 最小接入
外部项目只需引入 `mcp-spring-boot-starter` 并设置 `yulinlin.mcp.enabled=true`、`application-id`。starter 对 mcp-store-orm、security、starter(R)、spring-webmvc 的依赖都是 optional，自动配置按类是否存在装配：

| 场景 | 应用需要提供的 Bean |
|---|---|
| 同时引入 mcp-store-orm + security（yulinlin 全家桶） | 无 |
| 不引入 mcp-store-orm | `TokenStore`、`SettingStore`（必需）；`IdempotencyStore`、`TaskStore` 可选（实验性） |
| 不引入 security | `AccountResolver`（按 accountId 加载账号与权限码） |
| 可选替换 | `AuditSink`（默认 LogAuditSink）、`AuditQuery`（提供后才有审计 / 用量接口）、`McpAuthorizer`（默认 RBAC）、`RateLimiter`、`InvalidationBus`、`McpAuthenticator`（追加认证器） |

- 缺少必需 Bean 时启动失败，错误信息列出缺少的类型和本节的位置，不会在第一次调用时才报错。
- 管理 REST 需要 security + starter(R) + spring-webmvc，且容器里有 `ISecurityManager` Bean；任一条件不满足时不注册，MCP 端点照常工作。
- Servlet 端点需要 Servlet Web 应用 + spring-webmvc；非 Web 应用仍可直接调用 `McpServer`。
- 自己实现存储时，测试类继承 mcp-api test-jar 里的契约基类（TokenStoreContract 等），与 ORM 实现跑同一组用例。

规范边界：
- mcp-api 中标注 `@McpSpi` 的是对外扩展点。`STABLE` 只做兼容变更；`EXPERIMENTAL`（TaskStore、TaskProvider、TaskLease、IdempotencyStore）在后续阶段可能调整。`SpiStabilityTest` 保证每个公开接口都声明了稳定性。
- 标注 `@McpInternal` 的类（内置拦截器、方法路由、令牌缓存、注解处理器等）可能随时变更，外部项目不要直接依赖。
- mcp-api 的构建用 maven-enforcer `bannedDependencies` 限制 compile/runtime 依赖，只允许 Jackson、jakarta.validation-api（和 provided 的 lombok），引入其他第三方依赖时构建失败。

## 配置
```yaml
yulinlin.mcp:
  enabled, application-id, instance-id
  transport: { path: /mcp, allowed-origins: [], max-request-bytes: 4MB, require-https: false }   # 管理接口同样校验 Origin，不要求 HTTPS
  auth: { token: { max-ttl-days, max-per-owner, cache-seconds }, oauth: { issuer, audience } }
  management: { path: /api/mcp }
  store: { group }
  tools.data: { groups: [], write-groups: [], max-rows: 1000, timeout: 30s, max-concurrency: 8, request-id-retention: 7d }
  tools.ops: { command: { enabled, shell, max-concurrent, max-command-bytes, default-timeout-seconds, max-output-bytes, audit-command, output-directory, retention: 30d, max-memory-tasks: 2000 }, process: { enabled }, monitor: { enabled } }
  tools.script: { row-budget: 200000 }
```
每个模块自己的 @ConfigurationProperties + @Validated。

## 错误
协议层 → JSON-RPC error + HTTP 状态。工具层 → `isError:true` 结果，structuredContent = `{"error":{"code","message","fields":[{"path","reason"}],"retryable","hint"}}`。code：INVALID_ARGUMENT / PERMISSION_DENIED / NOT_FOUND / CONFLICT / RATE_LIMITED(retryAfter) / UNAVAILABLE / OUTCOME_UNKNOWN。未知异常：写工具 → OUTCOME_UNKNOWN，只读 → UNAVAILABLE。

## 阶段
1. 骨架：mcp-api、mcp-server、mcp-auth、mcp-store-orm、mcp-spring-boot-starter。关卡：旧 McpTransportTest/McpModernProtocolTest/McpTokenServiceTest/McpSecurityTest 的用例移植后全绿；只读调用缓存命中 0 次同步查库。
2. mcp-tools-data、mcp-tools-script（数据源组级权限、字段级错误、表结构作为 resources）。已完成，mcp-data、mcp-script 已移出构建（目录待手动删除）。
3. mcp-tools-ops（通用任务模型、任务表），删除 mcp-ops 和旧 mcp。已完成：旧 mcp-ops 测试移植后全绿；保留了 process_list 的 netdisk→current 改名；mcp、mcp-ops 目录已删除。未移植：旧 `/api/mcp/tasks` 管理 REST（McpTaskController），以及 worker 启动前按令牌复查权限（v2 在工具链同步授权）。
4. prompts（已完成）：@McpPrompt 注解、PromptProvider 转 STABLE + PromptProviderContract、PromptRegistry（可见 = prompt:<name>:get 且 requiredTools 中的工具都可调用）、内置模板 data.safe_modify / data.analyze_table / ops.diagnose_load。mcp-cluster-redis、OAuth 认证器暂缓。
