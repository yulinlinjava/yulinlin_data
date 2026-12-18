# MCP 扩展点

[文档首页](../README.md) / [MCP](README.md)

MCP 模块是给外部项目导入的规范：协议、权限、审计和存储都通过 `mcp-api` 里的接口（SPI）定义，默认实现都带有 `@ConditionalOnMissingBean`。注册同类型的 Bean 就会替换默认实现，不需要继承框架的具体类，也不需要开启 Bean 覆盖。各扩展点互相独立，可以只替换其中一个。

## 稳定性约定

- 标注 `@McpSpi` 的类型是对外扩展点。`STABLE`（默认）在 3.x 内只做向后兼容的增加，新增方法带默认实现；`EXPERIMENTAL` 对应的能力还在后续阶段实现，签名可能调整。
- 标注 `@McpInternal` 或没有 `@McpSpi` 的公开类型属于框架内部实现，外部项目不要依赖。
- 业务工具用到的 `@McpTool` / `@McpPermission` / `@McpAudit`、`ToolDefinition`、`McpCallContext`、`McpToolException` 也在 `mcp-api` 中，见[业务工具](tools.md)；`@McpPrompt` / `@McpPromptArgument` 见[提示词模板](prompts.md)。

## 一览

| SPI（`mcp-api`） | 用途 | 默认实现 | 稳定性 |
| --- | --- | --- | --- |
| `ToolProvider` | 显式注册工具和 instructions 段落，可以有多个 | `@McpTool` 方法自动注册；可选模块各自提供 | STABLE |
| `ResourceProvider` / `PromptProvider` | 提供 MCP 资源 / 提示词模板；存在时才声明对应能力 | `@McpPrompt` 方法自动注册；`mcp-tools-data` 提供 `data://` 资源和数据模板，`mcp-tools-ops` 提供运维模板，见[提示词模板](prompts.md) | STABLE |
| `McpAuthorizer` | 账号是否拥有某个权限 | `RbacMcpAuthorizer`（security 权限码 `mcp:` + 三元组） | STABLE |
| `AccountResolver` | 按账号 id 加载账号与权限快照 | 有 security 时由 `UserStore` 加载；否则**必须提供** | STABLE |
| `McpAuthenticator` | 认证方式，可以有多个 | `TokenAuthenticator`（`ylmcp_` 令牌） | STABLE |
| `TokenStore` | 令牌持久化 | `mcp-store-orm`；否则**必须提供** | STABLE |
| `SettingStore` | 全局开关等设置 | `mcp-store-orm`；否则**必须提供** | STABLE |
| `IdempotencyStore` | 写工具 `requestId` 幂等 | `mcp-store-orm`；没有时写工具不提供 `requestId` | EXPERIMENTAL |
| `TaskStore` | 后台任务记录 | `mcp-store-orm`；没有时 `mcp-tools-ops` 用内存（重启丢失） | EXPERIMENTAL |
| `AuditSink` | 审计写入 | `LogAuditSink`（logger `yulinlin.mcp.audit`） | STABLE |
| `AuditQuery` | 审计查询；提供后才注册审计 / 用量接口 | 无 | STABLE |
| `InvalidationBus` | 令牌、开关、账号缓存的失效广播 | `LocalInvalidationBus`（只通知本实例） | STABLE |
| `RateLimiter` | 令牌 `rateLimit` 限流 | `LocalRateLimiter`（单实例固定窗口） | STABLE |
| `TaskLease` | 任务租约，保证同一任务只在一个实例执行 | 无；`mcp-tools-ops` 用本实例租约 | EXPERIMENTAL |
| `TaskProvider` | 一种任务类型的执行与恢复 | `mcp-tools-ops` 的 `CommandTasks`（类型 `command`） | EXPERIMENTAL |

starter 与可选模块里的可替换 Bean：

