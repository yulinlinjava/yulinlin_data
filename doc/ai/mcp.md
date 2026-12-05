# yulinlin-data AI 指南：MCP 接入

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「MCP 接入」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上，暂不支持 Boot 4）、制品 3.0。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [MCP 快速接入](#ai-mcp-integration)
- [MCP 业务工具](#ai-mcp-tools)
- [MCP 令牌管理](#ai-mcp-tokens)
- [MCP AI 运维](#ai-mcp-ops)
- [MCP 数据工具](#ai-mcp-data)
- [MCP 配置与系统工具](#ai-mcp-configuration)
- [MCP 扩展点](#ai-mcp-extension)

其他主题在同一目录：[快速开始](start.md)、[数据源](datasources.md)、[ORM 开发](orm.md)、[关联与事务](relations.md)、[批量与同步](write-sync.md)、[缓存](cache.md)、[接口安全](security.md)、[MCP 接入](mcp.md)、[常用工具](tools.md)、[项目实践](practice.md)。

---

<a id="ai-start-ai-rules"></a>
<!-- source: doc/start/ai-rules.md -->
<a id="ai-start-ai-rules-ai-使用规则"></a>
## AI 使用规则

[文档首页](../README.md) / [快速开始](../start/README.md)

AI 用本框架写业务代码前先读本页。这里只列硬性规则，细节和示例看各小专题；规则与小专题冲突时以小专题为准，并反馈给维护者修正本页。

<a id="ai-start-ai-rules-本页导航"></a>
### 本页导航

- [通用](#ai-start-ai-rules-通用)
- [Schema 与类型](#ai-start-ai-rules-schema-与类型)
- [事务、同步与缓存](#ai-start-ai-rules-事务同步与缓存)
- [登录与用户](#ai-start-ai-rules-登录与用户)
- [客户端 IP 与限流](#ai-start-ai-rules-客户端-ip-与限流)
- [登录防爆破](#ai-start-ai-rules-登录防爆破)
- [接口加密](#ai-start-ai-rules-接口加密)

<a id="ai-start-ai-rules-通用"></a>
### 通用

- 环境：JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上），制品 3.0；暂不支持 Spring Boot 4。
- 本框架**不是** MyBatis-Plus、JPA 或 Spring Data，不能套用它们的接口和注解。
- **必须**只使用源码或小专题中确认过的包名、方法签名和配置项；**禁止**按名称猜测发明 API。
- 生成代码前先确认：表结构、实体基类、主键/where 条件、会话 group、事务边界、目标数据库。
- SQL 参数键使用裸名，SQL 文本里写 `#{name}`；原始 SQL **不会**跨数据库自动翻译。
- 文档只描述当前行为；标为 `@Deprecated` 的类和方法不要使用。
- 没有实际执行过的编译、测试，**不能**写成“已通过”。

<a id="ai-start-ai-rules-schema-与类型"></a>
### Schema 与类型

- 表结构通过启动扫描和显式 `autoSchema=true` 参与；一张物理表只能有一个完整结构的拥有者。
- 字符串主键默认 32 字符，显式长度按注解。
- 修改已有列的类型默认关闭，需要人工确认后才能开启。

<a id="ai-start-ai-rules-事务同步与缓存"></a>
### 事务、同步与缓存

- 多库、多连接事务是本地协调，**不是**分布式原子提交；代理遵循路由事务和原线程。
- 全量同步要求业务停写并排空队列；内存增量同步**不保证**可靠交付。
- 业务缓存（`CacheClient`）与 ORM 查询缓存的 namespace **不能**混用；失效、序列化和跨节点语义按[缓存专题](../cache/README.md)。

<a id="ai-start-ai-rules-登录与用户"></a>
### 登录与用户

- JWT（无状态）与 Sa-Token（有状态）**只能选一个**；已有 Spring 认证体系需要先完成接入，不能假设引入模块就支持统一登录。
- 登录统一调用 `login(LoginRequest)`，内置 `PasswordLogin`、`ApiKeyLogin`、`UserIdLogin`，设备省略时为 `default`；也可以自定义参数类。
- 每种参数类对应一个 `LoginAuthenticator<T>` Bean：`requestType` 精确匹配，`name` 作为 authType。名称或类型重复会启动失败，未注册的类型直接拒绝，不降级。
- `LoginAuthenticator.authenticate` 校验凭证和账号状态；`UserStore.load` 按稳定 userId 加载用户。两者可以由同一个 Bean 实现。
- **禁止**认证器递归调用登录入口；**禁止**把密码、API Key 放进用户 DTO。
- `UserIdLogin` 只供上游已验证身份的服务端使用，**禁止**开放成“传任意用户 ID 即可登录”的接口。
- JWT 注销不会撤销已签发的 Token；JWT 必须签名携带 deviceType 和 authType。Sa-Token 注销会使当前凭证失效，重启后保留登录需要配置持久化。
- 外部身份没有可信来源时 authType 为 null，不要猜测；会话登录可以没有可返回的 Token。
- 只选一个登录模块；自定义 `LoginInterceptor` Bean 会自动替换默认拦截器，没有启用开关。

<a id="ai-start-ai-rules-客户端-ip-与限流"></a>
### 客户端 IP 与限流

- 限流、黑名单和登录防爆破共用 `IpResolver` Bean。默认只用 TCP 连接地址；只有 `yulinlin.security.limit.trusted-proxies`（默认为空）里的代理连过来时，才从右往左解析 `X-Forwarded-For`。
- 部署在 Nginx、网关、SLB 之后**必须**配置 `trusted-proxies`，否则所有请求都按代理 IP 计数。
- **不要**同时开启 `server.forward-headers-strategy=native` 或 `framework`。
- 业务需要客户端 IP 时注入 `IpResolver`；**禁止**手动读 `X-Forwarded-For` 第一项，**禁止**用不校验代理的 `RequestUtil.getIp()` 做安全判断。
- 限流计数时 IPv6 按 /64 合并。
- 详见[限流与 IP 黑名单](security.md#ai-security-rate-limit-client-ip)。

<a id="ai-start-ai-rules-登录防爆破"></a>
### 登录防爆破

- 默认开启，作用于所有 `login(LoginRequest)`，`UserIdLogin` 除外：同一账号 + IP 失败 5 次、同一 IP 失败 20 次，锁定 15 分钟。配置在 `yulinlin.security.login-guard.*`。
- 认证器只需抛 `LoginException` 或返回 null 表示拒绝；**不要**在认证器里自己写失败计数。基础设施异常不计数。
- 锁定时抛 `LoginLockedException`（`LoginException` 的子类），Web 层应返回 429 和 `Retry-After`。
- 自定义登录参数（短信、邮箱等）**必须**重写 `principal()` 返回手机号或邮箱，否则只按 IP 计数；`principal()` **不能**返回凭证。
- 默认计数在单机内存；多实例需要严格共享时提供 `LoginAttemptGuard` Bean。详见[登录防爆破](security.md#ai-security-login-guard)。

<a id="ai-start-ai-rules-接口加密"></a>
### 接口加密

- 优先使用自定义 `CryptoCodec` Bean，它不要求 AES 密钥；没有自定义实现时才按 `crypto.devices` 创建设备 AES。两者都没有时不处理请求和响应，JWT 密钥不会触发报文加密。
- 默认 AES 配置必须合法，并且包含 `unknown` 设备。
- 存在 Codec 时，没有注解的接口也参与加解密：
  - `enabled=true`：全局要求密文请求、返回加密响应；
  - `ApiCrypto(false)`：该接口兼容明文请求、返回明文，方法上的注解优先于类；
  - `enabled=false`：所有接口兼容解密、返回明文，**不是**完全关闭。
- `exclude-paths` 优先级最高；文件、监控、不走本协议的回调等**必须**排除。
- 没有 Codec 时注解不会强制加密。`CryptoCodec` 只处理字节与文本密文，不负责 JSON 或 `R` 包装；默认 AES 的 Base64 修正规则不作用于自定义密文。

---

下一步：阅读[模块选择与版本](#ai-start-modules)，再按任务选择小专题。

---

<a id="ai-start-modules"></a>
<!-- source: doc/start/modules.md -->
<a id="ai-start-modules-模块选择与版本"></a>
## 模块选择与版本

[文档首页](../README.md) / [快速开始](../start/README.md)

先确定需要引入的模块；业务不依赖 admin 示例模块。

**环境要求**：JDK 25+，Spring Boot 3.5.x（建议 3.5.5 以上）。业务用哪个 3.5.x 补丁版本都可以，Spring、Jackson 等依赖版本以业务项目自己的 Boot 为准，不需要为了引入框架改 Boot 版本。暂不支持 Spring Boot 4（Jackson 3、Spring 7），后续以框架 4.0 版本单独支持。

<a id="ai-start-modules-本页导航"></a>
### 本页导航

- [模块选择](#ai-start-modules-模块选择)

<a id="ai-start-modules-模块选择"></a>
### 模块选择

| 使用场景 | 依赖 |
| --- | --- |
| Spring Boot 和 MySQL ORM | `com.yulinlin:starter:3.0` + `com.yulinlin:mysql:3.0` |
| Spring Boot 和 SQLite ORM | starter + sqlite |
| Spring Boot 和 H2 本地 ORM | starter + h2 |
| Spring Boot 和 PostgreSQL ORM | postgresql；需要便利模型门面时再加 common 或 starter |
| Elasticsearch 检索 | starter + elasticsearch；没有事务，在 ORM 事务内直接执行，见 [Elasticsearch](datasources.md#ai-datasources-elasticsearch) |
| HTTP 工具 | core，starter 已传递引入 |
| 反射、深克隆、JSON | lang |
| JSON 接口请求/响应加密、限流、权限协议 | security；Web 能力需要 Spring MVC，独立于 ORM 数据库模块 |
| 用户登录与请求身份恢复 | security-jwt（无状态）或 security-sa-token（有状态）二选一，自动依赖 security；业务提供 UserStore，见[安全选型与扩展](security.md#ai-security-modules-jwt-与-sa-token-如何选择) |
| 慢数据库操作与内置管理页面 | monitor；依赖公共 JDBC 执行入口和 Spring MVC |
| 外部 AI 调用业务工具（`@McpTool`）、令牌管理 | mcp；复用 security 和 starter，默认关闭，本身不带工具，见 [MCP 接入](#ai-mcp-integration) |
| 外部 AI 运维服务器（命令、sh 脚本、进程、服务器信息） | mcp + mcp-ops；引入后仍需打开 `yulinlin.mcp.command.enabled` 等开关，见 [AI 运维](#ai-mcp-ops) |
| 外部 AI 读取项目数据（JDBC / ES）、修改数据 | mcp + mcp-data；配置 `yulinlin.mcp.data.read`，见 [数据工具](#ai-mcp-data) |
| 外部 AI 在服务端做 JavaScript 数据分析 | 再加 mcp-script（依赖 mcp-data，带 GraalJS），见 [数据工具](#ai-mcp-data-data-analyze) |
| 增量同步 / MySQL、PostgreSQL 全量续传 | data-sync + 源/目标数据库模块；默认关闭，依赖公共 jdbc，不自带数据库驱动和 Web 页面 |
| 缓存公共协议与 `CacheClient` | cache-core；由 core 和具体缓存 Provider 传递引入，业务通常不需要单独声明 |
| 可选查询缓存 | cache-caffeine、cache-ehcache、cache-redis 可共存；单实现自动选择，多个实现用 yulinlin.cache.default 指定 ORM 默认缓存，客户端可指定名称 |
| 实体基类、Model Wrapper、树和 ID | common |
| 示例或基准 | admin，不作为业务依赖 |

框架不提供 MongoDB 模块；文档型数据建议使用 PostgreSQL 的 jsonb 整字段存储，见 [PostgreSQL JSON 整字段存储](datasources.md#ai-datasources-postgresql-json-整字段存储)。

依赖应来自团队制品仓库或同一份源码的发布产物，不假设已发布 Maven Central。同组模块保持相同版本和构建来源。Lombok 示例需要业务项目提供 Lombok 与注解处理；不使用它时手写 getter/setter。

core 同时包含 ORM 自动配置，不是独立的纯 HTTP starter。只使用公共 JDBC Session 时，数据库模块不强制依赖 common/starter。

---

下一步：返回[快速开始主题目录](../start/README.md)按需选择相关专题。

---

<a id="ai-mcp-integration"></a>
<!-- source: doc/mcp/integration.md -->
<a id="ai-mcp-integration-mcp-快速接入"></a>
## MCP 快速接入

[文档首页](../README.md) / [MCP](../mcp/README.md)

业务项目引入 MCP、做一些配置，外部 AI 就能通过 MCP 调用这个应用。先选场景：

| 想让 AI 做什么 | 引入 | 读完本页后再读 |
| --- | --- | --- |
| 调用业务方法（查订单、改状态等） | `mcp` | [业务工具](#ai-mcp-tools) |
| 运维这台服务器：执行命令和 sh 脚本、看进程、看服务器信息 | `mcp` + `mcp-ops` | [AI 运维](#ai-mcp-ops) |
| 读取项目数据（JDBC / ES）、修改数据 | `mcp` + `mcp-data` | [数据工具](#ai-mcp-data) |
| 在服务端做大数据量、跨表跨库的分析 | `mcp` + `mcp-data` + `mcp-script` | [数据工具](#ai-mcp-data-data-analyze) |

三类能力可以同时引入。核心模块 `mcp` 本身不带任何工具，工具都来自你写的 `@McpTool` 或上面的可选模块。

无论哪个场景，都先按顺序完成以下 8 步。前 6 步是代码和配置，后 2 步是运行时操作。

<a id="ai-mcp-integration-前提"></a>
### 前提

- JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上）、框架 3.0。业务用哪个 3.5.x 都可以，不需要为了 MCP 改 Boot 版本；暂不支持 Boot 4。
- 应用已经选好登录模块（JWT 或 Sa-Token，或自定义 `ISecurityManager`），并提供了 `UserStore`。见[安全模块选型](security.md#ai-security-modules)。
- 应用已经接入至少一个 ORM 数据源，用于默认存储。没有数据源时，需要自行实现 `McpStore` 和 `McpTokenStore`，见[扩展点](#ai-mcp-extension)。

<a id="ai-mcp-integration-1-引入依赖"></a>
### 1. 引入依赖

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>mcp</artifactId>
    <version>3.0</version>
</dependency>
```

模块依赖公共的 `security` 和 `starter`，不会选择具体的登录实现。

按场景再加 `mcp-ops`、`mcp-data`、`mcp-script`（同一版本），各自的配置见对应文档。

<a id="ai-mcp-integration-2-最小配置"></a>
### 2. 最小配置

```yaml
yulinlin:
  mcp:
    enabled: true              # 只控制模块是否装配
    application-id: my-service # 必填，稳定不变，1–64 位字母、数字、_、-
    group: h2                  # 存放 MCP 自身数据（开关、令牌、审计）的 JDBC 数据源组；只有一个数据源时可省略
```

- `enabled: true` 只表示注册 Bean。还有一个**运行开关**保存在数据库里，新库默认是关闭的，需要在第 7 步打开。
- `application-id` 用来隔离数据，改了就相当于换了一套空数据（令牌、开关、任务都看不到了）。
- 启动时会自动建两张表：`yulinlin_mcp_record`（开关、任务、审计）和 `yulinlin_mcp_token`（令牌）。

全部配置项见[配置](#ai-mcp-configuration-完整配置)。

<a id="ai-mcp-integration-3-提供权限策略必须"></a>
### 3. 提供权限策略（必须）

```java
import com.yulinlin.mcp.auth.McpAccessPolicy;
import com.yulinlin.security.auth.IUserDetails;
import org.springframework.context.annotation.Bean;

@Bean
McpAccessPolicy mcpAccessPolicy() {
    return new McpAccessPolicy() {
        @Override public boolean canUse(IUserDetails user) {
            return user.hasPermission("mcp:use");
        }
        @Override public boolean canManage(IUserDetails user) {
            return user.hasPermission("mcp:manage");
        }
        @Override public boolean canInvoke(IUserDetails user, String toolName) {
            return user.hasPermission("mcp:tool:" + toolName);
        }
    };
}
```

权限名称完全由业务决定，框架没有默认放行，也没有超级管理员特判。

| 判断 | 作用 |
| --- | --- |
| `canUse(user)` | 账号能否使用 MCP。签发令牌时、每次外部请求、后台任务启动前都会检查令牌**所属账号** |
| `canManage(user)` | 启停 MCP、管理所有人的令牌、为他人签发、设置令牌 `attributes`、查看任务和审计 |
| `canInvoke(user, tool)` | 能否调用某个工具。`tools/list` 过滤和 `tools/call` 执行前都会检查 |

三个判断互相独立：

- `canManage` 不包含 `canUse` 或 `canInvoke`。只有管理权限的账号可以管理令牌、暂停 MCP，但给自己签发令牌仍然需要 `canUse`。
- 一次工具调用的实际权限是 **令牌所属账号当前的 `canInvoke` ∩ 令牌的 scope**。管理员身份也不能越过令牌的 scope。
- `canInvoke` 不代替数据权限。工具内部仍要按业务规则判断能访问哪些数据。

<a id="ai-mcp-integration-4-账号映射按需"></a>
### 4. 账号映射（按需）

默认的 `McpIdentityProvider` 直接调用 `UserStore.load(accountId)`，令牌归属记录的是 `IUserDetails.getUserId()`。

如果用户 ID 可能变化（例如登录 ID 跟着用户名或密码变），需要提供稳定的账号映射：

```java
@Bean
McpIdentityProvider mcpIdentityProvider(AccountService accounts) {
    return new McpIdentityProvider() {
        @Override public String accountId(IUserDetails user) {
            return accounts.stableAccountId(user.getUserId());
        }
        @Override public IUserDetails load(String accountId) {
            return accounts.loadEnabledUser(accountId); // 禁用或不存在时返回 null
        }
    };
}
```

账号被禁用或删除时，`load` 必须返回 null，这样该账号的令牌会立即失效。

<a id="ai-mcp-integration-5-放行-mcp-入口"></a>
### 5. 放行 `/mcp` 入口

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

<a id="ai-mcp-integration-6-注册业务工具"></a>
### 6. 注册业务工具

给 Spring Bean 的方法加 `@McpTool`：

```java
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

DTO 写法、上下文参数、Schema 规则等详见[业务工具](#ai-mcp-tools)。

如果希望 AI 直接读取项目数据（JDBC、Elasticsearch）或在服务端做数据分析，可以开启数据工具，配置 `yulinlin.mcp.data.read: ["*"]` 即可，见 [数据工具](#ai-mcp-data)。

<a id="ai-mcp-integration-7-启用并签发令牌运行时"></a>
### 7. 启用并签发令牌（运行时）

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

响应里的 `data.token` 就是令牌明文，**只返回这一次**。完整接口和参数见[令牌管理](#ai-mcp-tokens-管理接口)。

<a id="ai-mcp-integration-8-配置外部客户端"></a>
### 8. 配置外部客户端

客户端连接地址为 `https://你的域名/mcp`，并需要配置请求头：

```http
Authorization: Bearer ylmcp_xxxxxxxxxxxx_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
```

客户端必须支持自定义 Bearer 请求头。目前不支持 OAuth 自动发现，只支持 OAuth 的客户端暂时无法直接接入。协议细节见[客户端协议](#ai-mcp-configuration-客户端协议)。

<a id="ai-mcp-integration-接入检查清单"></a>
### 接入检查清单

- [ ] 依赖版本与应用一致（3.0）
- [ ] 配置了 `enabled`、稳定的 `application-id`；多数据源时配置了 `group`
- [ ] 提供了 `McpAccessPolicy` Bean，三个判断各自独立
- [ ] 用户 ID 不稳定时提供了 `McpIdentityProvider`
- [ ] 只放行了 `/mcp`，`/api/mcp/**` 仍然需要登录和 CSRF
- [ ] 业务全局异常处理里映射了 `McpException` 和 `IllegalArgumentException`（见[响应与错误格式](#ai-mcp-tokens-response-format)）
- [ ] 每个工具内部都做了数据权限判断
- [ ] 只引入需要的可选模块；引入 `mcp-ops` 时只在需要的机器上打开命令开关，并按[安全建议](#ai-mcp-ops-安全建议)使用专门的系统账号和运维令牌
- [ ] 运行开关已打开，令牌已签发，客户端已配置

---

<a id="ai-mcp-tools"></a>
<!-- source: doc/mcp/tools.md -->
<a id="ai-mcp-tools-mcp-业务工具"></a>
## MCP 业务工具

[文档首页](../README.md) / [MCP](../mcp/README.md)

外部 AI 只能看到 `tools/list` 返回的工具定义：名称、说明、`inputSchema`、`outputSchema`。它读不到项目文档、Java 注释或 Swagger 页面，所以**工具和字段的说明必须写进注解或 Schema 里**。

推荐用 `@McpTool` 注册工具。只有动态结构或特殊序列化的场景，才需要用[显式注册](#ai-mcp-tools-显式注册)。

<a id="ai-mcp-tools-用注解注册"></a>
### 用注解注册

给 Spring 单例 Bean 的 public 方法加 `@McpTool`，用 Java DTO 定义参数和返回值，用 `@Schema` 写字段说明：

```java
import com.yulinlin.mcp.tool.McpTool;
import com.yulinlin.security.auth.SecurityContext;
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
- 工具在令牌**所属账号**的身份下执行，`SecurityContext.getUserId()` 返回的就是这个账号。调用结束或抛异常后身份会恢复，不会创建网页会话，也不会传给子线程。
- 调用经过 Spring 代理，所以事务、AOP 拦截器照常生效。

<a id="ai-mcp-tools-mcptool-属性"></a>
#### `@McpTool` 属性

| 属性 | 说明 |
| --- | --- |
| `name` | 工具名，1–128 位字母、数字或 `_.-`，全局唯一，重复会导致启动失败。建议用 `业务.动作` 或 `业务_动作` 风格，方便令牌按前缀授权（如 `order.*`） |
| `description` | 必填。写清楚工具做什么、什么时候用、会不会修改数据、结果里的 id 接下来传给哪个工具 |
| `readOnly` | 默认 false。为 true 时可以被令牌范围 `@readonly` 覆盖。它只是提示，不代替服务端授权 |

<a id="ai-mcp-tools-方法签名"></a>
#### 方法签名

方法最多接收两个参数：

- **一个请求 DTO**（可选）：参数 Schema 由它生成。
- **一个 `McpCallContext`**（可选）：框架会自动注入，不会出现在参数 Schema 里。

```java
@McpTool(name = "file.list", description = "列出目录下的文件", readOnly = true)
public List<FileItem> list(ListRequest request, McpCallContext context) {
    String root = context.attribute("file.root");   // 令牌上的业务属性
    if (root == null) throw new IllegalArgumentException("该令牌未授权任何目录");
    return files.list(root, request.path());
}
```

无参方法、只有 `McpCallContext` 的方法，以及返回 `void` 的方法都支持。

<a id="ai-mcp-tools-mcpcallcontext"></a>
#### `McpCallContext`

| 方法 | 说明 |
| --- | --- |
| `principal()` | 调用方身份：`type`、`credentialId`、`name`、`accountId`、`scope`、`attributes` |
| `credentialId()` | 令牌 id（或其他认证方式的凭证 id） |
| `user()` | 令牌所属账号，已经通过 `canUse` 校验 |
| `attribute(key)` / `attributes()` | 令牌上的业务属性，由管理员签发时设置，框架只透传不解释 |
| `requestId()` | 本次请求的追踪 id（与 `command_execute` 的幂等 `requestId` 无关） |
| `McpCallContext.current()` | 静态方法，在工具调用链里的任意位置获取当前上下文；不在工具调用中时返回 null |

`attributes` 适合做数据范围限制，例如租户、目录、项目，用法见[业务属性](#ai-mcp-tokens-业务属性attributes)。约定一个键名，在工具中读取并校验即可。缺少属性时应当拒绝，而不是放开全部数据。

<a id="ai-mcp-tools-自动生成-schema-的规则"></a>
### 自动生成 Schema 的规则

| 来源 | 自动处理 |
| --- | --- |
| 普通 JavaBean / record | 按 Jackson 可读写属性生成字段，支持 getter/setter 和 record |
| 嵌套、递归 DTO，`List<Item>`、`Page<Item>`，`Map<String, 明确类型>` | 保留具体泛型，生成嵌套结构或本地 `$defs` / `$ref`；也支持已绑定类型的泛型父类方法 |
| `@JsonProperty`、`@JsonIgnore` | 沿用 JSON 字段名和忽略规则；命名策略跟随应用的 ObjectMapper |
| `@Schema` | description、title、example/examples、defaultValue、allowableValues、required/requiredMode、nullable、数值范围、字符串长度、pattern、format、deprecated |
| Bean Validation | 请求 DTO 自动校验，不需要 `@Validated`；嵌套对象需要 `@Valid` |

- `@NotNull`、`@NotBlank`、`@NotEmpty` 会生成必填。`@Size`、`@Min`、`@Max`、`@DecimalMin`、`@DecimalMax` 等会转换成 Schema 约束。只使用 Default 校验组。
- 引用类型字段默认允许 null，基本类型不允许 null。
- `@Schema(defaultValue=...)` 只是说明，不会自动填值，默认行为要在代码里实现。
- 字段的业务含义必须自己写 `description`，框架不会猜。

**不支持**以下类型，遇到会启动失败，不会静默发布任意结构：

动态 `Object`、值类型不明的 Map、非 String 键的 Map、`JsonNode`、原始集合、未绑定泛型、抽象或多态 DTO、`Optional`、异步返回、`byte[]`、日期等特殊类型。

日期可以用格式明确的 String 或毫秒 Long 表示；异步操作可以返回一个业务任务 DTO。

<a id="ai-mcp-tools-发现范围"></a>
#### 发现范围

- 只扫描 Spring **单例** Bean，不扫描 prototype、request、session 作用域的 Bean。
- 不会自动暴露 Controller 或 Service 的所有方法，只注册加了 `@McpTool` 的方法。
- 使用 JDK 动态代理的 Bean，工具方法必须声明在接口上，否则启动时会报错提示。

<a id="ai-mcp-tools-写好说明"></a>
### 写好说明

AI 完全依靠 Schema 理解工具，说明写得越清楚，调用越准确：

- **工具说明**：做什么、何时用、是否修改数据、后续要调用哪个工具。
- **输入字段**：含义、单位、范围、是否必填、省略时的默认行为、示例。
- **输出字段**：含义、类型、单位，null 或缺省代表什么。
- **枚举和关联**：每个状态值的含义；返回的 id 应该传给哪个工具。

<a id="ai-mcp-tools-显式注册"></a>
### 显式注册

需要手写完整 Schema 时（动态结构、特殊序列化、复杂的 OpenAPI 组合），注册 `McpToolProvider` Bean。同名工具与 `@McpTool` 冲突时启动报错。

```java
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.mcp.tool.McpToolDefinition;
import com.yulinlin.mcp.tool.McpToolProvider;
import java.util.List;
import org.springframework.context.annotation.Bean;

@Bean
McpToolProvider orderTools(ObjectMapper json, OrderService orders) throws Exception {
    var input = json.readTree("""
        {
          "type": "object",
          "description": "订单查询参数。",
          "properties": {
            "id": {"type": "string", "description": "业务订单编号。", "minLength": 1, "maxLength": 64}
          },
          "required": ["id"],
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
    return () -> List.of(new McpToolDefinition(
        "order_query", "按订单编号查询当前用户可以访问的订单", input, output, true,
        (context, args) -> orders.findVisible(context.user().getUserId(), args.get("id").asText())
    ));
}
```

- 参数按 JSON Schema Draft 2020-12 校验，支持嵌套、数组、`$defs` / 本地 `$ref`、组合条件，不加载远程 Schema。
- 是否拒绝未知字段由 `additionalProperties` 决定。
- `outputSchema` 描述的是**完整的** `{"data": ..., "warning": ...}` 对象，不只是 data 部分。输出校验发生在业务执行之后，校验失败不代表业务已回滚，客户端不应自动重试写操作。
- 也可以使用不带 outputSchema 的构造器，但 AI 就无法知道返回字段的含义。
- 可以覆盖 `instructions(Set<String> visibleTools)`，给连接时的 [instructions](#ai-mcp-configuration-服务说明instructions) 补充一段使用说明。参数是当前令牌能看到的工具名；本 Provider 的工具一个都不可见时返回 null，避免 AI 读到讲自己用不了的工具的说明。mcp-ops、mcp-data 就是这样提供各自说明的。

<a id="ai-mcp-tools-调用结果"></a>
### 调用结果

| 情况 | 返回 |
| --- | --- |
| 成功 | `result.structuredContent.data` 为返回值，`result.content` 同时给出 JSON 文本；审计保存失败时附带 `warning` |
| 参数不符合 Schema、未知工具 | JSON-RPC error `-32602` |
| 没有工具权限（scope 或 `canInvoke`） | HTTP 403，error `-32003` |
| 业务抛异常 | `result.isError: true`。`IllegalArgumentException`、`McpException`、`IOException` 的消息会返回给 AI，其他异常只返回通用提示 |
| 审计存储不可用 | HTTP 500，工具不会执行 |

给 AI 看的错误信息应该说明原因和下一步怎么做，不要包含内部堆栈或敏感数据。

---

<a id="ai-mcp-tokens"></a>
<!-- source: doc/mcp/tokens.md -->
<a id="ai-mcp-tokens-mcp-令牌管理"></a>
## MCP 令牌管理

[文档首页](../README.md) / [MCP](../mcp/README.md)

外部 AI 客户端通过令牌调用 MCP。模块提供签发、修改、轮换、禁用、启用、撤销、删除，并支持工具范围、业务属性、IP 白名单和限流。认证方式可扩展，静态令牌只是默认实现。

<a id="ai-mcp-tokens-令牌格式与存储"></a>
### 令牌格式与存储

```
ylmcp_{keyId}_{secret}
       │       └─ 32 字节随机数（base64url，43 位），只保存 SHA-256
       └─ 12 位小写字母数字，明文保存，唯一索引
```

认证时先按 `keyId` 查找，再对 `secret` 计算 SHA-256，用常量时间比较。`keyId` 也用于界面展示，列表中显示为 `ylmcp_{keyId}_****`，令牌泄露时可以据此定位。明文只在签发和轮换的响应里出现一次。

默认表为 `yulinlin_mcp_token`，启动时由 ORM 自动建表，数据按 `application-id` 隔离。

<a id="ai-mcp-tokens-状态"></a>
### 状态

| 状态 | 说明 | 可执行操作 |
| --- | --- | --- |
| `ACTIVE` | 正常可用 | 修改、轮换、禁用、撤销 |
| `DISABLED` | 暂停，认证返回 401 | 启用、修改、轮换、撤销 |
| `EXPIRED` | 计算状态：`ACTIVE` 且已过期，不入库 | 修改 `expiresAt` 即可续期，也可撤销、删除 |
| `REVOKED` | 已撤销，不可恢复 | 只能删除 |

只有 `REVOKED` 和 `EXPIRED` 的令牌可以物理删除。

<a id="ai-mcp-tokens-配置"></a>
### 配置

```yaml
yulinlin:
  mcp:
    token:
      max-ttl-days: 0            # 非管理员签发/续期的最长有效天数；0 不限（允许永久）
      max-per-owner: 50          # 每个账号未撤销令牌上限；0 不限
      cache-seconds: 10          # 令牌全量内存缓存的刷新间隔；0 关闭，最大 300
      max-rotate-grace-seconds: 604800  # 轮换宽限期上限，最大 30 天
```

令牌数量通常很少，模块会把整张令牌表加载到内存，认证时不查库，不存在的 `keyId` 也不会打到数据库。每隔 `cache-seconds` 秒重新加载一次，本实例的修改会让下一次认证立即重新加载。多实例部署时，其他实例最多延迟 `cache-seconds` 才能看到禁用或撤销。需要立即生效时可以设为 0，代价是每次请求都按 `keyId` 查库。

<a id="ai-mcp-tokens-权限规则"></a>
### 权限规则

| 角色 | 能做什么 |
| --- | --- |
| 已登录用户 | 查看、签发、修改、轮换、禁用、启用、撤销、删除**自己的**令牌 |
| `canManage` | 管理所有人的令牌；为其他账号签发；设置 `attributes`；不受 `max-ttl-days` 限制 |

- 令牌所属账号必须通过 `canUse`，签发才会成功。
- 范围只能收窄：签发和修改时，范围里写明的工具名必须存在，并且所属账号要有 `canInvoke` 权限。每次调用时还会再次校验账号当前权限。
- 访问不属于自己的令牌时返回 404，不暴露令牌是否存在。

<a id="ai-mcp-tokens-范围scope"></a>
### 范围（scope）

| 写法 | 含义 |
| --- | --- |
| `*` 或省略 | 继承所属账号的全部工具权限 |
| `echo` | 精确工具名，与 `GET /api/mcp/tools` 返回的 `name` 完全一致 |
| `file.*` | 工具名前缀通配 |
| `@readonly` | 所有 `readOnly=true` 的工具 |
| `resource:...`、`prompt:...` | 预留，当前不参与判断 |

最终权限为 **所属账号当前权限 ∩ 范围**。`*` 不能和其他项混用，范围不能为空。`tools/list` 和 `tools/call` 都会按范围过滤，后台命令在提交和启动进程前也会重新检查。

**保存和返回的值就是上表的规范写法**，传什么读回什么。输入时也可以写带前缀的 `tool:echo`、`tool:file.*`，保存时会去掉 `tool:` 前缀，重复项会被去重。前端可以直接拿 `scope` 和 `GET /api/mcp/tools` 的 `name` 比较，不需要做任何转换：

- `["*"]`：全部工具
- 每一项都能在工具目录里找到：可以用勾选框编辑
- 包含 `*` 结尾的前缀、`@readonly` 或 `resource:` / `prompt:`：属于高级写法，勾选框无法完整表达

<a id="ai-mcp-tokens-业务属性attributes"></a>
### 业务属性（attributes）

`attributes` 是令牌上的键值对。框架只负责存储和透传，不解释其含义，由业务工具自行读取并限制数据范围：

```java
@McpTool(name = "file.list", description = "列出目录", readOnly = true)
public List<FileItem> list(ListRequest request, McpCallContext context) {
    String root = context.attribute("file.root");   // 例如 /项目A
    return files.list(root, request.path());
}
```

也可以在调用链深处通过 `McpCallContext.current()` 获取上下文。只有 `canManage` 可以设置或修改 `attributes`，防止普通用户给自己放宽数据范围。键名限 1–64 位字母、数字或 `_.:-`，值最多 1024 字符，最多 32 项。

<a id="ai-mcp-tokens-ip-白名单与限流"></a>
### IP 白名单与限流

- `allowedIps`：单个 IP 或 CIDR，支持 IPv4 和 IPv6，最多 32 项。空列表表示不限制。IP 取自 `request.getRemoteAddr()`，部署在反向代理后面时需要配置 `server.forward-headers-strategy`。
- `rateLimit`：每分钟最多调用次数，0 表示不限，按单实例计数。超出时返回 429。

<a id="ai-mcp-tokens-轮换"></a>
### 轮换

轮换会重新生成 `secret`，`keyId` 保持不变。`graceSeconds` 内旧令牌仍然可用，方便客户端平滑切换；传 0 表示旧令牌立即失效。撤销会让宽限期内的旧令牌一起失效。

<a id="ai-mcp-tokens-管理接口"></a>
### 管理接口

默认前缀为 `/api/mcp`，使用网页登录身份，返回 `R` 包装。写请求必须带 `X-MCP-Action: mcp-management`，并通过 Origin 和 HTTPS 校验。令牌相关响应都设置了 `Cache-Control: no-store`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/mcp` | `enabled`、`manager`、`canUse` |
| PUT | `/api/mcp` | `{"enabled":true}` 启用或暂停，要求 `canManage` |
| GET | `/api/mcp/tools` | 当前账号有权限的工具（`name`、`description`、`readOnly`），供选择范围 |
| GET | `/api/mcp/credentials?owner=&status=&keyword=&page=1&size=20` | 分页列表，返回 `{items, total, page, size}`。`status` 取 `ACTIVE`、`DISABLED`、`EXPIRED`、`REVOKED`；`keyword` 模糊匹配名称或精确匹配 keyId；非管理员只能查自己的 |
| GET | `/api/mcp/credentials/{id}` | 详情 |
| POST | `/api/mcp/credentials` | 签发，返回 `{credential, token}`，`token` 只出现这一次 |
| PATCH | `/api/mcp/credentials/{id}` | 修改 `name`、`remark`、`expiresAt`、`scope`、`attributes`、`allowedIps`、`rateLimit`；字段为 null 或不传表示不改。`ownerId` 签发后不能改 |
| POST | `/api/mcp/credentials/{id}/rotate` | `{"graceSeconds":3600}`，返回新 `token` |
| POST | `/api/mcp/credentials/{id}/disable` | 禁用 |
| POST | `/api/mcp/credentials/{id}/enable` | 启用 |
| POST | `/api/mcp/credentials/{id}/revoke` | 撤销，不可恢复 |
| DELETE | `/api/mcp/credentials/{id}` | 物理删除，只限已撤销或已过期 |
| GET | `/api/mcp/credentials/{id}/usage` | 该令牌最近 50 条工具调用（扫描最近 1000 条审计） |
| GET | `/api/mcp/audit?type=manage&page=1` | 管理审计；`type=call`（默认）为工具调用审计，要求 `canManage` |

签发：

```json
POST /api/mcp/credentials
{
  "name": "数据分析",
  "remark": "给 BI 助手用",
  "ownerId": null,
  "expiresAt": 1798732800000,
  "scope": ["@readonly", "order_query"],
  "attributes": {"tenant": "t_001"},
  "allowedIps": ["10.0.0.0/8"],
  "rateLimit": 120
}
```

`ownerId` 为空表示自己，只有管理员可以填写其他账号。`expiresAt` 为 null 或 0 表示永久，正数为毫秒时间戳，必须晚于当前时间。

修改：

```json
PATCH /api/mcp/credentials/{id}
{"expiresAt": 0, "allowedIps": []}
```

`expiresAt: 0` 改为永久，`allowedIps: []` 取消 IP 限制，`remark: ""` 清空备注。至少要提供一个字段。内容没有变化的修改不会产生事件和审计。

<a id="ai-mcp-tokens-response-format"></a>
<a id="ai-mcp-tokens-响应与错误格式"></a>
#### 响应与错误格式

所有管理接口都返回框架的 `R` 包装，业务数据在 `data` 里：

```json
{"code": 200, "ok": true, "msg": null, "data": { ... }, "crypt": false, "timestamp": 1764036000000}
```

**管理接口的异常由业务的全局异常处理负责**，框架不注册全局拦截器，报错格式和业务其他接口保持一致。框架只抛两类异常：

- `com.yulinlin.mcp.McpException`：带 `status()`（401、403、404、409、429），`getMessage()` 是可以展示给用户的原因；
- `IllegalArgumentException`：参数不合法，对应 400。

在业务已有的 `@RestControllerAdvice` 里加两个处理方法即可。同一个类里 Spring 会优先匹配更具体的异常类型，所以不会被兜底的 `Exception` 处理（例如“系统繁忙”）盖掉：

```java
import com.yulinlin.mcp.McpException;
import com.yulinlin.starter.domain.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(McpException.class)
    public ResponseEntity<R<?>> mcp(McpException e) {
        return ResponseEntity.status(e.status()).body(R.fail(e.status(), e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<R<?>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(R.fail(400, e.getMessage()));
    }

    // ……业务原有的兜底处理
}
```

如果业务的兜底处理写在另一个 `@RestControllerAdvice` 类里，并且设置了更高的 `@Order`，需要把上面两个方法放进同一个类，或者给它更高的优先级，否则仍会被兜底处理拦截。

按上面映射后，HTTP 状态码和 `code` 一致，`msg` 是可以直接展示给用户的原因：

| HTTP | 什么时候 |
| --- | --- |
| 400 | 参数不合法：工具名不存在、scope 写法错误、过期时间早于现在、超过 `max-ttl-days`、名称或备注过长、没有要修改的字段等 |
| 401 | 没有网页登录 |
| 403 | 没有权限：所属账号没有 `canUse`，或 scope 里有它没有 `canInvoke` 权限的工具；为他人签发、设置 `attributes`、启停 MCP、看审计需要 `canManage`；缺少 `X-MCP-Action` 请求头或 Origin 校验失败 |
| 404 | 令牌不存在，或者不属于当前账号（不区分这两种情况） |
| 409 | 并发修改冲突（重新读取后再改）；修改已撤销的令牌；删除还没撤销或过期的令牌 |
| 429 | 该账号未撤销的令牌数量已达 `max-per-owner` 上限 |

```json
{"code": 400, "ok": false, "msg": "未知工具: order_delete", "data": null}
```

<a id="ai-mcp-tokens-签发结果"></a>
#### 签发结果

`POST /api/mcp/credentials` 和 `POST .../rotate` 返回 `{credential, token}`。`token` 是令牌明文，**只出现这一次**，前端要提示用户立即复制，关掉就再也看不到了：

```json
{"code": 200, "ok": true, "data": {
  "credential": {"id": "9f2c...", "keyId": "k3x9ab12cd34", "display": "ylmcp_k3x9ab12cd34_****", "name": "数据分析", "status": "ACTIVE", "...": "..."},
  "token": "ylmcp_k3x9ab12cd34_Q2xhdWRlIGlzIGF3ZXNvbWUgYW5kIHNlY3VyZQ"
}}
```

返回的令牌信息（`McpTokenView`）不包含任何 hash：

```json
{
  "id": "...", "keyId": "k3x9...", "display": "ylmcp_k3x9..._****",
  "name": "数据分析", "remark": "", "ownerId": "u1", "issuerId": "admin",
  "status": "ACTIVE", "expiresAt": 0, "scope": ["@readonly"],
  "attributes": {}, "allowedIps": [], "rateLimit": 0,
  "createdAt": 0, "updatedAt": 0, "rotatedAt": 0, "previousExpiresAt": 0,
  "lastUsedAt": 0, "lastUsedIp": ""
}
```

<a id="ai-mcp-tokens-前端对接示例"></a>
#### 前端对接示例

管理接口用的是**网页登录身份**（和业务其他接口一样的登录 Token 或 Cookie），不是 MCP 令牌。写请求额外带 `X-MCP-Action: mcp-management`，并且从同源页面发出（跨域页面要把来源加进 `yulinlin.mcp.allowed-origins`）。

```js
// loginHeaders：业务现有的登录凭证，例如 {Authorization: 'Bearer <网页登录 token>'}
const api = (path, method = 'GET', body) => fetch('/api/mcp' + path, {
  method,
  headers: {
    ...loginHeaders,
    'Content-Type': 'application/json',
    ...(method === 'GET' ? {} : {'X-MCP-Action': 'mcp-management'}),
  },
  body: body ? JSON.stringify(body) : undefined,
}).then(r => r.json()).then(r => { if (!r.ok) throw new Error(r.msg); return r.data; });

// 1. 页面初始化：是否启用、当前账号是不是管理员、能不能用 MCP
const state = await api('');                         // {enabled, manager, canUse}

// 2. 签发弹窗：列出可授权的工具，供勾选 scope
const tools = await api('/tools');                   // [{name, description, readOnly}]

// 3. 签发，只展示一次明文
const issued = await api('/credentials', 'POST', {
  name: '运维助手', scope: ['command_execute', 'task_*', 'server_info'],
  expiresAt: Date.now() + 90 * 86400_000, allowedIps: ['10.0.0.0/8'],
});
showOnce(issued.token);

// 4. 列表、禁用、撤销
const page = await api('/credentials?page=1&size=20'); // {items, total, page, size}
await api(`/credentials/${issued.credential.id}/disable`, 'POST');
await api(`/credentials/${issued.credential.id}/revoke`, 'POST');
```

勾选框编辑 scope 的规则见上文[范围](#ai-mcp-tokens-范围scope)：`scope` 为 `["*"]` 表示全部；每一项都能在 `/tools` 里找到时可以用勾选框编辑；含前缀通配、`@readonly` 等写法时按高级写法展示。

不想自己写页面时，也可以用 curl 或 Postman 按上面的接口直接签发，拿到 `token` 配到 AI 客户端里即可。

<a id="ai-mcp-tokens-事件与管理审计"></a>
### 事件与管理审计

每次签发、修改、轮换、禁用、启用、撤销、删除都会发布 Spring 事件 `McpTokenEvent`，内容包括动作、操作后的令牌、操作人、IP、变化字段（`{字段: {from, to}}`）和时间。事件里不包含 token 或 hash。

默认的 `McpTokenAuditListener` 会把事件写入管理审计，可以通过 `/api/mcp/audit?type=manage` 查看，保留周期与调用审计相同。业务也可以自己监听这个事件，用来发通知、同步到其他系统等：

```java
@EventListener
public void onToken(McpTokenEvent event) {
    if (event.action() == McpTokenEvent.Action.ISSUE) notify(event.token().ownerId(), event.token().name());
}
```

事件处理失败只记录日志，不会回滚已完成的操作。

<a id="ai-mcp-tokens-java-调用"></a>
### Java 调用

```java
@Autowired McpTokenService tokens;

var actor = new McpTokenService.Actor(SecurityUtil.requireUser(), request.getRemoteAddr());
var issued = tokens.issue(actor, new McpTokenService.IssueRequest(
        "nightly-job", null, null, null, List.of("@readonly"), null, null, null));
String token = issued.token();          // 只返回这一次
tokens.rotate(actor, issued.credential().id(), 3600);
tokens.revoke(actor, issued.credential().id());
```

`Actor` 必须来自服务端认证，不能直接使用客户端提交的用户 ID。

<a id="ai-mcp-tokens-扩展"></a>
### 扩展

- 换存储：实现 `McpTokenStore`，见[令牌存储](#ai-mcp-extension-令牌存储mcptokenstore)。
- 增加 OAuth、SSO、网关签名等认证方式：实现 `McpAuthenticator`，见[认证方式](#ai-mcp-extension-认证方式mcpauthenticator)。
- 签发、撤销时发通知或同步：监听 `McpTokenEvent`，见[监听令牌事件](#ai-mcp-extension-监听令牌事件)。

---

<a id="ai-mcp-ops"></a>
<!-- source: doc/mcp/ops.md -->
<a id="ai-mcp-ops-mcp-ai-运维命令脚本与进程"></a>
## MCP AI 运维：命令、脚本与进程

[文档首页](../README.md) / [MCP](../mcp/README.md)

业务项目引入 `mcp-ops`，打开开关并签发令牌后，外部 AI（Claude、Cursor 等）就能通过 MCP 在这台服务器上执行命令和 sh 脚本、跟进后台任务、查看和停止进程、查看服务器信息，帮你排查和运维。

**执行权限等同于应用进程的系统账号，不是沙箱。** 拿到带 `command_execute` 的令牌，就等于拿到了这台机器上这个账号的 shell。开启前请先看完[安全建议](#ai-mcp-ops-安全建议)。

<a id="ai-mcp-ops-能做什么"></a>
### 能做什么

| 开关 | 工具 | 用途 |
| --- | --- | --- |
| `command.enabled` | `command_execute` | 用 shell 执行命令或多行脚本（如 `bash /opt/scripts/deploy.sh`），立即返回后台任务 |
| | `task_list`、`task_get`、`task_output`、`task_cancel` | 查看任务、读取输出、取消任务 |
| `process.enabled` | `process_list`、`process_stop` | 查看进程的 CPU、内存、启动参数；按身份停止进程 |
| `monitor.enabled` | `server_info` | 当前服务器 / 容器的系统、Java、CPU、内存、磁盘、网卡 |

这些工具都通过 `tools/list` 发布了完整的输入输出 Schema 和逐字段说明，连接时的 [instructions](#ai-mcp-configuration-服务说明instructions) 里也会按令牌能用的工具自动加上使用要点，AI 不需要读本文档就能用。

<a id="ai-mcp-ops-接入"></a>
### 接入

前提：已按[快速接入](#ai-mcp-integration)完成核心模块的接入（权限策略、放行 `/mcp`、管理接口可用）。

1. 引入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>mcp-ops</artifactId>
    <version>3.0</version>
</dependency>
```

2. 打开需要的开关。引入模块后仍需显式打开，默认全部关闭：

```yaml
yulinlin:
  mcp:
    enabled: true
    application-id: order-service
    instance-id: server-01          # 每台服务器必须不同，审计和任务按它区分机器
    command:
      enabled: true
      shell: /bin/bash
      default-timeout-seconds: 3600 # 0 不限时，最大 604800
      max-concurrent: 4             # 本机同时运行的命令数
      max-output-bytes: 8388608     # 每个任务最多保存 8 MiB 输出
      audit-command: true           # 审计记录命令原文（默认开）
    process:
      enabled: true
    monitor:
      enabled: true
    data-directory: ./mcp-data      # 命令输出文件目录
```

3. 在 `McpAccessPolicy.canInvoke` 中给运维账号开放这些工具，签发一个运维专用令牌，建议同时设置 IP 白名单：

```json
POST /api/mcp/credentials
{"name": "运维助手", "scope": ["command_execute", "task_*", "process_*", "server_info"], "allowedIps": ["10.0.0.0/8"]}
```

令牌范围写法见[令牌管理](#ai-mcp-tokens-范围scope)。`task_*` 是前缀通配，等价于 `task_list`、`task_get`、`task_output`、`task_cancel`。

4. 在 AI 客户端里配置这台服务器：地址 `https://<这台服务器>/mcp`，请求头 `Authorization: Bearer ylmcp_...`。

<a id="ai-mcp-ops-多台服务器"></a>
### 多台服务器

**每台服务器单独配置一个 MCP 连接，直连机器，不要走负载均衡。**

- 命令在接到请求的那台机器上执行。连负载均衡地址时，AI 每次调用可能落到不同机器，它不知道自己在操作哪台。
- 任务输出只保存在执行它的机器上，`task_get` / `task_output` / `task_cancel` 必须打到同一台。

在 AI 客户端里按机器命名，例如 `order-01`、`order-02`，各自指向机器的 IP 或内网域名。

令牌有两种管理方式：

| 方式 | 配置 | 特点 |
| --- | --- | --- |
| 各自独立（默认） | MCP 数据存在每台服务器自己的数据源里 | 开箱即用；但每台都要单独签发和撤销令牌，审计分散在各台 |
| 共享一个 MCP 小库（推荐，多台时） | 每台服务器另配一个数据源指向同一个小库，`yulinlin.mcp.group` 指向它，所有服务器用**同一个** `application-id`、**不同的** `instance-id` | 签发一次所有机器可用，撤销一次全部失效（其他实例最多延迟 `token.cache-seconds`）；审计集中，并带 `instance` 字段区分机器。业务库不受影响；这个小库不可用时各机器的 MCP 都不可用 |

```yaml
# 共享 MCP 小库：每台服务器的配置（业务数据源保持原样）
yulinlin:
  mcp:
    application-id: ops          # 所有服务器相同，共享令牌、开关和审计
    instance-id: order-01        # 每台不同
    group: mcp                   # MCP 数据写到名为 mcp 的数据源
# 再声明一个名为 mcp 的数据源，所有服务器指向同一个 MySQL / PostgreSQL 库，见数据源文档
```

数据源的声明方式见[多数据源与默认组](datasources.md#ai-datasources-routing)。

<a id="ai-mcp-ops-后台命令"></a>
### 后台命令

```json
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"command_execute","arguments":{"command":"date; uptime","cwd":"/tmp","timeoutSeconds":30,"requestId":"inspect-001"}}}
```

- 默认执行器只支持 Linux，通过配置的 shell `-c` 执行，多行脚本、管道、`&&` 都可以用。工作目录必须是已存在的绝对路径，stdin 关闭，没有 PTY：交互式命令（`top`、`vim`、要求输入密码的 `sudo`）用不了，请用非交互写法，例如 `top -b -n 1`、`sudo -n`。
- 调用会立即返回任务，从 `data.id` 获取任务 ID，再用 `task_get` / `task_output` 跟进。HTTP 断开不会取消任务。不需要加 `&` 或 `nohup`；长期运行的服务应交给 systemd。
- `requestId` 在同一应用、同一令牌内唯一。相同编号且参数相同会返回已有任务，参数不同会返回 409 冲突。任务记录先落库再启动进程，多个实例并发提交也不会重复执行。
- 任务提交时和进程启动前都会重新检查令牌和权限。令牌在这期间被撤销、过期或缩小范围，任务会失败，不会启动进程。已经在运行的进程不会因为令牌失效被终止。
- 状态：`queued`、`running`、`cancelling`、`succeeded`、`failed`、`cancelled`、`timed_out`、`unknown`。应用重启后，本实例原来活跃的任务会被标为 `unknown`，不会重跑，也不会按旧 PID 杀进程。
- 输出保存在 `data-directory/application-id/instance-id/output`。超过上限后会继续读取并丢弃，同时标记 `truncated`。`offset` 是字节偏移，要无损拼接请使用 `base64`。
- 非管理员只能看到自己令牌提交的任务。读取输出、取消、删除必须访问任务所在的实例。

| 工具 | `structuredContent.data` |
| --- | --- |
| `command_execute` / `task_get` / `task_cancel` | 任务对象：id、状态、时间、PID、退出码、实例、输出是否截断 |
| `task_list` | 有权访问的任务数组 |
| `task_output` | `text`、`base64`、`nextOffset`、`hasMore`、`truncated` |
| `process_list` | `items` 进程数组，以及 `page`、`totalPages`、`total`、`sampledAt`、`truncated` |
| `process_stop` | `pid`、`state`（requested / exited）、`force` |
| `server_info` | CPU、内存、磁盘数组、网卡数组。只反映当前 JVM 所在的服务器或容器，没有实时带宽 |

<a id="ai-mcp-ops-进程"></a>
### 进程

- `process_stop` 必须原样传入 `process_list` 返回的 `stopIdentity` 作为 `identity`，并且 `confirm: true`。这样可以防止 PID 被复用后误杀其他进程。PID 1、当前进程及其祖先进程受保护。
- 取消任务会尝试终止可见的子进程；脱离进程树的服务需要单独处理。systemd / Docker 管理的服务会被自动拉起，应使用 `systemctl` / `docker` 命令停止。

<a id="ai-mcp-ops-审计"></a>
### 审计

每次调用都会写入调用审计（`/api/mcp/audit?type=call`），运维工具额外记录：

| 工具 | 记录的字段 |
| --- | --- |
| 全部运维工具 | `instance`（`instance-id`，区分是哪台机器） |
| `command_execute` | `command`（命令原文，最多 512 字符）、`cwd`、`timeoutSeconds`、`requestId` |
| `task_get` / `task_output` / `task_cancel` | `taskId` |
| `process_stop` | `pid`、`force` |

命令里不要写明文密码，改用环境变量、配置文件或凭证管理工具。确实不能让命令原文进入审计时，配置 `command.audit-command: false`，审计里只记录命令长度。

业务注册的 `McpAuditTargetProvider` 与这些字段互相追加，不会把它们替换掉，见[扩展点](#ai-mcp-extension-审计mcpauditservice)。

<a id="ai-mcp-ops-管理接口"></a>
### 管理接口

开启命令工具后，`mcp-ops` 在管理接口前缀下注册任务接口（网页登录，返回 `R` 包装，写请求需要 `X-MCP-Action: mcp-management`）：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/mcp/tasks?page=1` | canManage | 全部任务，每页 30 条 |
| GET | `/api/mcp/tasks/{id}` | canManage | 任务详情 |
| GET | `/api/mcp/tasks/{id}/output?offset=0` | canManage | 按字节偏移读取输出，每次最多 64 KiB |
| POST | `/api/mcp/tasks/{id}/cancel` | canManage + `canInvoke(user,"task_cancel")` | 取消任务 |
| DELETE | `/api/mcp/tasks/{id}` | canManage | 删除已结束的任务及其输出 |

没开命令工具时这些接口不存在（404）。

<a id="ai-mcp-ops-安全建议"></a>
### 安全建议

- **用专门的系统账号运行应用**，不要用 root。需要提权的操作在 sudoers 里按命令白名单放开，并加 `NOPASSWD`，AI 用 `sudo -n` 调用。
- **令牌单独签发、范围最小**：运维令牌和业务令牌分开；只需要看日志、看状态时，不要给 `command_execute`，只给 `server_info`、`process_list`、`task_*`。
- **加 IP 白名单**（`allowedIps`），并设置过期时间，定期轮换。
- **只在需要的机器上打开开关**：引入了 `mcp-ops` 但没打开 `command.enabled` 的机器不会注册命令工具。
- 让 AI 执行变更前先说明要做什么并等你确认；工具说明里已经要求变更类命令带 `requestId` 防止重复执行。

<a id="ai-mcp-ops-常见问题"></a>
### 常见问题

**AI 说找不到 `command_execute`**：检查是否引入了 `mcp-ops`、是否打开 `command.enabled`、令牌 scope 和 `canInvoke` 是否包含它。

**`task_get` 说任务不存在**：任务只能在执行它的机器上查看，确认 AI 连接的是同一台机器，没有经过负载均衡。

**命令一直卡住**：多半是在等交互输入（如 `sudo` 要密码、`apt` 等确认）。改用非交互参数（`sudo -n`、`apt-get -y`），并设置 `timeoutSeconds`。

---

<a id="ai-mcp-data"></a>
<!-- source: doc/mcp/data.md -->
<a id="ai-mcp-data-mcp-数据工具查询写入与服务端分析"></a>
## MCP 数据工具：查询、写入与服务端分析

[文档首页](../README.md) / [MCP](../mcp/README.md)

让外部 AI 读取项目里的业务数据（JDBC 数据库、Elasticsearch），在事务里修改 JDBC 数据，或者在服务端沙箱里跑 JavaScript 做复杂分析。默认关闭，配置了 `yulinlin.mcp.data.read` 或 `write` 才会注册工具。

所有操作都走框架自己的 `RouteSession` 和原生命令 `CommandNode`，与业务代码使用同一套数据源、路由、过滤器、执行日志和编解码，不会绕开框架另开连接。

<a id="ai-mcp-data-能做什么"></a>
### 能做什么

| 工具 | 所在模块 | 用途 |
| --- | --- | --- |
| `data.sources` | `mcp` | 列出可以访问的数据源：组名、类型（jdbc / elasticsearch）、是否可写、数据库产品 |
| `data.schema` | `mcp` | 查看表 / 索引，以及字段、类型、注释和主键 |
| `data.query` | `mcp` | 执行一条只读查询：SQL，或 ES 的 JSON 命令 |
| `data.execute` | `mcp` | 在一个 JDBC 事务里执行多条语句（写入和查询），支持预演。配置了 `write` 才注册 |
| `data.analyze` | `mcp-script`（可选） | 服务端 JavaScript 沙箱：查询（可跨数据源）→ 加工 →（可选）写回 JDBC，只把结论返回给 AI |

只有固定的几种查询时，不需要开放这些工具，直接写 `@McpTool` 方法更安全，见[业务工具](#ai-mcp-tools)。

<a id="ai-mcp-data-ai-的调用顺序"></a>
#### AI 的调用顺序

工具注册时还不知道项目有哪些数据源，所以 `group` 参数不是枚举，AI 必须先查：

1. `data.sources`：拿到组名、类型（jdbc / elasticsearch）、是否可写、数据库产品（决定 SQL 方言）。
2. `data.schema`：确认表 / 索引名和字段含义，不要猜。
3. `data.query`：小结果直接查；`truncated: true` 时改用聚合或加条件。
4. 数据量大、要跨表跨库计算：`data.analyze`（需要 mcp-script）。
5. 改数据：`data.execute` 先 `dryRun: true` 预演 → 把影响行数告诉用户并确认 → `dryRun: false` 并带上 `expectAffectedRows` 正式执行。

工具自身的 description 里已经写了这些规则，上面的顺序也是 AI 实际看到的约束。

<a id="ai-mcp-data-接入"></a>
### 接入

前提：已按[快速接入](#ai-mcp-integration)完成核心模块的接入。

1. 引入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>mcp-data</artifactId>
    <version>3.0</version>
</dependency>
```

2. 准备数据源。**强烈建议给 AI 读的数据源使用只读账号**，这是唯一可靠的数据保护手段，模块的语句检查只是兜底。数据源配置见[多数据源](datasources.md#ai-datasources-routing)。
3. 配置：

```yaml
yulinlin:
  mcp:
    enabled: true
    application-id: my-service
    data:
      read: ["*"]          # 可读的数据源组；"*" 表示项目里全部 JDBC / ES 数据源
      write: [biz]         # 可选，可写的组（仅 JDBC），开放 data.execute；写组自动可读
      max-rows: 1000       # 可选，单次查询返回给 AI 的最大行数，默认 1000，最大 100000
      timeout-seconds: 30  # 可选，单次调用总时长，默认 30，最大 3600
      script-row-budget: 200000  # 可选，data.analyze 脚本内所有查询合计最多读取的行数，默认 20 万
```

只开放部分数据源时写组名：`read: [report, search-es]`。

4. 需要服务端分析时，再引入可选模块（引入即启用 `data.analyze`，它依赖 `mcp-data`）：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>mcp-script</artifactId>
    <version>3.0</version>
</dependency>
```

5. 在 `McpAccessPolicy.canInvoke` 中给对应账号开放这些工具名，并签发带相应范围的令牌，例如：

| 使用者 | 令牌范围 |
| --- | --- |
| 数据分析助手 | `["data.sources", "data.schema", "data.query", "data.analyze"]`，或 `["@readonly"]`（没有 `write` 时 `data.analyze` 也是只读工具） |
| 运维 / 开发 | `["data.*"]` |

启动校验：

- `read`、`write` 中写明的组必须存在，类型必须是 JDBC（MySQL、PostgreSQL、H2、SQLite 等）或 Elasticsearch，否则启动失败。`"*"` 会跳过不支持的数据源类型。
- `write` 只能写 JDBC 组，不支持 `*`。
- 引入了 `mcp-data` 但没有配置 `read` 和 `write` 时，不注册任何数据工具。

<a id="ai-mcp-data-安全机制"></a>
### 安全机制

| 层 | JDBC 读 | ES 读 | JDBC 写 |
| --- | --- | --- | --- |
| 数据库账号 | 只读账号（需自行配置） | 只读账号 / 角色 | 有写权限的账号 |
| 执行方式 | 框架事务 `RouteSession.transaction(…, 超时)`，执行完一律回滚 | 原生只读命令，不参与事务 | 框架事务，按规则提交或回滚 |
| 语句检查 | 单条；只允许 SELECT / WITH / EXPLAIN / SHOW / VALUES；不能加锁、不能 SELECT INTO | 只能用 search / aggregate / count / mapping | 只允许 INSERT / UPDATE / DELETE / MERGE 和查询；UPDATE、DELETE 必须带 WHERE |
| 一律拒绝 | DDL、事务控制、SET、USE、多条语句、`${}` 文本替换、字符串或注释里的 `#{`；读写服务器文件、跨库连接、`sleep` 类函数 | 不能用 `*` / `_all` 查询全部索引 | 同 JDBC 读 |
| 超时 | 事务超时：每条语句按剩余时间设置 JDBC 查询超时 | 往命令里加 `timeout`（服务端超时） | 事务超时 |
| 行数 | `CommandNode.maxRows`：驱动层最多读 `max-rows + 1` 行，超出截断并标记 | 改写 `size`，超出截断并标记 | — |
| 审计 | 记录数据源组和命令开头（参数值不记录） | 同左 | 同左，另记录 dryRun、expectAffectedRows、requestId；提交后写一条 INFO 日志 |

另外：

- 所有值都通过 `#{名称}` 占位传入，不拼接进命令。SQL 的参数由框架参数化执行；ES 的参数在 JSON 节点上替换，参数里的引号、括号不会改变命令结构。
- 业务注册的查询 / 写入过滤器同样作用于 AI 的请求。
- 写事务进行中读取其他 JDBC 组时，该组登记到同一个框架事务（[多数据源事务](relations.md#ai-relations-transactions-多数据源)）；ES 没有事务，直接查询。
- 写入提交后，会清空 ORM 查询缓存（因为无法推断改了哪些表）。
- 同时执行的数据工具调用最多 8 个，超出返回 429。

语句检查依据文本规则，挡不住所有情况。生产环境请务必使用只读账号，并在数据库上配置语句超时（PostgreSQL 的 `statement_timeout`、MySQL 的 `max_execution_time`）。

<a id="ai-mcp-data-datasources"></a>
### data.sources

```json
{"name": "data.sources", "arguments": {}}
```

```json
{"data": {"sources": [
  {"group": "biz", "type": "jdbc", "writable": true, "database": "MySQL 8.0.36"},
  {"group": "search", "type": "elasticsearch", "writable": false}],
  "maxRows": 1000, "timeoutSeconds": 30}}
```

`database` 决定 SQL 方言，AI 据此写 MySQL 或 PostgreSQL 语法。

<a id="ai-mcp-data-dataschema"></a>
### data.schema

```json
{"name": "data.schema", "arguments": {"group": "biz"}}
{"name": "data.schema", "arguments": {"group": "biz", "table": "order"}}
```

| 类型 | 不传 `table` | 传 `table`（名称包含该文字，不区分大小写，最多 20 个） |
| --- | --- | --- |
| jdbc | 全部表和视图（名称、类型、注释），最多 1000 张 | 列名、类型、长度、是否可空、注释和主键 |
| elasticsearch | 全部索引和字段数 | 映射中的字段路径和类型（含 `.keyword` 等多字段） |

**表和列的注释会原样交给 AI**，注释写得越清楚（例如状态值各代表什么），AI 写出的查询越准确。

<a id="ai-mcp-data-dataquery"></a>
### data.query

`command` 按数据源类型书写：

```json
{"name": "data.query", "arguments": {
  "group": "biz",
  "command": "select channel, count(*) orders, sum(amount) amount from orders where created_at >= #{from} group by channel",
  "params": {"from": "2026-11-01"},
  "maxRows": 100
}}
```

```json
{"name": "data.query", "arguments": {
  "group": "search",
  "command": {"search": "orders", "query": {"term": {"status": "#{status}"}}, "_source": ["id", "amount"], "size": 20},
  "params": {"status": "paid"}
}}
```

返回：

```json
{"data": {"group": "biz", "type": "jdbc", "columns": ["channel", "orders", "amount"],
          "rows": [{"channel": "app", "orders": 812, "amount": 40213.5}],
          "rowCount": 1, "truncated": false, "elapsedMs": 23}}
```

ES 命令的完整写法见 [Elasticsearch 原生查询命令](datasources.md#ai-datasources-elasticsearch-native-command)。`command` 可以是 JSON 对象，也可以是 JSON 字符串。

<a id="ai-mcp-data-参数与值的类型"></a>
### 参数与值的类型

| 方向 | 规则 |
| --- | --- |
| SQL 参数 | `#{名称}` 占位，值可以是字符串、数字、布尔、`null`，或由它们组成的数组。数组用于 `IN (#{ids})`，展开成多个参数，最多 1000 个元素，不能是空数组。字符串、注释里不能出现 `#{`；不支持 `${}`。params 中有没用到的键时报错 |
| ES 参数 | 值恰好是 `"#{名称}"` 的字符串被替换成参数值，参数还可以是对象。`size` 必须直接写数字 |
| 日期参数 | 以字符串传入。PostgreSQL 等类型严格的数据库需要显式转换，例如 `cast(#{from} as timestamp)` |
| 返回的整数和小数 | 数字（JDBC 按数据库原始类型读取）。超出 JS 安全精度（2^53）的整数、超过 15 位有效数字的小数返回字符串 |
| 返回的日期时间 | JDBC 为 `yyyy-MM-dd HH:mm:ss[.fff]` 字符串，带时区的类型为 ISO 8601 |
| NULL | JDBC 的 NULL 列保留，值为 `null` |
| 嵌套结构 | ES 文档保留嵌套对象和数组 |
| 返回的文本 | 超过 2000 字符截断，并注明原长度（沙箱脚本内部为 65536 字符） |
| 返回的二进制 | 只返回 `[二进制 N 字节]` |
| 列名重复 | 后出现的列覆盖前面的，请在 SQL 里用别名区分 |

<a id="ai-mcp-data-dataexecute"></a>
### data.execute

```json
{"name": "data.execute", "arguments": {
  "group": "biz",
  "statements": [
    {"sql": "update orders set status = 'closed' where id in (#{ids}) and status = 'pending'", "params": {"ids": ["a1", "a2"]}},
    {"sql": "insert into order_log(order_id, action) values (#{id}, 'close')", "params": {"id": "a1"}},
    {"sql": "select id, status from orders where id in (#{ids})", "params": {"ids": ["a1", "a2"]}}
  ],
  "dryRun": true
}}
```

- 所有语句在同一个框架事务里按顺序执行（最多 100 条），任何一条失败都整体回滚，错误信息会指出是第几条。
- 查询语句能看到本事务前面已经执行的写入；写事务里允许 `SELECT ... FOR UPDATE`。
- 一次调用只能写一个数据源组，只支持 JDBC。

返回：

```json
{"data": {"group": "biz", "dryRun": true, "committed": false, "totalAffectedRows": 3, "queries": 1, "elapsedMs": 15,
          "results": [
            {"index": 0, "type": "write", "affectedRows": 2},
            {"index": 1, "type": "write", "affectedRows": 1},
            {"index": 2, "type": "query", "columns": ["id", "status"], "rows": [], "truncated": false}]}}
```

<a id="ai-mcp-data-预演预期行数与幂等"></a>
#### 预演、预期行数与幂等

| 参数 | 规则 |
| --- | --- |
| `dryRun: true` | 完整执行一遍，返回真实的影响行数和查询结果，然后回滚 |
| `dryRun: false` | 正式执行，**必须**同时传 `expectAffectedRows` |
| `expectAffectedRows: N` | 写语句的影响行数合计必须等于 N，不一致就整体回滚并报错“预期 N 行，实际 M 行” |
| `expectAffectedRows: -1` | 调用方声明无法预估。不比对行数直接提交，返回结果带 `warning`，审计中可以筛出 |
| `requestId` | 可选。同一令牌内同一编号只执行一次，重复提交会直接返回首次结果并带上 `replayed: true`。同一编号对应不同语句会返回 409。执行失败会释放编号，可以重试。只对正式执行生效，保留 `retention-days` 天 |

工具说明中已经要求 AI 按以下流程操作：先预演，把影响行数告诉用户并确认，再带上预期行数正式执行。

<a id="ai-mcp-data-data-analyze"></a>
<a id="ai-mcp-data-dataanalyzemcp-script"></a>
### data.analyze（mcp-script）

AI 写一段 JavaScript，在服务端沙箱中执行，只把 `return` 的结果返回。适合数据量大、需要跨表或跨数据源关联、分组排名、去重或精确计算，以及“查出来、算一下、再写回去”的场景。

```json
{"name": "data.analyze", "arguments": {
  "script": "...",
  "writeGroup": "biz",
  "dryRun": true,
  "expectAffectedRows": 312,
  "requestId": "level-2026-11"
}}
```

| 参数 | 说明 |
| --- | --- |
| `script` | 脚本正文，最长 64 KB，最后用 `return` 返回结果 |
| `writeGroup` | 不传就是纯分析，不能调用 `execute`。传了以后，整个脚本在这个 JDBC 组的一个事务里执行，并且**调用方还需要 `data.execute` 权限**（令牌范围和 `canInvoke` 都要满足）。只在配置了 `write` 时出现 |
| `dryRun`、`expectAffectedRows`、`requestId` | 与 data.execute 相同。传了 `writeGroup` 时必须明确给出 `dryRun` |

<a id="ai-mcp-data-脚本-api"></a>
#### 脚本 API

| 函数 | 返回 | 说明 |
| --- | --- | --- |
| `query(group, command, params?)` | `[{字段: 值}]` | `command` 是 SQL，或 ES 命令对象。写入时读 JDBC 数据源会登记到同一个框架事务，能看到本次的写入；ES 没有事务，直接执行 |
| `queryOne(group, command, params?)` | 一行或 `null` | 多于一行时报错 |
| `execute(group, sql, params?)` | 影响行数 | 只能写 `writeGroup` |
| `log(...args)` | — | 调试信息，随结果返回，最多 100 行，每行最多 2000 字符 |
| `throw new Error('原因')` | — | 主动放弃，整体回滚，原因返回给 AI |

脚本是标准 JavaScript（ES2023），值的类型与上文相同。

```js
// 按近 90 天消费额重新评定会员等级，只改变化的会员，并记录日志
const rows = query('biz', `
  select u.id, u.level, coalesce(sum(o.amount), 0) as spent
  from users u left join orders o on o.user_id = u.id and o.status = 'paid' and o.created_at >= #{since}
  group by u.id, u.level`, {since: '2026-08-26'});

// 跨数据源：从 ES 取近 90 天有投诉的用户，不参与升级
const complaints = query('search', {aggregate: 'tickets',
  query: {range: {created_at: {gte: 'now-90d'}}}, aggs: {users: {terms: {field: 'user_id', size: 10000}}}});
const blocked = new Set(complaints[0].aggregations.users.buckets.map(b => b.key));

const levelFor = spent => spent >= 10000 ? 'gold' : spent >= 2000 ? 'silver' : 'normal';
const changes = rows.filter(r => !blocked.has(r.id) && levelFor(r.spent) !== r.level)
                    .map(r => ({id: r.id, from: r.level, to: levelFor(r.spent)}));
if (changes.length > 500) throw new Error(`变更 ${changes.length} 人，超过预期，请人工确认`);

for (const c of changes) {
  // WHERE 带上读出时的旧值，防止读出后数据被他人修改
  execute('biz', 'update users set level = #{to} where id = #{id} and level = #{from}', c);
  execute('biz', `insert into user_level_log(user_id, from_level, to_level) values (#{id}, #{from}, #{to})`, c);
}
return {checked: rows.length, changed: changes.length};
```

返回：

```json
{"data": {"group": "biz", "dryRun": true, "committed": false, "totalAffectedRows": 624, "queries": 2, "elapsedMs": 842,
          "result": {"checked": 8231, "changed": 312}, "logs": []}}
```

<a id="ai-mcp-data-沙箱限制"></a>
#### 沙箱限制

| 项 | 限制 |
| --- | --- |
| 隔离 | GraalJS `SandboxPolicy.CONSTRAINED`：不能访问 Java 类、文件、网络、线程和本地代码，没有 `require` / `import`。数据以 JSON 进出沙箱，不暴露任何 Java 对象 |
| 时长 | `timeout-seconds`，到时强制终止沙箱并回滚 |
| 读取行数 | 所有查询合计最多 `script-row-budget` 行（默认 200,000），超出报错（不截断，避免基于不完整数据得出错误结论）。每次 `query` 的结果会整批放进内存（Java 行、JSON、JS 对象各一份），调大前按「行数 × 列数 × 最多 8 个并发调用」评估堆内存 |
| 结果大小 | `return` 的值序列化后最多 1 MB |
| 依赖 | `org.graalvm.polyglot:polyglot` + `org.graalvm.polyglot:js` 25.2.4（MIT / UPL 许可）。在普通 OpenJDK 上以解释模式运行，启动时不会输出解释模式警告 |

社区版 GraalJS 没有可靠的内存上限，所以内存由读取行数和结果大小间接控制。

<a id="ai-mcp-data-常见问题"></a>
### 常见问题

**AI 查不到某张表 / 索引**：检查只读账号的权限；`data.schema` 只列出 JDBC 连接默认 schema 下的表，ES 不列出隐藏索引。

**AI 总是用截断的数据下结论**：工具说明已经要求 AI 遇到 `truncated: true` 时改用聚合查询。数据量大的分析请引入 `mcp-script`，用 `data.analyze` 在服务端完成计算。

**`data.analyze` 是只读工具吗**：配置了 `write` 时，`data.analyze` 被标记为非只读工具，范围为 `@readonly` 的令牌拿不到它，需要在范围里明确写上 `data.analyze`。

**写入后业务查询看到的还是旧数据**：模块已在提交后清空 ORM 查询缓存。如果业务还有自己的缓存（例如 Redis 业务缓存），需要业务自行处理。

**ES 能写吗**：不能，ES 只读。ES 一般是从数据库同步来的检索副本，改数据请改源头数据库；确有需要请通过业务工具（`@McpTool`）提供。

---

<a id="ai-mcp-configuration"></a>
<!-- source: doc/mcp/configuration.md -->
<a id="ai-mcp-configuration-mcp-配置与系统工具"></a>
## MCP 配置与系统工具

[文档首页](../README.md) / [MCP](../mcp/README.md)

<a id="ai-mcp-configuration-完整配置"></a>
### 完整配置

```yaml
yulinlin:
  mcp:
    enabled: false                 # 默认不装配任何 MCP Bean
    application-id: my-service     # 开启时必填；稳定的应用标识
    instance-id: local             # 同时运行的多个副本必须不同；同一副本重启保持不变
    group: h2                      # 存放 MCP 自身数据的 JDBC 数据源组；单数据源可省略，多数据源必填
    path: /mcp                     # 外部客户端入口
    management-path: /api/mcp      # 网页管理接口前缀
    allow-insecure: true           # 允许 HTTP；false 时非本机请求必须 HTTPS
    allowed-origins: []            # 默认只接受同源 Origin；不带 Origin 的非浏览器请求不受影响
    max-request-bytes: 4194304     # 单次请求上限，默认 4 MiB，范围 1 B～64 MiB
    data-directory: ./mcp-data     # 命令输出文件目录
    retention-days: 30             # 审计保留天数
    instructions:                  # 连接时返回给模型的服务说明；不配时按令牌可用的工具组自动生成，最长 8000 字符
    token:
      max-ttl-days: 0              # 非管理员签发/续期的最长天数，0 不限
      max-per-owner: 50            # 每个账号未撤销令牌的上限，0 不限
      cache-seconds: 10            # 令牌全量内存缓存刷新间隔，0 关闭，最大 300
      max-rotate-grace-seconds: 604800  # 轮换宽限期上限，最大 30 天
    data:                          # 数据工具，需要引入 mcp-data，配置了 read 或 write 才启用，见 data.md
      read: ["*"]                  # 可读的数据源组，"*" 为全部 JDBC / ES 数据源
      write: []                    # 可写的 JDBC 组，开放 data.execute
      max-rows: 1000               # 单次查询返回给 AI 的最大行数，最大 100000
      timeout-seconds: 30          # 单次调用总时长（JDBC 事务超时 / ES 服务端超时），最大 3600
      script-row-budget: 200000    # data.analyze 脚本内所有查询合计最多读取的行数，调大前评估内存
    command:                       # 以下 command / process / monitor 需要引入 mcp-ops，见 ops.md
      enabled: false
      shell: /bin/bash
      max-concurrent: 4            # 每个实例的并发命令数
      max-command-bytes: 65536
      default-timeout-seconds: 3600 # 0 不限时，最大 604800
      max-output-bytes: 8388608    # 每个任务最多保存 8 MiB 输出
      audit-command: true          # 审计记录命令原文（最多 512 字符）；false 时只记录长度
    process:
      enabled: false
    monitor:
      enabled: false
```

- `application-id`、`instance-id` 只允许 1～64 位字母、数字、`_`、`-`，不合法会启动失败。
- `path` 和 `management-path` 不能相同；和已有 Controller 路径冲突时 Spring MVC 会启动报错。
- 部署在反向代理后面时，由应用配置可信代理（如 `server.forward-headers-strategy`），以恢复正确的 scheme、host 和客户端 IP。模块不会自行信任客户端传来的转发头。

<a id="ai-mcp-configuration-数据存储"></a>
#### 数据存储

| 表 | 内容 | 隔离 |
| --- | --- | --- |
| `yulinlin_mcp_record` | 运行开关、后台任务、调用审计、管理审计、数据写入（`data.execute` / `data.analyze`）的幂等记录（JSON 记录） | key 前缀为 `application-id` |
| `yulinlin_mcp_token` | 令牌，只存 secret 的 SHA-256 | `application_id` 列 |

两张表都在启动时由 ORM `initializeSchema` 创建，遵循数据源自身的建表或校验策略，不需要额外配置实体扫描。同一应用的多个实例共享令牌、开关和任务元数据，但输出文件和进程控制归属于各自实例。这不是分布式任务调度器。

<a id="ai-mcp-configuration-管理接口"></a>
### 管理接口

接口使用网页登录身份，返回框架的 `R` 包装。令牌相关接口见[令牌管理](#ai-mcp-tokens-管理接口)。

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/mcp` | 登录 | 返回 `enabled`、`manager`、`canUse` |
| PUT | `/api/mcp` | canManage | `{"enabled":true}` 启用或暂停 MCP |
| GET | `/api/mcp/tools` | 登录 | 当前账号有权限的工具目录 |
| GET | `/api/mcp/audit?type=call&page=1` | canManage | `call` 为工具调用审计，`manage` 为令牌管理审计；每页 50 条 |

- 所有写请求必须带 `X-MCP-Action: mcp-management`，并通过 Origin 和 HTTPS 校验。这个请求头只是防跨站标识，不是登录凭证。
- MCP 令牌**不能**用来访问管理接口。
- 命令任务的管理接口（`/api/mcp/tasks`）由 `mcp-ops` 提供，见 [AI 运维](#ai-mcp-ops-管理接口)。
- 管理接口的报错（`McpException`、`IllegalArgumentException`）交给业务的全局异常处理，映射方法见[令牌管理](#ai-mcp-tokens-response-format)。`/mcp` 协议入口不受影响，它在自己的 Controller 里处理异常，始终返回协议要求的状态码（如 401 + `WWW-Authenticate: Bearer`）。
- Origin 被拒绝时会记录一条 WARN 日志，包含 `Origin`、`serverName`、`serverPort`、`scheme`，用来排查代理配置。日志不会记录 Authorization。

<a id="ai-mcp-configuration-服务说明instructions"></a>
#### 服务说明（instructions）

客户端连接时会先调用 `initialize`，返回里的 `instructions` 会被客户端放进模型上下文，是 AI 最先看到的一段说明，不需要 AI 知道任何额外接口。

- **不配置**：由三部分自动拼成：通用开头（应用名、可用工具数、参数以 `tools/list` 为准）、各工具模块按**当前令牌在 `tools/list` 里能看到的工具**补充的一段、通用结尾（写操作结果不确定时先查询确认）。核心模块不认识任何具体工具，只有引入了的模块、并且令牌能用它的工具时，才会出现对应段落。例如引入 `mcp-data` 且令牌能用 `data.*` 时，会说明先调 `data.sources` 再调 `data.schema`；能用 `data.execute` 时会说明先预演再执行；引入 `mcp-ops` 且令牌能用命令工具时，会说明用 `task_get` 跟进后台任务。业务的 `McpToolProvider` 也可以覆盖 `instructions(visibleTools)` 补充自己的段落，见[显式注册](#ai-mcp-tools-显式注册)。
- **配置了**：原样返回配置的内容，不自动生成。适合写业务背景，例如：

```yaml
yulinlin:
  mcp:
    instructions: |
      这是订单系统的 MCP 服务。金额单位为分，时间为北京时间。
      查数据先调 data.sources 和 data.schema；改数据先 dryRun 预演并让用户确认。
```

配置后会完全替换自动生成的内容，需要的话把工具使用顺序也写进去。这段文字所有有效令牌都能看到，不要放敏感信息。每个工具的详细用法仍然以 `tools/list` 里的说明为准。

<a id="ai-mcp-configuration-客户端协议"></a>
### 客户端协议

入口为 `POST /mcp`，采用无会话的 JSON Streamable HTTP 和 JSON-RPC 2.0。

| 项 | 支持情况 |
| --- | --- |
| 方法 | 旧版 `initialize`、`notifications/initialized`（返回 202）；新版 `server/discover`；`ping`、`tools/list`、`tools/call` |
| 协议版本 | `2025-03-26`、`2025-06-18`、`2025-11-25`、`2026-07-28`（JSON 工具调用） |
| 认证 | `Authorization: Bearer <令牌>`，可以通过 [`McpAuthenticator`](#ai-mcp-extension-认证方式mcpauthenticator) 扩展 |
| 不支持 | OAuth 自动发现、GET SSE、旧版 HTTP+SSE、交互式输入、协议级 tasks 扩展、resources、prompts |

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

<a id="ai-mcp-configuration-2026-07-28-客户端"></a>
#### 2026-07-28 客户端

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

每次请求都携带 `_meta` 中的版本与客户端能力，`clientInfo` 可选；`Mcp-Method` 必须与 method 一致。`tools/call` 还需 `Mcp-Name` 与 params.name 一致，支持协议规定的 Base64 编码。缺失或矛盾的镜像头返回 HTTP 400 / `-32020`，缺失必需元数据返回 HTTP 400 / `-32602`。

`server/discover` 返回支持版本、工具能力和当前令牌适用的 instructions。新版成功结果增加 `resultType: "complete"` 和 `_meta["io.modelcontextprotocol/serverInfo"]`。未实现的方法返回 HTTP 404 / `-32601`；未知版本返回 HTTP 400 / `-32022`，附 `error.data.requested`、`error.data.supported`，供客户端选择兼容版本重试。

新版 `server/discover` 和 `tools/list` 的 `result` 还必须携带缓存提示，包含空工具列表的情况：

```json
{"ttlMs":0,"cacheScope":"private"}
```

`ttlMs: 0` 表示响应立即过期，客户端再次需要时可重新获取；`cacheScope: "private"` 表示只能在相同授权上下文内复用，不能跨令牌共享，因为工具列表和 instructions 都按当前权限生成。HTTP 响应仍保留 `Cache-Control: no-store`，但它不能替代这两个协议字段。旧协议响应不添加这些字段；工具执行结果、ping 和 JSON-RPC 错误也不添加。这里的缓存提示与服务端 `token.cache-seconds` 令牌认证缓存是两回事。

如果新版 Python MCP SDK 自动模式在 `tools/list` 报缺少 `ttlMs` / `cacheScope`，说明部署的服务端不是当前版本；更新服务端依赖并重新构建、部署。临时使用客户端 `mode="legacy"` 可走旧协议。字段要求见[缓存规范](https://modelcontextprotocol.io/specification/2026-07-28/server/utilities/caching)。

旧版客户端继续使用 initialize；即使在旧式初始化中请求新版版本号，也会协商回已支持的旧版 `2025-11-25`，后续按协商版本请求。不会通过旧式初始化宣称新版协议。权限、令牌范围、审计和 HTTP 状态保护在两套协议中保持相同。

支持范围是 JSON 工具调用；不支持 MRTR、订阅流、OAuth、resources/prompts 或协议级 tasks。内置工具没有声明 `x-mcp-header` 参数镜像，不提供该自定义 Schema 功能。规范依据：[版本协商](https://modelcontextprotocol.io/specification/2026-07-28/basic/versioning)、[HTTP 传输](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http)、[服务发现](https://modelcontextprotocol.io/specification/2026-07-28/server/discover)。

<a id="ai-mcp-configuration-http-状态码"></a>
#### HTTP 状态码

| 状态 | 含义 |
| --- | --- |
| 200 | 正常，或业务错误（`isError: true`），或 JSON-RPC 参数错误 |
| 400 | JSON 解析失败、请求格式错误、协议版本不支持 |
| 401 | 令牌无效、过期、禁用、撤销，或所属账号失去 `canUse` |
| 403 | MCP 已暂停、Origin 或 HTTPS 校验失败、IP 不在白名单、没有工具权限 |
| 404 | 新版协议请求了未实现的 RPC 方法 |
| 413 / 415 / 406 | 请求过大 / Content-Type 不是 JSON / Accept 不接受 JSON |
| 429 | 超过令牌限流（`rateLimit`）或入口限流 |
| 500 | 审计存储不可用，工具未执行 |

入口还叠加了 `@ApiLimit(count=180, interval="1m", by=IP)`。反向代理可以再加请求大小和速率限制。

<a id="ai-mcp-configuration-可选工具模块"></a>
### 可选工具模块

核心模块 `mcp` 自己不带任何工具，工具由可选模块提供，引入后再按配置启用：

| 模块 | 工具 | 启用配置 | 说明 |
| --- | --- | --- | --- |
| `mcp-ops` | `command_execute`、`task_*`、`process_*`、`server_info` | `command.enabled`、`process.enabled`、`monitor.enabled` | [AI 运维](#ai-mcp-ops) |
| `mcp-data` | `data.sources`、`data.schema`、`data.query`、`data.execute` | `data.read` / `data.write` | [数据工具](#ai-mcp-data) |
| `mcp-script` | `data.analyze` | 引入即启用（需要 `mcp-data` 已启用） | [数据工具](#ai-mcp-data-data-analyze) |

<a id="ai-mcp-configuration-保留与容量"></a>
### 保留与容量

- 每小时清理一次（首次在启动约 1 分钟后），清理过期审计、本实例已结束的任务和输出。
- 调用审计和管理审计保留 `retention-days` 天，并各自收敛到最近约 10,000 条。
- 任务最多约 2,000 条。令牌数量受 `token.max-per-owner` 限制，不会被自动清理；撤销的令牌保留到手动删除。
- 审计默认不保存命令、参数原文、令牌或工具输出。数据工具（`data.*`）例外：会记录数据源组和 SQL / 命令 / 脚本的开头（每项最多 500 字符），不记录参数值。
- 审计状态为 `started` 表示结果未确认，不能据此自动重试写操作。

---

<a id="ai-mcp-extension"></a>
<!-- source: doc/mcp/extension.md -->
<a id="ai-mcp-extension-mcp-扩展点"></a>
## MCP 扩展点

[文档首页](../README.md) / [MCP](../mcp/README.md)

所有默认实现都带有 `@ConditionalOnMissingBean`。注册同类型的 Bean 就会替换默认实现，不需要继承框架的具体类，也不需要开启 Bean 覆盖。各扩展点互相独立，可以只替换其中一个。

<a id="ai-mcp-extension-一览"></a>
### 一览

| Bean | 用途 | 默认实现 |
| --- | --- | --- |
| `McpAccessPolicy` | 使用、管理、工具调用权限 | **无，必须提供** |
| `McpIdentityProvider` | 稳定账号 ID 与当前用户加载 | `UserStore::load` |
| `McpToolProvider` | 显式注册工具，可以有多个；可选模块也通过它提供工具和 instructions 段落 | 无（见[显式注册](#ai-mcp-tools-显式注册)） |
| `McpAuthenticator` | 增加认证方式，可以有多个 | `TokenAuthenticator` |
| `McpTokenStore` | 令牌持久化 | `OrmMcpTokenStore` |
| `McpStore` | 运行开关、任务、审计的持久化 | `OrmMcpStore` |
| `McpAuditService` | 调用审计与管理审计 | `McpAudit` |
| `McpAuditTargetProvider` | 给默认审计**追加**目标字段，可以有多个 | 核心无；mcp-ops 注册运维字段（命令原文、实例），mcp-data 注册数据字段（数据源组、SQL 开头） |
| `McpTaskOutputResolver`（mcp-ops） | 任务输出文件路径 | `data-directory/application-id/instance-id/output/{id}.log` |
| `CommandExecutor`（mcp-ops） | 本机命令启动方式 | `LocalCommandExecutor` |
| `McpManagementGuard` | 管理写请求的来源和请求头校验 | Origin / HTTPS 校验 + `X-MCP-Action` |
| `McpLifecycle` | 可选模块参与启动（`initialize`）和每小时清理（`clean`），可以有多个 | mcp-ops 用它恢复和清理命令任务，mcp-data 用它校验数据源、清理幂等记录 |
| `McpDataService`（mcp-data） | 数据工具的执行引擎，见 [数据工具](#ai-mcp-data) | 配置了 `yulinlin.mcp.data.read` 或 `write` 时注册 |

要完全不用 ORM 数据源，需要同时提供 `McpStore` 和 `McpTokenStore`。

<a id="ai-mcp-extension-监听令牌事件"></a>
### 监听令牌事件

不需要替换任何组件就可以接收令牌事件。每次签发、修改、轮换、禁用、启用、撤销、删除都会发布 `McpTokenEvent`：

```java
@EventListener
public void onToken(McpTokenEvent event) {
    // event.action()   ISSUE / UPDATE / ROTATE / DISABLE / ENABLE / REVOKE / DELETE
    // event.token()    操作后的令牌信息（McpTokenView，不含 hash）
    // event.actorId()  操作人账号；event.ip() 来源 IP
    // event.changes()  变化字段 {字段: {from, to}}
}
```

事件同步发布。监听器抛出的异常只记录日志，不会回滚已完成的操作。

<a id="ai-mcp-extension-认证方式mcpauthenticator"></a>
### 认证方式：`McpAuthenticator`

用于接入 OAuth、SSO、网关签名等方式。多个认证器按 `@Order` 依次尝试，第一个返回非 null 的结果生效。

```java
@Component
public class GatewayAuthenticator implements McpAuthenticator {
    public String type() { return "gateway"; }

    public McpPrincipal authenticate(HttpServletRequest request) {
        String user = verifiedGatewayUser(request);   // 业务自己校验网关签名
        if (user == null) return null;                // 不是这种方式，交给下一个认证器
        return new McpPrincipal("gateway", "gw-" + user, "网关调用", user,
                List.of("@readonly"), Map.of("tenant", tenantOf(user)));
    }
}
```

| 约定 | 说明 |
| --- | --- |
| 返回 null | 请求中没有本认证器能识别的凭证 |
| 抛 `McpException(401)` | 能识别，但凭证无效 |
| `type()` | 全局唯一，并且与返回的 `McpPrincipal.type()` 一致，否则启动或认证失败 |
| `refresh(principal)` | 后台任务启动进程前调用，用于重新确认凭证。默认原样返回；支持撤销的方式应当覆盖，失效时返回 null |

不论使用哪种认证器，框架都会统一执行：运行开关、`McpIdentityProvider.load`、`canUse`、scope 和 `canInvoke` 校验。

`McpPrincipal` 的字段：`type`、`credentialId`（任务归属和审计使用）、`name`、`accountId`、`scope`（[写法](#ai-mcp-tokens-范围scope)）、`attributes`。

<a id="ai-mcp-extension-令牌存储mcptokenstore"></a>
### 令牌存储：`McpTokenStore`

| 方法 | 约定 |
| --- | --- |
| `initialize()` | 启动时调用，可以在这里建表 |
| `findById` / `findByKeyId` | 按索引查找当前应用的数据，找不到返回 null |
| `list(query)` / `count(query)` | 按 `McpTokenQuery` 的 ownerId、status、keyword、分页过滤。`ACTIVE` 和 `EXPIRED` 要用 `query.now()` 结合 `expiresAt` 判断 |
| `countUnrevoked(ownerId)` | 统计未撤销的数量 |
| `insert(token)` | `keyId` 冲突时抛异常 |
| `update(token, expectedVersion)` | 乐观锁：只有库中 version 等于 expectedVersion 时才写入，返回是否成功。不能覆盖 `lastUsedAt` / `lastUsedIp` |
| `markUsed(id, at, ip)` | 只更新使用信息。要单调递增，并且跨实例每分钟最多写一次 |
| `delete(id)` | 物理删除 |

必须按 `application-id` 隔离数据。不能只靠单 JVM 锁保证并发安全，因为可能有多个实例。

<a id="ai-mcp-extension-通用存储mcpstore"></a>
### 通用存储：`McpStore`

保存运行开关、任务和审计，是一个按 key 存取的 JSON 存储。

- `create(key, kind, value)` 必须**原子**地创建唯一 key，key 已存在时必须报错，不能用 `save` 覆盖来模拟。任务防重复提交依赖这一点。
- `get` 必须能读到其他实例已提交的变更，不能返回过期的本地缓存。默认实现关闭了查询缓存，并且从主库读取。
- `list(kind, page, size)` 按更新时间倒序返回。

<a id="ai-mcp-extension-审计mcpauditservice"></a>
### 审计：`McpAuditService`

```java
public final class BusinessMcpAudit implements McpAuditService {
    private final BusinessAuditRepository repository;
    public BusinessMcpAudit(BusinessAuditRepository repository) { this.repository = repository; }

    @Override
    public McpAudit.Entry begin(McpPrincipal principal, String tool, JsonNode args) {
        var entry = new McpAudit.Entry(McpStore.id(), principal.credentialId(), principal.name(),
                principal.accountId(), tool, Map.of(), System.currentTimeMillis(), null, "started");
        repository.save(entry);          // 保存失败要抛异常，框架就不会执行工具
        return entry;
    }
    @Override
    public void finish(McpAudit.Entry entry, boolean success) {
        repository.save(new McpAudit.Entry(entry.id(), entry.credentialId(), entry.clientName(),
                entry.userId(), entry.tool(), entry.target(), entry.createdAt(),
                System.currentTimeMillis(), success ? "succeeded" : "failed"));
    }
    @Override public List<McpAudit.Entry> list(int page) { return repository.pageCalls(page, 50); }

    // 令牌管理审计，可选；默认是空实现
    @Override public void recordManagement(McpAudit.ManagementEntry entry) { repository.saveManagement(entry); }
    @Override public List<McpAudit.ManagementEntry> listManagement(int page) { return repository.pageManagement(page, 50); }

    @Override public void clean() { repository.cleanExpired(); }
}
```

- `begin` 必须返回非 null，并且和 `finish` 使用同一个 id。`begin` 失败时工具不会执行；`finish` 失败时会提示“操作已完成，但审计保存失败”，客户端不应因此重试。
- 自定义审计会收到原始参数，脱敏由实现负责。
- 异步写日志时，要说明返回前是可靠入队还是只放进内存。队列满时应抛异常，不能静默丢弃。
- `clean()` 由模块每小时调用一次。外部日志平台自己管理保留期的，可以实现成空方法。

只想往默认审计里增加可展示的目标字段，注册 `McpAuditTargetProvider` 即可。所有 Provider 按 `@Order` 依次合并，同名时后者覆盖，**互相追加、不互相替换**：mcp-ops、mcp-data 各自注册了一个 Provider（记录命令原文、数据源组、SQL 开头等），业务再注册自己的，也不会让它们记录的字段消失，不需要转发：

```java
@Bean
McpAuditTargetProvider auditTargets() {
    return (tool, args) -> tool.equals("order_query")
        ? Map.of("orderId", args.path("id").asText()) : Map.of();
}
```

每条审计最多 16 个目标字段（数据工具字段在前）；字段名最多 128 字符，值最多 512 字符。不要放入密码、令牌或文件内容。

自己实现整个 `McpAuditService` 时，框架不会替你调用这些 Provider；需要的话注入 `ObjectProvider<McpAuditTargetProvider>` 自己合并，或直接调用 `DataAuditTargets.of(tool, args)`。

<a id="ai-mcp-extension-其他"></a>
### 其他

- **`McpTaskOutputResolver`**：参数是已经校验过的 32 位十六进制任务 ID，返回输出文件路径。需要把任务输出放到自定义目录时实现它。
- **`CommandExecutor`**：`start(command, directory)` 返回一个受任务服务跟踪的 `Process`。
- **`McpManagementGuard`**：覆盖时应当先调用 `McpHttpGuard.check(request)`，再校验自己的请求头。不能只校验固定请求头而忽略 Origin。