| Bean | 模块 | 用途 | 默认 |
| --- | --- | --- | --- |
| `McpManagementGuard` | starter | 管理请求的来源与请求头校验 | Origin 校验 + 写请求 `X-MCP-Action` |
| `SchemaCustomizer` | `mcp-server` | 调整 `@McpTool` 自动生成的 Schema，可以有多个，见[业务工具](tools.md#schemacustomizer) | 无 |
| `McpInterceptor` / `ToolInterceptor` | `mcp-server` | 追加请求级 / 工具级拦截器，可以有多个，见[拦截器](#拦截器) | 内置链 |
| `MethodHandler` | `mcp-server` | 注册额外的 JSON-RPC 方法（例如 `resources/templates/list`） | 无 |
| `CommandExecutor` | `mcp-tools-ops` | 本机命令启动方式：`start(command, directory)` 返回受任务服务跟踪的 `Process` | `LocalCommandExecutor`（`<shell> -c`） |
| `TaskOutputResolver` | `mcp-tools-ops` | 任务输出文件路径；参数是已校验过的 32 位十六进制任务 ID | `output-directory/application-id/instance-id/output/{id}.log` |

缺少必需 Bean（`TokenStore`、`SettingStore`、`AccountResolver`）时启动失败，错误信息列出缺少的类型。

## 拦截器

两条链都按 `order()` 升序执行，自定义拦截器默认 `order()` 为 1000，即排在内置拦截器之后、方法 / 工具执行之前。注册为 Spring Bean 即自动加入。

| 链 | 内置顺序 | 失败时 |
| --- | --- | --- |
| `McpInterceptor`（每个 HTTP 请求） | FrameGuard 100 → ProtocolCodec 200 → Authentication 300 → RateLimit 400 → 自定义 → 方法路由 | 抛 `McpException`，返回 JSON-RPC 错误 |
| `ToolInterceptor`（每次 `tools/call`） | InputValidation 100 → Authorization 200 → Audit 300 → OutputValidation 400 → SecurityContext 500 → 自定义 → 执行工具 | 抛 `McpToolException`，返回 `isError` 结果 |

工具级拦截器拿到的 `ToolInvocation` 提供 `tool()`、原始参数 `arguments()`、`context()`（即 `McpCallContext`）、绑定后的 `input()` 和可在拦截器间传值的 `attributes()`。例如统计耗时：

```java
@Component
public class TimingInterceptor implements ToolInterceptor {   // com.yulinlin.data.mcp.server.tool.ToolInterceptor
    private static final Logger log = LoggerFactory.getLogger(TimingInterceptor.class);

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        long start = System.nanoTime();
        try { return chain.proceed(invocation); }
        finally { log.info("{} 耗时 {} ms", invocation.tool().name(), (System.nanoTime() - start) / 1_000_000); }
    }
}
```

需要排在某个内置拦截器之前时，覆盖 `order()`，取对应常量减一个小值（如 `ToolInterceptor.AUDIT - 10`）。不要绕过鉴权和审计。

## 授权：`McpAuthorizer`

整个模块只有这一个授权 SPI：**账号本身是否拥有某个权限**。令牌 scope 只负责收窄，两者都通过才允许。

```java
@Bean
McpAuthorizer mcpAuthorizer(PermissionService permissions) {
    return (account, permission) -> switch (permission.type()) {
        case "mcp" -> account.roles().contains("ai-user") || permission.action().equals("manage") && account.roles().contains("admin");
        case "tool" -> permissions.allowedTools(account.id()).contains(permission.id());
        case "data" -> permission.action().equals("read") && account.roles().contains("analyst");
        default -> false;   // host 等未知类型一律拒绝
    };
}
```

- `Permission` 是 `type:id:action` 三元组。框架用到的类型：`mcp:mcp:use` / `mcp:*:manage`（`Permission.MCP_USE` / `MCP_MANAGE`）、`tool:<工具名>:invoke`，以及工具按参数追加的 `data:<组>:read|write`、`host:<实例>:<动作>` 等。业务工具可以用 `@McpPermission` 定义自己的类型。
- **只读内存中的账号快照**（`Account` 的 `roles`、`permissions`、`source`），不要在这里查库；快照由 `AccountResolver` 加载，并按 `auth.token.cache-seconds` 缓存。
- 未知的类型或动作应当返回 `false`。

默认的 `RbacMcpAuthorizer` 读取账号权限码中以 `mcp:` 开头的部分，写法见[快速接入](integration.md#3-授予权限)。

## 认证方式：`McpAuthenticator`

用于接入 OAuth、SSO、网关签名等方式。多个认证器按 `@Order` 依次尝试，第一个返回非 null 的结果生效。

```java
@Component
public class GatewayAuthenticator implements McpAuthenticator {
    public String type() { return "gateway"; }

    public Credential authenticate(McpRequest request) {
        String user = verifiedGatewayUser(request);   // 业务自己校验网关签名；热路径，不要同步查库
        if (user == null) return null;                // 不是这种方式，交给下一个认证器
        return new Credential("gateway", "gw-" + user, "网关调用", user,
                McpScope.parse(List.of("@readonly")), Map.of("tenant", tenantOf(user)), 0);
    }
}
```

| 约定 | 说明 |
| --- | --- |
| 返回 null | 请求中没有本认证器能识别的凭证 |
| 抛 `McpException(401)` | 能识别，但凭证无效 |
| `type()` | 稳定的类型标识，写入 `Credential.type()` |
| `refresh(credential)` | 延迟执行前重新确认凭证，默认原样返回；失效时返回 null |

`Credential` 的字段：`type`、`id`（审计和任务归属使用）、`name`、`accountId`、`scope`（[写法](tokens.md#范围scope)）、`attributes`、`rateLimit`。不论使用哪种认证器，框架都会统一执行：全局开关、`AccountResolver.load`、`mcp:use`、限流、scope 和 `McpAuthorizer` 校验。

## 存储

不引入 `mcp-store-orm` 时由应用提供存储 Bean。所有实现都必须按 `application-id` 隔离数据，并且不能只靠单 JVM 锁保证并发安全（可能有多个实例）。

### `TokenStore`

| 方法 | 约定 |
| --- | --- |
| `initialize()` | 启动时调用，可以在这里建表 |
| `findById` / `findByKeyId` | 找不到返回 null |
| `list(query)` / `count(query)` | 按 `McpTokenQuery` 的 ownerId、status、keyword、分页过滤。`ACTIVE` 和 `EXPIRED` 要用 `query.now()` 结合 `expiresAt` 判断 |
| `listUpdatedSince(since, limit)` | `updatedAt >= since` 的令牌，按 `updatedAt` 升序，用于缓存增量加载 |
| `countUnrevoked(ownerId)` | 统计未撤销的数量 |
| `insert(token)` | `keyId` 冲突时抛异常 |
| `update(token, expectedVersion)` | 乐观锁：只有库中 version 等于 expectedVersion 时才写入，返回是否成功。不能覆盖 `lastUsedAt` / `lastUsedIp` |
| `markUsed(id, at, ip)` | 只更新使用信息：单调递增，每分钟最多一次；不改 version 和 `updatedAt` |
| `delete(id)` | 物理删除 |

### `SettingStore`、`IdempotencyStore`、`TaskStore`

- `SettingStore`：`get(key)` / `put(key, value)` 的键值存储，`get` 必须读到其他实例已提交的变更。
- `IdempotencyStore`：`claim(record)` 必须**原子**地占用 key，已存在时返回 `false`，不能用覆盖写模拟；`release(key)` 只删除尚未完成的占用；`deleteExpired(now)` 由 starter 每小时调用。
- `TaskStore`：`insert`、`find`、乐观锁 `update(task, expectedVersion)`、`list(accountId, state, page, size)`（按 `createdAt` 倒序）、`deleteFinishedBefore(cutoff, finishedStates)`。

### 契约测试

`mcp-api` 以 test-jar 发布了契约测试基类，自己的实现继承后与框架实现跑同一组用例：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-api</artifactId>
    <version>4.0</version>
    <type>test-jar</type>
    <scope>test</scope>
</dependency>
```

```java
class RedisTokenStoreTest extends TokenStoreContract {
    @Override protected TokenStore store(String applicationId) { return new RedisTokenStore(redis, applicationId); }
}
```

可用的基类：`TokenStoreContract`、`SettingStoreContract`、`IdempotencyStoreContract`（`store(applicationId)`），`AuditSinkContract`（`sink()`、`recorded()`），`PromptProviderContract`（`provider()`、`subject()`）。

## 审计

审计默认**不落库**：`LogAuditSink` 把每条记录写成一行 JSON，输出到 logger `yulinlin.mcp.audit`，交给应用的日志系统收集。只需要换个去向（数据库、消息队列、ELK）时实现 `AuditSink`：

```java
@Component
public class DbAuditSink implements AuditSink {
    private final AuditRepository repository;
    public DbAuditSink(AuditRepository repository) { this.repository = repository; }

    @Override public void begin(AuditRecord started) {
        repository.save(started);              // 写失败要抛异常，写工具就不会执行
    }
    @Override public void finish(AuditRecord finished, boolean begun) {
        repository.save(finished);             // 不要长时间阻塞；耗时写入自行异步
    }
}
```

| 时机 | 调用 |
| --- | --- |
| 写工具（`readOnly=false`） | 执行前同步 `begin`（抛异常 → 工具不执行，返回 `UNAVAILABLE`），结束后 `finish(record, true)` |
| 只读工具 | 只在结束后调用一次 `finish(record, false)` |
| 令牌管理操作 | `finish(record, false)`，`tool` 为 `token.issue`、`token.revoke` 等，见[令牌管理](tokens.md#管理操作审计) |

- `AuditRecord` 字段：`id`、`applicationId`、`credentialId`、`accountId`、`tool`、`state`（`STARTED` / `SUCCEEDED` / `FAILED`）、`target`、`startedAt`、`finishedAt`、`durationMs`、`errorCode`、`instanceId`、`requestId`。
- `target` 只放可展示的标识，由工具通过 `@McpAudit` 或 `ToolDefinition.auditFields(args)` 声明，见[业务工具](tools.md)。数据工具记录数据源组和命令开头，运维工具记录实例和命令原文。不要放入密码、令牌或文件内容。
- `finish` 的异常只记日志，不影响工具结果。`STARTED` 而没有结束记录表示结果未确认，不能据此自动重试写操作。

需要在管理页面查看审计时，再实现 `AuditQuery`：

```java
@Bean
AuditQuery auditQuery(AuditRepository repository) {
    return criteria -> repository.search(criteria);   // AuditCriteria：credentialId、accountId、tool、from、to、page、size，按 startedAt 倒序
}
```

有 `AuditQuery` Bean 时，管理接口会注册 `GET /api/mcp/audit` 和 `GET /api/mcp/credentials/{id}/usage`，见[令牌管理](tokens.md#管理接口)。

## 多实例

- `InvalidationBus`：令牌、开关、账号快照修改后广播失效（主题 `mcp.token`、`mcp.setting`、`mcp.account`）。默认只通知本实例，其他实例最多延迟 `auth.token.cache-seconds`。基于 Redis Pub/Sub 等实现后可以立即生效；`publish` 失败不得抛异常。
- `RateLimiter`：`acquire(key, permitsPerMinute)` 返回 `Decision(allowed, retryAfterMs)`。默认按单实例计数，需要全局限流时用共享存储实现。
- `TaskLease`：任务租约（实验性），`acquire(taskId, owner, ttl)` / `release`。

## 管理接口防护：`McpManagementGuard`

`checkRead(request)` 和 `checkWrite(request)` 分别在管理接口的读、写请求前调用。覆盖时应当保留 Origin 校验，再追加自己的规则；不能只校验固定请求头而忽略 Origin。
