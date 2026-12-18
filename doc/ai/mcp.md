# yulinlin-data AI 指南：MCP 接入

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「MCP 接入」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [MCP 快速接入](#ai-mcp-integration)
- [MCP 业务工具](#ai-mcp-tools)
- [MCP 提示词模板](#ai-mcp-prompts)
- [MCP 令牌管理](#ai-mcp-tokens)
- [MCP AI 运维](#ai-mcp-ops)
- [MCP 数据工具](#ai-mcp-data)
- [MCP 配置与协议](#ai-mcp-configuration)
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

- 环境：JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3），制品 4.0；包名 `com.yulinlin.data.*`，坐标 `com.yulinlin:yulinlin-*`，不支持 Spring Boot 3.x。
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
- BigDecimal 自动建成 `DECIMAL/NUMERIC(38,10)`，金额字段用 `@JoinField(precision, scale)` 显式声明精度；`Money`/`Coin` 建成整数列（分、角）。SQLite 的 BigDecimal 仍是 TEXT，不能直接按数值比较。

<a id="ai-start-ai-rules-事务同步与缓存"></a>
### 事务、同步与缓存

- 多库、多连接事务是本地协调，**不是**分布式原子提交；代理遵循路由事务和原线程。
- 全量同步要求业务停写并排空队列；内存增量同步**不保证**可靠交付。
- 业务缓存（`CacheClient`）与 ORM 查询缓存的 namespace **不能**混用；失效、序列化和跨节点语义按[缓存专题](../cache/README.md)。

<a id="ai-start-ai-rules-登录与用户"></a>
### 登录与用户

- 内置登录实现只有 JWT（无状态）；有状态会话、Sa-Token、Spring Security 等**必须**自定义 `ISecurityManager` 接入，不能假设引入模块就支持统一登录。
- 登录统一调用 `login(LoginRequest)`，内置 `PasswordLogin`、`ApiKeyLogin`、`UserIdLogin`，设备省略时为 `default`；也可以自定义参数类。
- 每种参数类对应一个 `LoginAuthenticator<T>` Bean：`requestType` 精确匹配，`name` 作为 authType。名称或类型重复会启动失败，未注册的类型直接拒绝，不降级。
- `LoginAuthenticator.authenticate` 校验凭证和账号状态；`UserStore.load` 按稳定 userId 加载用户。两者可以由同一个 Bean 实现。
- **禁止**认证器递归调用登录入口；**禁止**把密码、API Key 放进用户 DTO。
- `UserIdLogin` 只供上游已验证身份的服务端使用，**禁止**开放成“传任意用户 ID 即可登录”的接口。
- 默认配置下 JWT 注销不会撤销已签发的 Token；JWT 必须签名携带 deviceType 和 authType。需要注销即失效时开启 `yulinlin.security.jwt.refresh.enabled`，需要完整会话管理时自定义有状态实现。
- 环境检测、Cookie、refresh 轮换默认全部关闭，按 deviceType 分端开启，见[JWT 防盗用](security.md#ai-security-jwt-hardening)。环境检测写成 `env-check.<端>: [要检测的请求头, country]`，不列即不检测；列了 `country` **必须**注册 `CountryResolver` Bean 或配置 `jwt.country-header`，**禁止**在框架内硬编码某个 IP 库服务。
- Cookie 端的 Token **不会**出现在登录响应体，**禁止**再把 `SecurityUtil.getToken()` 写回响应；写请求**必须**带 CSRF 请求头。自定义 `LoginInterceptor` 在 Cookie 模式下**必须**继承 `JwtLoginInterceptor`。
- refresh 多实例部署**必须**使用 Redis 或自定义 `RefreshTokenStore`；客户端同一时间只能发起一次刷新，否则会被判定为重用而作废该设备的登录。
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

**环境要求**：JDK 25+，Spring Boot 4.1.x（框架基于 4.1.3 构建，对应 Spring Framework 7、Jackson 3）。要求业务项目同样使用 Spring Boot 4.1.x；运行在 Boot 3.5.x 的业务使用框架 3.x 制品。

<a id="ai-start-modules-本页导航"></a>
### 本页导航

- [模块选择](#ai-start-modules-模块选择)
- [统一版本（BOM）](#ai-start-modules-统一版本bom)

<a id="ai-start-modules-统一版本bom"></a>
### 统一版本（BOM）

所有模块的 artifactId 统一带 `yulinlin-` 前缀（如 `yulinlin-starter`、`yulinlin-mysql`），groupId 仍为 `com.yulinlin`。下文表格中的简称（starter、mysql 等）都指对应的 `yulinlin-*` 坐标。

引入多个模块时，先导入 BOM，各模块就不用再写版本：

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.yulinlin</groupId>
            <artifactId>yulinlin-bom</artifactId>
            <version>4.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.yulinlin</groupId>
        <artifactId>yulinlin-starter</artifactId>
    </dependency>
    <dependency>
        <groupId>com.yulinlin</groupId>
        <artifactId>yulinlin-mysql</artifactId>
    </dependency>
</dependencies>
```

BOM 只锁定框架自身模块的版本，不导入 Spring Boot 的依赖管理，业务项目的 Boot 版本不受影响。从 3.x 迁移的坐标与包名对照见 [4.0 业务迁移说明](../internal/boot4-migration.md)。

<a id="ai-start-modules-模块选择"></a>
### 模块选择

| 使用场景 | 依赖 |
| --- | --- |
| Spring Boot 和 MySQL ORM | `com.yulinlin:yulinlin-starter:4.0` + `com.yulinlin:yulinlin-mysql:4.0` |
| Spring Boot 和 SQLite ORM | starter + sqlite |
| Spring Boot 和 H2 本地 ORM | starter + h2 |
| Spring Boot 和 PostgreSQL ORM | postgresql；需要便利模型门面时再加 common 或 starter |
| Elasticsearch 检索 | starter + elasticsearch；没有事务，在 ORM 事务内直接执行，见 [Elasticsearch](datasources.md#ai-datasources-elasticsearch) |
| HTTP 工具 | http-client（独立可选模块，不依赖 ORM core），starter 已传递引入 |
| 反射、深克隆、JSON | lang |
| JSON 接口请求/响应加密、限流、权限协议 | security；Web 能力需要 Spring MVC，独立于 ORM 数据库模块 |
| 用户登录与请求身份恢复 | security-jwt（无状态），自动依赖 security；业务提供 UserStore。有状态登录自定义 ISecurityManager，见[安全选型与扩展](security.md#ai-security-modules-jwt-与有状态登录) |
| 慢数据库操作与内置管理页面 | monitor；依赖 monitor-core 和 Spring MVC。只要监控与 SQL 风险检测、不要页面时只引入 monitor-core |
| 外部 AI 调用业务工具（`@McpTool`）、令牌管理 | mcp-spring-boot-starter + mcp-store-orm；复用 security 和 starter，本身不带工具，见 [MCP 接入](#ai-mcp-integration) |
| 外部 AI 运维服务器（命令、sh 脚本、进程、服务器信息） | 再加 mcp-tools-ops；引入后仍需打开 `yulinlin.mcp.tools.ops.command.enabled` 等开关，见 [AI 运维](#ai-mcp-ops) |
| 外部 AI 读取项目数据（JDBC / ES）、修改数据 | 再加 mcp-tools-data；配置 `yulinlin.mcp.tools.data.groups`，见 [数据工具](#ai-mcp-data) |
| 外部 AI 在服务端做 JavaScript 数据分析 | 再加 mcp-tools-script（依赖 mcp-tools-data，带 GraalJS），见 [数据工具](#ai-mcp-data-data-analyze) |
| 增量同步 / MySQL、PostgreSQL 全量续传 | data-sync + 源/目标数据库模块；默认关闭，依赖公共 jdbc，不自带数据库驱动和 Web 页面 |
| 缓存公共协议与 `CacheClient` | cache-core；由 core 和具体缓存 Provider 传递引入，业务通常不需要单独声明 |
| 可选查询缓存 | cache-caffeine、cache-ehcache、cache-redis 可共存；单实现自动选择，多个实现用 yulinlin.cache.default 指定 ORM 默认缓存，客户端可指定名称 |
| 接口式 Repository（方法名推导查询） | repository，见 [Repository](orm.md#ai-orm-repository) |
| 实体基类、Model Wrapper、树和 ID | common |
| 示例或基准 | admin，不作为业务依赖 |

框架不提供 MongoDB 模块；文档型数据建议使用 PostgreSQL 的 jsonb 整字段存储，见 [PostgreSQL JSON 整字段存储](datasources.md#ai-datasources-postgresql-json-整字段存储)。

依赖应来自团队制品仓库或同一份源码的发布产物，不假设已发布 Maven Central。同组模块保持相同版本和构建来源。Lombok 示例需要业务项目提供 Lombok 与注解处理；不使用它时手写 getter/setter。

只需要 HTTP 工具时单独引入 http-client，它只依赖 lang、spring-web 和 Jackson，不会带入 ORM 自动配置；core 不依赖 spring-web。只使用公共 JDBC Session 时，数据库模块不强制依赖 common/starter。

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
| 调用业务方法（查订单、改状态等） | `mcp-spring-boot-starter` | [业务工具](#ai-mcp-tools) |
| 运维这台服务器：执行命令和 sh 脚本、看进程、看服务器信息 | + `mcp-tools-ops` | [AI 运维](#ai-mcp-ops) |
| 读取项目数据（JDBC / ES）、修改数据 | + `mcp-tools-data` | [数据工具](#ai-mcp-data) |
| 在服务端做大数据量、跨表跨库的分析 | + `mcp-tools-data` + `mcp-tools-script` | [数据工具](#ai-mcp-data-data-analyze) |

几类能力可以同时引入。starter 本身不带任何工具，工具都来自你写的 `@McpTool` 或上面的可选模块。

无论哪个场景，都先按顺序完成以下 7 步。前 5 步是代码和配置，后 2 步是运行时操作。

<a id="ai-mcp-integration-前提"></a>
### 前提

- JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、框架 4.0。
- yulinlin 全家桶场景：应用已经选好登录模块（security-jwt，或自定义 `ISecurityManager`），并接入了至少一个 ORM 数据源。见[安全模块选型](security.md#ai-security-modules)。
- 不用 yulinlin 的 security 或 ORM 时也能接入，需要自己提供几个 Bean，见[不使用全家桶](#ai-mcp-integration-不使用全家桶)。

<a id="ai-mcp-integration-1-引入依赖"></a>
### 1. 引入依赖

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

<a id="ai-mcp-integration-2-最小配置"></a>
### 2. 最小配置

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
- 调用审计默认不落库，写到 logger `yulinlin.mcp.audit`（一行一个 JSON），见[审计](#ai-mcp-extension-审计)。

全部配置项见[配置](#ai-mcp-configuration-完整配置)。

<a id="ai-mcp-integration-3-授予权限"></a>
### 3. 授予权限

默认授权器 `RbacMcpAuthorizer` 读取账号权限码中以 `mcp:` 开头的部分（security 模块的 `IUserDetails` 权限）：

| 权限码 | 含义 |
| --- | --- |
| `mcp:use` | 可以使用 MCP：签发自己的令牌、用令牌连接。等价于 `mcp:mcp:*:use` |
| `mcp:manage` | 管理所有人的令牌、为他人签发、设置令牌 `attributes`、启停 MCP、查看审计、查看其他令牌创建的后台任务 |
| `mcp:tool:<工具名>:invoke` | 调用某个工具，例如 `mcp:tool:order_query:invoke`；每段都支持 `*` 通配和 `\|` 备选，例如 `mcp:tool:order.*:invoke` |
| `mcp:data:<组>:read\|write` | 数据工具按数据源组的权限，见[数据工具](#ai-mcp-data-权限) |
| `mcp:host:<instance-id>:<action>` | 运维工具按实例的权限，见[AI 运维](#ai-mcp-ops-权限) |
| `mcp:prompt:<模板名>:get` | 获取提示词模板，例如 `mcp:prompt:data.*:get`，见[提示词模板](#ai-mcp-prompts-权限) |
| `mcp:*` | 全部 MCP 权限 |

规则：

- 一次工具调用需要的每条权限都要同时满足：**令牌 scope 覆盖** 且 **所属账号当前拥有**。管理员身份也不能越过令牌的 scope。
- `mcp:manage` 不包含 `mcp:use` 或工具权限。只有管理权限的账号可以管理令牌、暂停 MCP，但给自己签发令牌仍然需要 `mcp:use`。
- 工具权限不代替数据权限。工具内部仍要按业务规则判断能访问哪些数据。
- 账号快照按 `yulinlin.mcp.auth.token.cache-seconds` 缓存；授权器只读内存快照，不查库。

权限判断不想用 RBAC 权限码时，提供自己的 `McpAuthorizer` Bean，见[扩展点](#ai-mcp-extension-授权mcpauthorizer)。

<a id="ai-mcp-integration-4-放行-mcp-入口"></a>
### 4. 放行 `/mcp` 入口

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

<a id="ai-mcp-integration-5-注册业务工具"></a>
### 5. 注册业务工具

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

DTO 写法、上下文参数、按参数追加权限（`@McpPermission`）、审计字段（`@McpAudit`）等详见[业务工具](#ai-mcp-tools)。想给用户提供固定操作步骤的菜单，用 `@McpPrompt` 注册[提示词模板](#ai-mcp-prompts)。

如果希望 AI 直接读取项目数据（JDBC、Elasticsearch）或在服务端做数据分析，引入 `mcp-tools-data` 并配置 `yulinlin.mcp.tools.data.groups: ["*"]`，见 [数据工具](#ai-mcp-data)。

<a id="ai-mcp-integration-6-启用并签发令牌运行时"></a>
### 6. 启用并签发令牌（运行时）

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

管理接口需要 security + starter（`R`）+ spring-webmvc，且容器里有 `ISecurityManager` Bean；任一条件不满足时不注册管理接口，`/mcp` 照常工作，此时可以在 Java 里调用 `McpTokenService` 签发（见[令牌管理](#ai-mcp-tokens-java-调用)）。

<a id="ai-mcp-integration-7-配置外部客户端"></a>
### 7. 配置外部客户端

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

客户端必须支持自定义 Bearer 请求头。目前不支持 OAuth 自动发现，只支持 OAuth 的客户端暂时无法直接接入。协议细节见[客户端协议](#ai-mcp-configuration-客户端协议)。

<a id="ai-mcp-integration-不使用全家桶"></a>
### 不使用全家桶

外部项目只需引入 `mcp-spring-boot-starter` 并设置 `yulinlin.mcp.enabled=true`、`application-id`。按场景提供 Bean：

| 场景 | 应用需要提供的 Bean |
| --- | --- |
| 同时引入 `mcp-store-orm` + `security`（yulinlin 全家桶） | 无 |
| 不引入 `mcp-store-orm` | `TokenStore`、`SettingStore`（必需）；`IdempotencyStore`、`TaskStore` 可选（实验性） |
| 不引入 `security` | `AccountResolver`（按 accountId 加载账号与权限码） |
| 可选替换 | `AuditSink`（默认 `LogAuditSink`）、`AuditQuery`（提供后才有审计 / 用量接口）、`McpAuthorizer`（默认 RBAC）、`RateLimiter`、`InvalidationBus`、`McpAuthenticator`（追加认证器） |

- 缺少必需 Bean 时启动失败，错误信息列出缺少的类型，不会在第一次调用时才报错。
- Servlet 端点需要 Servlet Web 应用 + spring-webmvc；非 Web 应用仍可直接调用 `McpServer`。
- 自己实现存储时，测试类继承 `mcp-api` test-jar 里的契约基类（`TokenStoreContract` 等），与 ORM 实现跑同一组用例，见[扩展点](#ai-mcp-extension-存储)。

<a id="ai-mcp-integration-接入检查清单"></a>
### 接入检查清单

- [ ] 依赖版本与应用一致（4.0）；使用默认存储时引入了 `mcp-store-orm`
- [ ] 配置了 `enabled`、稳定的 `application-id`；多副本时每个副本 `instance-id` 不同；多数据源时配置了 `store.group`
- [ ] 账号授予了 `mcp:use`、需要的工具权限（`mcp:tool:...:invoke`）；管理员授予了 `mcp:manage`
- [ ] 只放行了 `/mcp`，`/api/mcp/**` 仍然需要登录和 CSRF
- [ ] 业务全局异常处理里映射了 `IllegalArgumentException`（见[响应与错误格式](#ai-mcp-tokens-response-format)）
- [ ] 每个工具内部都做了数据权限判断
- [ ] 只引入需要的可选模块；引入 `mcp-tools-ops` 时只在需要的机器上打开命令开关，并按[安全建议](#ai-mcp-ops-安全建议)使用专门的系统账号和运维令牌
- [ ] 全局开关已打开，令牌已签发，客户端已配置

---

<a id="ai-mcp-tools"></a>
<!-- source: doc/mcp/tools.md -->
<a id="ai-mcp-tools-mcp-业务工具"></a>
## MCP 业务工具

[文档首页](../README.md) / [MCP](../mcp/README.md)

外部 AI 只能看到 `tools/list` 返回的工具定义：名称、说明、`inputSchema`、`outputSchema`、`annotations`。它读不到项目文档、Java 注释或 Swagger 页面，所以**工具和字段的说明必须写进注解或 Schema 里**。

推荐用 `@McpTool` 注册工具。动态结构或特殊序列化的场景，在 `@McpTool` 上[手写 Schema](#ai-mcp-tools-手写-schema) 即可；需要完全自己控制工具定义时才用[显式注册](#ai-mcp-tools-显式注册)。

<a id="ai-mcp-tools-用注解注册"></a>
### 用注解注册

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

<a id="ai-mcp-tools-注解"></a>
#### 注解

| 注解 | 说明 |
| --- | --- |
| `@McpTool` | `name`：工具名，1–128 位字母、数字或 `_.-`，全局唯一，重复会导致启动失败；建议用 `业务.动作` 或 `业务_动作` 风格，方便令牌按前缀授权（如 `order.*`）。`description`：必填，写清楚做什么、什么时候用、会不会修改数据、结果里的 id 接下来传给哪个工具。`title`：可选展示名。`readOnly`（默认 false）、`destructive`（默认 true，只读工具忽略）、`idempotent`、`openWorld`：映射到协议的 annotations；`readOnly=true` 的工具审计异步写入，可以被令牌范围 `@readonly` 覆盖。`inputSchema` / `outputSchema`：可选，手写的参数 / 返回值 Schema（JSON 文本或 `classpath:` 资源），留空时自动生成，见[手写 Schema](#ai-mcp-tools-手写-schema) |
| `@McpPermission` | 除 `tool:<name>:invoke` 外还需要的权限，可重复。id 里可以用 `{JSON Pointer}` 引用参数，例如 `@McpPermission("order:{/shopId}:write")`；引用的参数缺失或不是标量时返回 INVALID_ARGUMENT |
| `@McpAudit` | 写进审计 target 的参数字段（JSON Pointer，例如 `/id`）。只列可以公开展示的标识，不要记录命令原文、文件内容、令牌。未声明时审计不记录任何参数 |

`@McpPermission` 声明的权限和工具权限一样：令牌 scope 必须覆盖、账号必须拥有（RBAC 权限码 `mcp:order:shop-1:write`、`mcp:order:*:write`）。

<a id="ai-mcp-tools-方法签名"></a>
#### 方法签名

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

<a id="ai-mcp-tools-mcpcallcontext"></a>
#### `McpCallContext`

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

`attributes` 适合做数据范围限制，例如租户、目录、项目，用法见[业务属性](#ai-mcp-tokens-业务属性attributes)。约定一个键名，在工具中读取并校验即可。缺少属性时应当拒绝，而不是放开全部数据。

<a id="ai-mcp-tools-自动生成-schema-的规则"></a>
### 自动生成 Schema 的规则

Schema 由 [victools jsonschema-generator](https://github.com/victools/jsonschema-generator) 生成（JSON Schema 2020-12），框架在它的 Jackson、Jakarta Validation、Swagger 模块之上补了几条规则（见下）。需要改动时有三条路，按影响范围从小到大：在 `@McpTool` 上[手写 Schema](#ai-mcp-tools-手写-schema)、注册 [`SchemaCustomizer`](#ai-mcp-tools-schemacustomizer)、[显式注册](#ai-mcp-tools-显式注册)整个工具。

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

<a id="ai-mcp-tools-手写-schema"></a>
#### 手写 Schema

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

<a id="ai-mcp-tools-schemacustomizer"></a>
#### SchemaCustomizer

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

只想替换 Schema 时用上面的[手写 Schema](#ai-mcp-tools-手写-schema)即可。需要完全自己控制工具定义时（参数绑定、权限、审计字段都自己写），注册 `ToolProvider` Bean，用 `ToolDefinition.builder` 构造。同名工具与 `@McpTool` 冲突时启动报错。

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
- 可以覆盖 `instructions(Set<String> visibleTools)`，给连接时的 [instructions](#ai-mcp-configuration-服务说明instructions) 补充一段使用说明。参数是当前令牌能看到的工具名；本 Provider 的工具一个都不可见时返回 null，避免 AI 读到讲自己用不了的工具的说明。`mcp-tools-data`、`mcp-tools-ops` 就是这样提供各自说明的。
- 资源（`resources/list`、`resources/read`）用 `ResourceProvider` 注册，读取权限由 `permissions(uri)` 声明（默认 `resource:<uri>:read`），例如数据工具的表结构资源用 `data:{group}:read`。

<a id="ai-mcp-tools-调用结果与错误"></a>
### 调用结果与错误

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

---

<a id="ai-mcp-prompts"></a>
<!-- source: doc/mcp/prompts.md -->
<a id="ai-mcp-prompts-mcp-提示词模板"></a>
## MCP 提示词模板

[文档首页](../README.md) / [MCP](../mcp/README.md)

提示词模板（MCP prompts）是服务端提供的预设提示词。客户端会把它们列成菜单（例如在 Claude 里输入 `/`），用户选一个、填几个参数，客户端就把生成的提示词发给 AI。适合把业务专家的操作步骤固化下来，例如“排查订单异常：先查订单、再查支付流水、最后给出结论”。

和工具的区别：工具由 AI 自己决定何时调用；模板由用户主动选择，用来引导 AI 按固定步骤使用工具。

<a id="ai-mcp-prompts-用注解注册"></a>
### 用注解注册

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

<a id="ai-mcp-prompts-实现-promptprovider"></a>
### 实现 `PromptProvider`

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

`PromptProvider` 是稳定的扩展点。自己的实现可以继承 `mcp-api` test-jar 里的 `PromptProviderContract` 跑契约测试，见[扩展点](#ai-mcp-extension-契约测试)。

<a id="ai-mcp-prompts-权限"></a>
### 权限

调用方要看到并获取一个模板，需要同时满足：

1. `prompt:<模板名>:get` 被令牌 scope 覆盖，并且账号拥有（RBAC 权限码 `mcp:prompt:<模板名>:get`，支持 `*` 和 `|`，例如 `mcp:prompt:data.*:get`）；
2. 模板要求的每个工具（`tools` / `requiredTools`）都已注册，并且调用方能调用（`tool:<工具名>:invoke`，同样要 scope 覆盖且账号拥有）。

- 令牌 scope 为 `*` 时不收窄；`@readonly` 覆盖所有 `prompt:*:get`，但不覆盖写工具，所以引导写工具的模板（如 `data.safe_modify`）对 `@readonly` 令牌不可见。
- 只写工具名的 scope（例如 `["data.query"]`）不包含任何模板，需要另外写上 `prompt:...:get`。
- 模板本身不执行任何操作，AI 按模板调用工具时，每次调用仍按工具和数据权限单独授权。

<a id="ai-mcp-prompts-内置模板"></a>
### 内置模板

| 模板 | 模块 | 要求的工具 | 参数 | 内容 |
| --- | --- | --- | --- | --- |
| `data.safe_modify` | `mcp-tools-data`（配置了 `write-groups`） | `data.schema`、`data.query`、`data.execute` | `group`、`change` | 确认表结构 → 查出并抽样受影响数据 → `dryRun=true` 预演 → 告知影响行数并等待确认 → 带 `expectAffectedRows` 正式执行 → 失败或结果未知时先核对，不自动重试 |
| `data.analyze_table` | `mcp-tools-data` | `data.schema`、`data.query` | `group`、`table`、`question`（可选） | 确认字段含义 → 用聚合查询计算 → 数据量大时用 `data.analyze` → 结论附依据 |
| `ops.diagnose_load` | `mcp-tools-ops`（打开 `process.enabled`） | `server_info`、`process_list` | `symptom`（可选） | 只读收集 CPU、内存、磁盘和进程信息，可以用只读命令确认；任何变更只作为建议，等用户同意 |

内置模板由 `DataPrompts`、`OpsPrompts` Bean 提供，都带 `@ConditionalOnMissingBean`，可以注册同类型 Bean 替换。工具说明里仍保留关键安全规则（例如 `data.execute` 必须先预演），模板只是把完整步骤写清楚。

<a id="ai-mcp-prompts-协议"></a>
### 协议

- 只有存在模板（`PromptProvider` Bean 或 `@McpPrompt` 方法）时，`initialize` / `server/discover` 才声明 `prompts` 能力，`prompts/list`、`prompts/get` 才可用；否则返回 `-32601`。
- `prompts/list` 不分页，只返回调用方可见的模板，包含 `name`、`title`、`description`、`arguments[{name, description, required}]`。
- `prompts/get` 的 `arguments` 必须是字符串值的对象。看不到的模板返回 HTTP 403 / `-32003`，不存在的模板或参数错误返回 `-32602`。
- 新版协议（2026-07-28）请求头 `Mcp-Name` 必须与 `params.name` 一致，见[客户端协议](#ai-mcp-configuration-客户端协议)。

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

令牌通过 `TokenStore` 保存。引入 `mcp-store-orm` 时默认表为 `yulinlin_mcp_token`，启动时由 ORM 自动建表，数据按 `application-id` 隔离；不引入时由应用提供 `TokenStore` Bean，见[存储](#ai-mcp-extension-存储)。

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
    auth:
      token:
        max-ttl-days: 0            # 非管理员签发/续期的最长有效天数；0 不限（允许永久）
        max-per-owner: 50          # 每个账号未撤销令牌上限；0 不限
        cache-seconds: 10          # 令牌与账号快照的内存缓存刷新间隔；0 关闭，最大 300
        max-rotate-grace-seconds: 604800  # 轮换宽限期上限，最大 30 天
```

令牌数量通常很少，模块会把整张令牌表加载到内存，认证时不查库，不存在的 `keyId` 也不会打到数据库。每隔 `cache-seconds` 秒重新加载一次；本实例的修改会通过 `InvalidationBus` 让缓存立即失效。多实例部署时，默认的 `LocalInvalidationBus` 只通知本实例，其他实例最多延迟 `cache-seconds` 才能看到禁用或撤销；需要立即生效时提供跨实例的 `InvalidationBus`（见[扩展点](#ai-mcp-extension-一览)），或者把 `cache-seconds` 设为 0（每次请求都按 `keyId` 查库）。

<a id="ai-mcp-tokens-权限规则"></a>
### 权限规则

| 角色 | 能做什么 |
| --- | --- |
| 有 `mcp:use` 的账号 | 查看、签发、修改、轮换、禁用、启用、撤销、删除**自己的**令牌 |
| 有 `mcp:manage` 的账号 | 管理所有人的令牌；为其他账号签发；设置 `attributes`；不受 `max-ttl-days` 限制 |

- 令牌所属账号必须拥有 `mcp:use`，签发才会成功；之后每次连接也会检查所属账号当前是否仍有 `mcp:use`。
- 范围只能收窄：签发和修改时，范围里**不含通配**的每一项权限都会校验——工具必须存在（否则 400 `未知工具`），所属账号必须拥有该权限（否则 403）。每次调用时还会按账号当前权限再校验一次。
- 访问不属于自己的令牌时返回 404，不暴露令牌是否存在。

<a id="ai-mcp-tokens-范围scope"></a>
### 范围（scope）

scope 是令牌能使用的权限集合，每一项是一个 `type:id:action` 模式，与账号权限码（去掉 `mcp:` 前缀）写法相同。每段都支持 `*` 通配和 `|` 备选。

| 写法 | 规范形式 | 含义 |
| --- | --- | --- |
| `*` 或省略 | `*` | 不收窄：继承所属账号的全部 MCP 权限。不能和其他项混用 |
| `order_query` | `tool:order_query:invoke` | 精确工具名，与 `GET /api/mcp/tools` 返回的 `name` 一致 |
| `order.*` | `tool:order.*:invoke` | 工具名前缀通配 |
| `@readonly` | `@readonly` | 所有 `readOnly=true` 的工具 |
| `tool:order_query\|order_list:invoke` | 原样 | 完整三元组，可用 `\|` 列出多个 |
| `data:orders:read` | 原样 | 工具按参数追加的权限，例如数据源组、运维实例，见[数据工具](#ai-mcp-data-权限)、[AI 运维](#ai-mcp-ops-权限) |
| `host:*:read` | 原样 | 任意实例的只读运维权限 |
| `prompt:data.*:get` | 原样 | 获取提示词模板，见[提示词模板](#ai-mcp-prompts-权限) |

规则：

- 一次调用需要的**每一条**权限（`tool:x:invoke` 加上工具按参数追加的权限）都必须被 scope 覆盖，并且所属账号当前拥有。只写 `order_query` 的令牌不能调用需要 `data:orders:read` 的工具参数。
- `@readonly` 覆盖只读工具需要的全部权限（包括工具追加的权限）和所有 `prompt:*:get`，但账号本身仍须拥有。
- 最多 256 项，不能为空数组。**保存和返回的都是规范形式**：简写会展开成 `tool:...:invoke`，重复项去重。
- `tools/list` 只返回令牌和账号都允许调用的工具。

前端用勾选框编辑 scope 时，可以直接拿 `scope` 与 `GET /api/mcp/tools` 返回的 `permission`（例如 `tool:order_query:invoke`）比较：

- `["*"]`：全部
- 每一项都等于某个工具的 `permission`：可以用勾选框编辑
- 包含通配、`|`、`@readonly` 或非 `tool:` 的权限：属于高级写法，勾选框无法完整表达，按文本展示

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

只有 `mcp:manage` 可以设置或修改 `attributes`，防止普通用户给自己放宽数据范围。键名限 1–64 位字母、数字或 `_.:-`，值最多 1024 字符，最多 32 项。

<a id="ai-mcp-tokens-ip-白名单与限流"></a>
### IP 白名单与限流

- `allowedIps`：单个 IP 或 CIDR，支持 IPv4 和 IPv6，最多 32 项。空列表表示不限制。IP 取自 `request.getRemoteAddr()`，部署在反向代理后面时需要配置 `server.forward-headers-strategy`。
- `rateLimit`：每分钟最多调用次数，0 表示不限。默认 `LocalRateLimiter` 按单实例计数，多实例共享计数时提供自己的 `RateLimiter` Bean。超出时返回 HTTP 429。

<a id="ai-mcp-tokens-轮换"></a>
### 轮换

轮换会重新生成 `secret`，`keyId` 保持不变。`graceSeconds` 内旧令牌仍然可用，方便客户端平滑切换；传 0 表示旧令牌立即失效。撤销会让宽限期内的旧令牌一起失效。

<a id="ai-mcp-tokens-管理接口"></a>
### 管理接口

默认前缀为 `/api/mcp`（`yulinlin.mcp.management.path`），使用网页登录身份（`@ApiLogin`），返回 `R` 包装。所有请求都校验 Origin（与 `yulinlin.mcp.transport.allowed-origins` 一致）；写请求还必须带 `X-MCP-Action: mcp-management`。令牌相关响应都设置了 `Cache-Control: no-store`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/mcp` | `{enabled, manager, canUse}`：全局开关、当前账号是否有 `mcp:manage`、是否有 `mcp:use` |
| PUT | `/api/mcp` | `{"enabled":true}` 打开或暂停 MCP（写入 `SettingStore`），要求 `mcp:manage` |
| GET | `/api/mcp/tools` | 当前账号有权调用的工具 `[{name, description, readOnly, permission}]`，供选择范围 |
| GET | `/api/mcp/credentials?owner=&status=&keyword=&page=1&size=20` | 分页列表，返回 `{items, total, page, size}`。`status` 取 `ACTIVE`、`DISABLED`、`EXPIRED`、`REVOKED`；`keyword` 模糊匹配名称或精确匹配 keyId；非管理员只能查自己的 |
| GET | `/api/mcp/credentials/{id}` | 详情 |
| POST | `/api/mcp/credentials` | 签发，返回 `{credential, token}`，`token` 只出现这一次 |
| PATCH | `/api/mcp/credentials/{id}` | 修改 `name`、`remark`、`expiresAt`、`scope`、`attributes`、`allowedIps`、`rateLimit`；字段为 null 或不传表示不改。`ownerId` 签发后不能改 |
| POST | `/api/mcp/credentials/{id}/rotate` | `{"graceSeconds":3600}`，返回新 `token` |
| POST | `/api/mcp/credentials/{id}/disable` | 禁用 |
| POST | `/api/mcp/credentials/{id}/enable` | 启用 |
| POST | `/api/mcp/credentials/{id}/revoke` | 撤销，不可恢复 |
| DELETE | `/api/mcp/credentials/{id}` | 物理删除，只限已撤销或已过期 |
| GET | `/api/mcp/credentials/{id}/usage` | 该令牌最近 50 条审计记录。**只有容器中有 `AuditQuery` Bean 时才注册** |
| GET | `/api/mcp/audit?credentialId=&accountId=&tool=&from=&to=&page=1&size=50` | 审计查询，要求 `mcp:manage`。同样只在有 `AuditQuery` 时注册 |

默认审计只写日志（`LogAuditSink`），没有 `AuditQuery`，所以默认没有最后两个接口。需要在页面上查审计时，把审计写进自己的存储并实现 `AuditQuery`，见[审计](#ai-mcp-extension-审计)。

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

错误分两类：

- `com.yulinlin.data.mcp.api.error.McpException`（401、403、404、409、429）：**由管理接口自己处理**，返回对应的 HTTP 状态码，`R.code` 与状态码一致，`msg` 是可以直接展示给用户的原因。
- `IllegalArgumentException`（参数不合法）：交给业务的全局异常处理，框架不注册全局拦截器，报错格式和业务其他接口保持一致。需要在已有的 `@RestControllerAdvice` 里映射成 400：

```java
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<R<?>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(R.fail(400, e.getMessage()));
    }

    // ……业务原有的兜底处理
}
```

同一个类里 Spring 会优先匹配更具体的异常类型，不会被兜底的 `Exception` 处理盖掉；如果兜底处理在另一个 `@Order` 更高的 `@RestControllerAdvice` 里，需要把这个方法放进同一个类或给它更高优先级。没有映射时，参数错误会按业务兜底处理返回（通常是 500 或“系统繁忙”）。

| HTTP | 什么时候 |
| --- | --- |
| 400 | 参数不合法：工具名不存在（`未知工具: x`）、scope 写法错误或超过 256 项、过期时间早于现在、超过 `max-ttl-days`、名称超过 60 字或备注超过 255 字、没有要修改的字段等 |
| 401 | 没有网页登录 |
| 403 | 没有权限：所属账号没有 `mcp:use`，或 scope 里有它没有的权限；为他人签发、设置 `attributes`、启停 MCP、看审计需要 `mcp:manage`；缺少 `X-MCP-Action` 请求头或 Origin 校验失败 |
| 404 | 令牌不存在，或者不属于当前账号（不区分这两种情况） |
| 409 | 并发修改冲突（重新读取后再改）；修改已撤销的令牌；删除还没撤销或过期的令牌 |
| 429 | 该账号未撤销的令牌数量已达 `max-per-owner` 上限 |

```json
{"code": 403, "ok": false, "msg": "所属账号没有权限: data:orders:write", "data": null}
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

管理接口用的是**网页登录身份**（和业务其他接口一样的登录 Token 或 Cookie），不是 MCP 令牌。写请求额外带 `X-MCP-Action: mcp-management`，并且从同源页面发出（跨域页面要把来源加进 `yulinlin.mcp.transport.allowed-origins`）。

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
const tools = await api('/tools');                   // [{name, description, readOnly, permission}]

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

<a id="ai-mcp-tokens-管理操作审计"></a>
### 管理操作审计

每次签发、修改、轮换、禁用、启用、撤销、删除都会产生一个 `McpTokenEvent`（动作、操作后的令牌、操作人、IP、变化字段和时间，不含 token 或 hash），由 `TokenAuditListener` 写入 `AuditSink`：

- `tool` 为 `token.<动作>`，例如 `token.issue`、`token.revoke`；
- `accountId` 是操作人，`credentialId` 是被操作的令牌；
- `target` 只记录 `keyId`、`ownerId`、来源 IP 和变化的字段名。

内容没有变化的修改不会产生审计。签发、撤销时要发通知或同步到其他系统，实现自己的 `AuditSink`（或包装默认的 `LogAuditSink`），按 `tool` 以 `token.` 开头的记录处理即可，见[审计](#ai-mcp-extension-审计)。审计写入失败只记录日志，不会回滚已完成的操作。

<a id="ai-mcp-tokens-java-调用"></a>
### Java 调用

没有管理接口（例如不引入 security）或需要在后台任务里签发时，直接调用 `McpTokenService`：

```java
@Autowired McpTokenService tokens;
@Autowired AccountResolver accounts;

var actor = new McpTokenService.Actor(accounts.load(currentUserId), request.getRemoteAddr());
var issued = tokens.issue(actor, new McpTokenService.IssueRequest(
        "nightly-job", null, null, null, List.of("@readonly"), null, null, null));
String token = issued.token();          // 只返回这一次
tokens.rotate(actor, issued.credential().id(), 3600);
tokens.revoke(actor, issued.credential().id());
```

`IssueRequest` 参数顺序为 `name, remark, ownerId, expiresAt, scope, attributes, allowedIps, rateLimit`。`Actor` 的账号必须来自服务端认证，不能直接使用客户端提交的用户 ID。

<a id="ai-mcp-tokens-扩展"></a>
### 扩展

- 换存储：实现 `TokenStore`，见[存储](#ai-mcp-extension-存储)。
- 增加 OAuth、SSO、网关签名等认证方式：实现 `McpAuthenticator`，见[认证方式](#ai-mcp-extension-认证方式mcpauthenticator)。
- 多实例立即失效、共享限流：实现 `InvalidationBus`、`RateLimiter`，见[扩展点](#ai-mcp-extension-一览)。

---

<a id="ai-mcp-ops"></a>
<!-- source: doc/mcp/ops.md -->
<a id="ai-mcp-ops-mcp-ai-运维命令脚本与进程"></a>
## MCP AI 运维：命令、脚本与进程

[文档首页](../README.md) / [MCP](../mcp/README.md)

业务项目引入 `mcp-tools-ops`，打开开关并签发令牌后，外部 AI（Claude、Cursor 等）就能通过 MCP 在这台服务器上执行命令和 sh 脚本、跟进后台任务、查看和停止进程、查看服务器信息，帮你排查和运维。

**执行权限等同于应用进程的系统账号，不是沙箱。** 拿到能调用 `command_execute` 且覆盖 `host:<实例>:exec` 的令牌，就等于拿到了这台机器上这个账号的 shell。开启前请先看完[安全建议](#ai-mcp-ops-安全建议)。

<a id="ai-mcp-ops-能做什么"></a>
### 能做什么

| 开关 | 工具 | 用途 |
| --- | --- | --- |
| `command.enabled` | `command_execute` | 用 shell 执行命令或多行脚本（如 `bash /opt/scripts/deploy.sh`），立即返回后台任务 |
| | `task_list`、`task_get`、`task_output`、`task_cancel` | 查看任务、读取输出、取消任务 |
| `process.enabled` | `process_list`、`process_stop` | 查看进程的 CPU、内存、启动参数；按身份停止进程 |
| `monitor.enabled` | `server_info` | 当前服务器 / 容器的系统、Java、CPU、内存、磁盘、网卡 |

打开 `process.enabled` 后还会提供内置[提示词模板](#ai-mcp-prompts-内置模板) `ops.diagnose_load`（排查服务器负载），需要 `prompt:ops.diagnose_load:get` 权限。

这些工具都通过 `tools/list` 发布了完整的输入输出 Schema 和逐字段说明，连接时的 [instructions](#ai-mcp-configuration-服务说明instructions) 里也会按令牌能用的工具自动加上使用要点，AI 不需要读本文档就能用。

<a id="ai-mcp-ops-接入"></a>
### 接入

前提：已按[快速接入](#ai-mcp-integration)完成核心模块的接入（权限、放行 `/mcp`、管理接口可用）。

1. 引入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-tools-ops</artifactId>
    <version>4.0</version>
</dependency>
```

2. 打开需要的开关。引入模块后仍需显式打开，默认全部关闭：

```yaml
yulinlin:
  mcp:
    enabled: true
    application-id: order-service
    instance-id: server-01            # 每台服务器必须不同：权限、审计和任务都按它区分机器
    tools:
      ops:
        command:
          enabled: true
          shell: /bin/bash
          default-timeout-seconds: 3600 # 0 不限时，最大 604800
          max-concurrent: 4             # 本机同时运行的命令数，1–256
          max-command-bytes: 65536      # 命令原文上限
          max-output-bytes: 8388608     # 每个任务最多保存 8 MiB 输出
          audit-command: true           # 审计记录命令原文（默认开）
          output-directory: mcp-data    # 输出文件目录
          retention: 30d                # 已结束任务及其输出的保留时间
          max-memory-tasks: 2000        # 没有 TaskStore 时内存里最多保留的任务数
        process:
          enabled: true
        monitor:
          enabled: true
```

3. 给运维账号授予权限（RBAC 权限码，见下面的[权限](#ai-mcp-ops-权限)），再签发一个运维专用令牌，建议同时设置 IP 白名单：

```json
POST /api/mcp/credentials
{"name": "运维助手", "scope": ["command_execute", "task_*", "process_*", "server_info", "host:server-01:*"], "allowedIps": ["10.0.0.0/8"]}
```

令牌范围写法见[令牌管理](#ai-mcp-tokens-范围scope)。`task_*` 是前缀通配，等价于 `task_list`、`task_get`、`task_output`、`task_cancel`；`host:server-01:*` 覆盖这台机器的全部运维动作。

4. 在 AI 客户端里配置这台服务器：地址 `https://<这台服务器>/mcp`，请求头 `Authorization: Bearer ylmcp_...`。

<a id="ai-mcp-ops-权限"></a>
### 权限

调用运维工具除了工具本身的 `tool:<工具名>:invoke`，还需要按实例（`yulinlin.mcp.instance-id`）的权限。两类权限都必须**同时被令牌 scope 覆盖且账号拥有**（账号权限码加 `mcp:` 前缀）：

| 工具 | 追加的权限 | 账号权限码示例 |
| --- | --- | --- |
| `server_info` | `host:<实例>:read` | `mcp:host:server-01:read` |
| `process_list` | `host:<实例>:process-read`（可以看到完整启动参数） | `mcp:host:server-01:process-read` |
| `process_stop` | `host:<实例>:process-stop` | `mcp:host:server-01:process-stop` |
| `command_execute`、`task_cancel` | `host:<实例>:exec` | `mcp:host:server-01:exec` |
| `task_list`、`task_get`、`task_output` | 无 | — |

- 实例段支持 `*` 和 `|`，例如 `mcp:host:*:read` 允许查看所有机器的服务器信息，`mcp:host:web-01|web-02:exec` 只允许在两台机器上执行命令。
- `task_*` 默认只能看到、取消**当前令牌**创建的任务。查看或取消其他令牌创建的任务，需要账号有 `mcp:manage` 且令牌 scope 覆盖 `mcp:*:manage`（scope 为 `*` 时自动覆盖）。
- 权限在每次调用时由工具链同步校验；命令开始执行后，令牌被撤销或过期不会终止已经在运行的进程，需要时用 `task_cancel` 或 `process_stop`。

<a id="ai-mcp-ops-多台服务器"></a>
### 多台服务器

**每台服务器单独配置一个 MCP 连接，直连机器，不要走负载均衡。**

- 命令在接到请求的那台机器上执行。连负载均衡地址时，AI 每次调用可能落到不同机器，它不知道自己在操作哪台。
- 任务输出只保存在执行它的机器上，`task_output` / `task_cancel` 必须打到同一台，打到其他机器返回 `CONFLICT`。

在 AI 客户端里按机器命名，例如 `order-01`、`order-02`，各自指向机器的 IP 或内网域名。

令牌有两种管理方式：

| 方式 | 配置 | 特点 |
| --- | --- | --- |
| 各自独立（默认） | MCP 数据存在每台服务器自己的数据源里 | 开箱即用；但每台都要单独签发和撤销令牌 |
| 共享一个 MCP 小库（推荐，多台时） | 每台服务器另配一个数据源指向同一个小库，`yulinlin.mcp.store.group` 指向它，所有服务器用**同一个** `application-id`、**不同的** `instance-id` | 签发一次所有机器可用，撤销一次全部失效（其他实例最多延迟 `auth.token.cache-seconds`）；任务记录集中，`task_list` 能看到所有机器的任务并带 `instanceId`。业务库不受影响；这个小库不可用时各机器的 MCP 都不可用 |

```yaml
# 共享 MCP 小库：每台服务器的配置（业务数据源保持原样）
yulinlin:
  mcp:
    application-id: ops          # 所有服务器相同，共享令牌、开关和任务记录
    instance-id: order-01        # 每台不同
    store:
      group: mcp                 # MCP 数据写到名为 mcp 的数据源
# 再声明一个名为 mcp 的数据源，所有服务器指向同一个 MySQL / PostgreSQL 库，见数据源文档
```

共享令牌时，用权限码限定机器，例如只给某个账号 `mcp:host:order-01:exec`，它的令牌就只能在 order-01 上执行命令。数据源的声明方式见[多数据源与默认组](datasources.md#ai-datasources-routing)。

<a id="ai-mcp-ops-后台命令"></a>
### 后台命令

```json
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"command_execute","arguments":{"command":"date; uptime","cwd":"/tmp","timeoutSeconds":30,"requestId":"inspect-001"}}}
```

- 默认执行器只支持 Linux，通过配置的 shell `-c` 执行，多行脚本、管道、`&&` 都可以用。工作目录必须是已存在的绝对路径，stdin 关闭，没有 PTY：交互式命令（`top`、`vim`、要求输入密码的 `sudo`）用不了，请用非交互写法，例如 `top -b -n 1`、`sudo -n`。
- 调用会立即返回任务，从 `data.id` 获取任务 ID，再用 `task_get` / `task_output` 跟进。HTTP 断开不会取消任务。不需要加 `&` 或 `nohup`；长期运行的服务应交给 systemd。
- 任务记录保存在 `TaskStore`（引入 `mcp-store-orm` 时为 `yulinlin_mcp_task` 表），先落库再启动进程。没有 `TaskStore` 时只保存在内存里（最多 `max-memory-tasks` 条），**应用重启后丢失**，工具说明里会写明这一点。
- `requestId` 需要 `IdempotencyStore`（`mcp-store-orm` 提供），在同一令牌内唯一：相同编号且参数相同会返回已有任务，参数不同返回 `CONFLICT`，多个实例并发提交也只会执行一次。没有 `IdempotencyStore` 时传 `requestId` 返回 `INVALID_ARGUMENT`。
- 超过 `max-concurrent` 时返回 `RATE_LIMITED`（带 `retryAfterMs`），这次的 `requestId` 会释放，可以用同一个编号重试。
- 状态：`queued`、`running`、`cancelling`、`succeeded`、`failed`、`cancelled`、`timed_out`、`unknown`。应用重启后，本实例原来活跃的任务会被标为 `unknown`，不会重跑，也不会按旧 PID 杀进程。
- 输出保存在 `output-directory/application-id/instance-id/output/<任务ID>.log`。超过上限后会继续读取并丢弃，同时标记 `truncated`。`offset` 是字节偏移，要无损拼接请使用 `base64`。超过 `retention` 的已结束任务及其输出会被定期清理。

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

每次调用都会写入审计（默认 `LogAuditSink` 写到 logger `yulinlin.mcp.audit`），运维工具额外记录：

| 工具 | 记录的字段 |
| --- | --- |
| 全部运维工具 | `instance`（`instance-id`，区分是哪台机器） |
| `command_execute` | `command`（命令原文，最多 512 字符）、`cwd`、`timeoutSeconds`、`requestId` |
| `task_get` / `task_output` / `task_cancel` | `taskId` |
| `process_stop` | `pid`、`force` |

`command_execute` 是写工具，审计开始记录写入失败时命令不会执行。命令里不要写明文密码，改用环境变量、配置文件或凭证管理工具。确实不能让命令原文进入审计时，配置 `command.audit-command: false`，审计里只记录命令长度（`commandLength`）。

<a id="ai-mcp-ops-管理接口"></a>
### 管理接口

`mcp-tools-ops` 不注册 REST 管理接口。管理员查看、取消所有任务时，用带 `mcp:*:manage` 的令牌调用 `task_*` 工具；需要页面时，业务可以直接调用 `CommandTasks` Bean（`list`、`get`、`output`、`cancel`）自己暴露接口，并自行做登录和权限校验。

<a id="ai-mcp-ops-安全建议"></a>
### 安全建议

- **用专门的系统账号运行应用**，不要用 root。需要提权的操作在 sudoers 里按命令白名单放开，并加 `NOPASSWD`，AI 用 `sudo -n` 调用。
- **令牌单独签发、范围最小**：运维令牌和业务令牌分开；只需要看日志、看状态时，不要给 `command_execute` 和 `host:*:exec`，只给 `server_info`、`process_list`、`task_*` 和对应的 `host:<实例>:read|process-read`。
- **按机器授权**：账号权限码写具体实例（`mcp:host:order-01:exec`），不要随手给 `mcp:host:*:exec`。
- **加 IP 白名单**（`allowedIps`），并设置过期时间，定期轮换。
- **只在需要的机器上打开开关**：引入了 `mcp-tools-ops` 但没打开 `command.enabled` 的机器不会注册命令工具。
- 让 AI 执行变更前先说明要做什么并等你确认；工具说明里已经要求变更类命令带 `requestId` 防止重复执行。

<a id="ai-mcp-ops-常见问题"></a>
### 常见问题

**AI 说找不到 `command_execute`**：检查是否引入了 `mcp-tools-ops`、是否打开 `tools.ops.command.enabled`，令牌 scope 和账号权限是否包含 `tool:command_execute:invoke`。

**调用返回权限不足（`PERMISSION_DENIED` 或 HTTP 403）**：除了工具权限，还需要 `host:<实例>:exec` 等实例权限，令牌 scope 和账号权限码都要有，见[权限](#ai-mcp-ops-权限)。

**`task_get` 说任务不存在**：没有共享 `TaskStore` 时任务只能在执行它的机器上查看；没有 `TaskStore` 时重启后任务会丢失。也确认任务是当前令牌创建的，查看其他令牌的任务需要 `mcp:manage`。

**命令一直卡住**：多半是在等交互输入（如 `sudo` 要密码、`apt` 等确认）。改用非交互参数（`sudo -n`、`apt-get -y`），并设置 `timeoutSeconds`。

---

<a id="ai-mcp-data"></a>
<!-- source: doc/mcp/data.md -->
<a id="ai-mcp-data-mcp-数据工具查询写入与服务端分析"></a>
## MCP 数据工具：查询、写入与服务端分析

[文档首页](../README.md) / [MCP](../mcp/README.md)

让外部 AI 读取项目里的业务数据（JDBC 数据库、Elasticsearch），在事务里修改 JDBC 数据，或者在服务端沙箱里跑 JavaScript 做复杂分析。默认关闭，配置了 `yulinlin.mcp.tools.data.groups` 才会注册工具。

所有操作都走框架自己的 `RouteSession` 和原生命令 `CommandNode`，与业务代码使用同一套数据源、路由、过滤器、执行日志和编解码，不会绕开框架另开连接。

<a id="ai-mcp-data-能做什么"></a>
### 能做什么

| 工具 | 所在模块 | 用途 |
| --- | --- | --- |
| `data.sources` | `mcp-tools-data` | 列出有读权限的数据源：组名、类型（jdbc / elasticsearch）、是否可写、数据库产品 |
| `data.schema` | `mcp-tools-data` | 查看表 / 索引，以及字段、类型、注释和主键 |
| `data.query` | `mcp-tools-data` | 执行一条只读查询：SQL，或 ES 的 JSON 命令 |
| `data.execute` | `mcp-tools-data` | 在一个 JDBC 事务里执行多条语句（写入和查询），支持预演。配置了 `write-groups` 才注册 |
| `data.analyze` | `mcp-tools-script`（可选） | 服务端 JavaScript 沙箱：查询（可跨数据源）→ 加工 →（可选）写回 JDBC，只把结论返回给 AI |

只有固定的几种查询时，不需要开放这些工具，直接写 `@McpTool` 方法更安全，见[业务工具](#ai-mcp-tools)。

<a id="ai-mcp-data-ai-的调用顺序"></a>
#### AI 的调用顺序

工具注册时还不知道项目有哪些数据源，所以 `group` 参数不是枚举，AI 必须先查：

1. `data.sources`：拿到组名、类型（jdbc / elasticsearch）、是否可写、数据库产品（决定 SQL 方言）。
2. `data.schema`：确认表 / 索引名和字段含义，不要猜。
3. `data.query`：小结果直接查；`truncated: true` 时改用聚合或加条件。
4. 数据量大、要跨表跨库计算：`data.analyze`（需要 `mcp-tools-script`）。
5. 改数据：`data.execute` 先 `dryRun: true` 预演 → 把影响行数告诉用户并确认 → `dryRun: false` 并带上 `expectAffectedRows` 正式执行。

工具自身的 description 里已经写了这些规则，上面的顺序也是 AI 实际看到的约束。用户也可以在客户端选择内置[提示词模板](#ai-mcp-prompts-内置模板) `data.safe_modify`（安全修改数据）、`data.analyze_table`（分析表数据），让 AI 按完整步骤执行（需要 `prompt:data.*:get` 权限）。表结构也以 MCP 资源的形式提供：`data://{group}/schema`（表 / 索引清单）和 `data://{group}/schema/{table}`（字段），支持资源的客户端可以直接引用。

<a id="ai-mcp-data-接入"></a>
### 接入

前提：已按[快速接入](#ai-mcp-integration)完成核心模块的接入。

1. 引入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-tools-data</artifactId>
    <version>4.0</version>
</dependency>
```

2. 准备数据源。**强烈建议给 AI 读的数据源使用只读账号**，这是唯一可靠的数据保护手段，模块的语句检查只是兜底。数据源配置见[多数据源](datasources.md#ai-datasources-routing)。
3. 配置：

```yaml
yulinlin:
  mcp:
    enabled: true
    application-id: my-service
    tools:
      data:
        groups: ["*"]            # 对 AI 可见的数据源组；"*" 表示项目里全部 JDBC / ES 数据源
        write-groups: [biz]      # 可选，可写的组（仅 JDBC），开放 data.execute；写组自动可见
        max-rows: 1000           # 可选，data.query 单次最多返回的行数
        timeout: 30s             # 可选，单次调用总时长（含事务）
        max-concurrency: 8       # 可选，同时执行的数据工具调用数，超出返回 RATE_LIMITED
        request-id-retention: 7d # 可选，requestId 幂等记录保留时长（需要 IdempotencyStore）
      script:
        row-budget: 200000       # 可选，data.analyze 脚本内所有查询合计最多读取的行数
```

只开放部分数据源时写组名：`groups: [report, search-es]`。

4. 需要服务端分析时，再引入可选模块（引入即启用 `data.analyze`，它依赖 `mcp-tools-data`）：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-tools-script</artifactId>
    <version>4.0</version>
</dependency>
```

5. 授予权限并签发令牌，见下面的[权限](#ai-mcp-data-权限)。

启动校验：

- `groups`、`write-groups` 中写明的组必须存在，类型必须是 JDBC（MySQL、PostgreSQL、H2、SQLite 等）或 Elasticsearch，否则启动失败。`"*"` 会跳过不支持的数据源类型。
- `write-groups` 只能写 JDBC 组，不支持 `*`。
- 引入了 `mcp-tools-data` 但没有配置 `groups` 和 `write-groups` 时，不注册任何数据工具。

<a id="ai-mcp-data-权限"></a>
### 权限

`groups` / `write-groups` 只是上限。调用方还需要按数据源组的权限，**令牌 scope 覆盖且账号拥有**（账号权限码加 `mcp:` 前缀）：

| 工具 / 资源 | 需要的权限（除 `tool:<工具名>:invoke` 外） |
| --- | --- |
| `data.sources` | 无；只列出有 `data:<组>:read` 的组，`writable` 表示该组可写且有 `data:<组>:write` |
| `data.schema`、`data.query`、资源 `data://<组>/schema...` | `data:<组>:read` |
| `data.execute` | `data:<组>:write` |
| `data.analyze` | `groups` 里每个组的 `data:<组>:read`；传 `writeGroup` 时另需该组的 `data:<组>:read` 和 `data:<组>:write` |

账号权限码示例：

| 使用者 | 账号权限码 | 令牌范围 |
| --- | --- | --- |
| 数据分析助手 | `mcp:use`、`mcp:tool:data.*:invoke`、`mcp:data:report\|search:read` | `["@readonly"]`，或 `["data.sources", "data.schema", "data.query", "data.analyze", "data:report\|search:read"]` |
| 运维 / 开发 | `mcp:use`、`mcp:tool:data.*:invoke`、`mcp:data:*:read`、`mcp:data:biz:write` | `["data.*", "data:*:read", "data:biz:write"]` |

- `@readonly` 覆盖只读工具需要的全部权限（包括 `data:<组>:read`），但账号本身仍须拥有。
- 配置了 `write-groups` 时 `data.analyze` 是写工具，`@readonly` 不覆盖它，需要在 scope 里写明工具和数据权限。
- 只写工具名（例如 `["data.query"]`）的令牌没有任何数据组权限，调用会被拒绝（`PERMISSION_DENIED` / HTTP 403）。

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
| 审计 | 记录数据源组和命令开头（参数值不记录） | 同左 | 同左，另记录 dryRun、expectAffectedRows、requestId；写工具审计开始记录失败时不执行 |

另外：

- 所有值都通过 `#{名称}` 占位传入，不拼接进命令。SQL 的参数由框架参数化执行；ES 的参数在 JSON 节点上替换，参数里的引号、括号不会改变命令结构。
- 业务注册的查询 / 写入过滤器同样作用于 AI 的请求。
- 写事务进行中读取其他 JDBC 组时，该组登记到同一个框架事务（[多数据源事务](relations.md#ai-relations-transactions-多数据源)）；ES 没有事务，直接查询。
- 写入提交后，会清空 ORM 查询缓存（因为无法推断改了哪些表）。
- 同时执行的数据工具调用最多 `max-concurrency` 个（默认 8），超出返回 `RATE_LIMITED`。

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
| `requestId` | 可选。同一令牌内同一编号只执行一次，重复提交会直接返回首次结果并带上 `replayed: true`。同一编号对应不同语句返回 `CONFLICT`。执行失败会释放编号，可以重试。只对正式执行生效，保留 `request-id-retention`（默认 7 天）。需要 `IdempotencyStore`（`mcp-store-orm` 提供），没有时工具不提供这个参数 |

工具说明中已经要求 AI 按以下流程操作：先预演，把影响行数告诉用户并确认，再带上预期行数正式执行。

<a id="ai-mcp-data-data-analyze"></a>
<a id="ai-mcp-data-dataanalyzemcp-tools-script"></a>
### data.analyze（mcp-tools-script）

AI 写一段 JavaScript，在服务端沙箱中执行，只把 `return` 的结果返回。适合数据量大、需要跨表或跨数据源关联、分组排名、去重或精确计算，以及“查出来、算一下、再写回去”的场景。

```json
{"name": "data.analyze", "arguments": {
  "script": "...",
  "groups": ["biz", "search"],
  "writeGroup": "biz",
  "dryRun": true,
  "expectAffectedRows": 312,
  "requestId": "level-2026-11"
}}
```

| 参数 | 说明 |
| --- | --- |
| `script` | 脚本正文，最长 64 KB，最后用 `return` 返回结果 |
| `groups` | 必填。脚本要读取的数据源组，需要每个组的 `data:<组>:read`；脚本只能访问这里声明的组和 `writeGroup` |
| `writeGroup` | 不传就是纯分析，不能调用 `execute`。传了以后，整个脚本在这个 JDBC 组的一个事务里执行，需要该组的 `data:<组>:write`。只在配置了 `write-groups` 时出现 |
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
| 时长 | `tools.data.timeout`，到时强制终止沙箱并回滚 |
| 读取行数 | 所有查询合计最多 `tools.script.row-budget` 行（默认 200,000），超出报错（不截断，避免基于不完整数据得出错误结论）。每次 `query` 的结果会整批放进内存（Java 行、JSON、JS 对象各一份），调大前按「行数 × 列数 × `max-concurrency` 个并发调用」评估堆内存 |
| 结果大小 | `return` 的值序列化后最多 1 MB |
| 依赖 | `org.graalvm.polyglot:polyglot` + `org.graalvm.polyglot:js` 25.2.4（MIT / UPL 许可）。在普通 OpenJDK 上以解释模式运行，启动时不会输出解释模式警告 |

社区版 GraalJS 没有可靠的内存上限，所以内存由读取行数和结果大小间接控制。

<a id="ai-mcp-data-常见问题"></a>
### 常见问题

**AI 查不到某张表 / 索引**：检查只读账号的权限；`data.schema` 只列出 JDBC 连接默认 schema 下的表，ES 不列出隐藏索引。

**AI 总是用截断的数据下结论**：工具说明已经要求 AI 遇到 `truncated: true` 时改用聚合查询。数据量大的分析请引入 `mcp-tools-script`，用 `data.analyze` 在服务端完成计算。

**`data.analyze` 是只读工具吗**：配置了 `write-groups` 时，`data.analyze` 被标记为非只读工具，范围为 `@readonly` 的令牌拿不到它，需要在范围里明确写上 `data.analyze` 和对应的 `data:<组>:read`。

**调用返回 `PERMISSION_DENIED`**：令牌 scope 和账号权限码都要包含 `data:<组>:read`（写入为 `write`），只授予工具权限不够，见[权限](#ai-mcp-data-权限)。

**写入后业务查询看到的还是旧数据**：模块已在提交后清空 ORM 查询缓存。如果业务还有自己的缓存（例如 Redis 业务缓存），需要业务自行处理。

**ES 能写吗**：不能，ES 只读。ES 一般是从数据库同步来的检索副本，改数据请改源头数据库；确有需要请通过业务工具（`@McpTool`）提供。

---

<a id="ai-mcp-configuration"></a>
<!-- source: doc/mcp/configuration.md -->
<a id="ai-mcp-configuration-mcp-配置与协议"></a>
## MCP 配置与协议

[文档首页](../README.md) / [MCP](../mcp/README.md)

<a id="ai-mcp-configuration-完整配置"></a>
### 完整配置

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

<a id="ai-mcp-configuration-数据存储"></a>
#### 数据存储

引入 `mcp-store-orm` 时，下列表在启动时由 ORM `initializeSchema` 创建，遵循数据源自身的建表或校验策略，所有数据按 `application-id` 隔离：

| 表 | SPI | 内容 |
| --- | --- | --- |
| `yulinlin_mcp_token` | `TokenStore` | 令牌，只存 secret 的 SHA-256 |
| `yulinlin_mcp_setting` | `SettingStore` | 全局开关等设置 |
| `yulinlin_mcp_idempotency` | `IdempotencyStore` | 写工具 `requestId` 的幂等记录（`data.execute`、`data.analyze`、`command_execute`） |
| `yulinlin_mcp_task` | `TaskStore` | 后台任务（`command_execute`） |

**调用审计不落库**：默认 `LogAuditSink` 把每次调用写成一行 JSON，输出到 logger `yulinlin.mcp.audit`，由应用的日志系统收集和保留。需要入库或查询时提供自己的 `AuditSink` / `AuditQuery`，见[审计](#ai-mcp-extension-审计)。

同一应用的多个实例共享令牌、开关和任务元数据，但输出文件和进程控制归属于各自实例。这不是分布式任务调度器。不引入 `mcp-store-orm` 时，各 SPI 由应用提供，见[存储](#ai-mcp-extension-存储)。

<a id="ai-mcp-configuration-管理接口"></a>
### 管理接口

接口使用网页登录身份，返回框架的 `R` 包装，完整列表见[令牌管理](#ai-mcp-tokens-管理接口)。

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
- `McpException`（401/403/404/409/429）由管理接口自己转换成带状态码的 `R`；`IllegalArgumentException` 交给业务的全局异常处理，映射方法见[令牌管理](#ai-mcp-tokens-response-format)。`/mcp` 协议入口不受影响，它自己处理异常，始终返回协议要求的状态码（如 401 + `WWW-Authenticate: Bearer`）。
- Origin 被拒绝时会记录一条 WARN 日志，包含 `Origin`、`serverName`、`serverPort`、`scheme`，用来排查代理配置。日志不会记录 Authorization。

<a id="ai-mcp-configuration-服务说明instructions"></a>
#### 服务说明（instructions）

客户端连接时会先调用 `initialize`，返回里的 `instructions` 会被客户端放进模型上下文，是 AI 最先看到的一段说明，不需要 AI 知道任何额外接口。

- **不配置**：由三部分自动拼成：通用开头（应用名、可用工具数、参数以 `tools/list` 为准）、各工具模块按**当前令牌在 `tools/list` 里能看到的工具**补充的一段、通用结尾（写操作结果不确定时先查询确认）。核心模块不认识任何具体工具，只有引入了的模块、并且令牌能用它的工具时，才会出现对应段落。例如引入 `mcp-tools-data` 且令牌能用 `data.*` 时，会说明先调 `data.sources` 再调 `data.schema`；能用 `data.execute` 时会说明先预演再执行；引入 `mcp-tools-ops` 且令牌能用命令工具时，会说明用 `task_get` 跟进后台任务。业务的 `ToolProvider` 也可以覆盖 `instructions(visibleTools)` 补充自己的段落，见[业务工具](#ai-mcp-tools)。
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

入口为 `POST /mcp`，采用无会话的 JSON Streamable HTTP 和 JSON-RPC 2.0。`GET` / `DELETE` 返回 405（`Allow: POST`），不提供 SSE 流。

| 项 | 支持情况 |
| --- | --- |
| 方法 | `initialize`、`notifications/*`（返回 202）、`server/discover`、`ping`、`tools/list`、`tools/call`；有 `ResourceProvider` 时 `resources/list`、`resources/read`；有 `PromptProvider` 或 `@McpPrompt` 时 `prompts/list`、`prompts/get`（见[提示词模板](#ai-mcp-prompts)） |
| 协议版本 | `2025-03-26`、`2025-06-18`、`2025-11-25`、`2026-07-28` |
| 能力声明 | 始终声明 `tools`；只有存在资源 / 模板时才声明 `resources`、`prompts`（例如引入 `mcp-tools-data` 后有 `data://` 资源和内置模板） |
| 认证 | `Authorization: Bearer <令牌>`，可以通过 [`McpAuthenticator`](#ai-mcp-extension-认证方式mcpauthenticator) 扩展 |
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

<a id="ai-mcp-configuration-错误格式"></a>
#### 错误格式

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

<a id="ai-mcp-configuration-http-状态码"></a>
#### HTTP 状态码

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

<a id="ai-mcp-configuration-可选工具模块"></a>
### 可选工具模块

starter 自己不带任何工具，工具由可选模块或业务的 `@McpTool` 提供：

| 模块 | 工具 | 启用配置 | 说明 |
| --- | --- | --- | --- |
| `mcp-tools-ops` | `command_execute`、`task_*`、`process_*`、`server_info` | `tools.ops.command.enabled`、`tools.ops.process.enabled`、`tools.ops.monitor.enabled` | [AI 运维](#ai-mcp-ops) |
| `mcp-tools-data` | `data.sources`、`data.schema`、`data.query`、`data.execute`；资源 `data://{group}/schema` | `tools.data.groups` / `tools.data.write-groups` | [数据工具](#ai-mcp-data) |
| `mcp-tools-script` | `data.analyze` | 引入即启用（需要 `mcp-tools-data` 已启用） | [数据工具](#ai-mcp-data-data-analyze) |

<a id="ai-mcp-configuration-保留与容量"></a>
### 保留与容量

- 有 `IdempotencyStore` 时，每小时清理一次过期的幂等记录（首次在启动约 1 分钟后）。
- `mcp-tools-ops` 按 `tools.ops.command.retention` 定期清理本实例已结束的任务和输出文件；没有 `TaskStore` 时内存中最多保留 `max-memory-tasks` 条。
- 令牌数量受 `auth.token.max-per-owner` 限制，不会被自动清理；撤销的令牌保留到手动删除。
- 审计由 `AuditSink` 决定去向，默认写日志，保留周期由日志系统决定。审计默认不保存参数原文、令牌或工具输出；工具可以通过 `@McpAudit` / `auditFields` 声明要记录的字段，例如数据工具记录数据源组和 SQL / 命令 / 脚本的开头（不记录参数值），运维工具记录命令原文。
- 审计只有开始没有结束（`started`）表示结果未确认，不能据此自动重试写操作。

---

<a id="ai-mcp-extension"></a>
<!-- source: doc/mcp/extension.md -->
<a id="ai-mcp-extension-mcp-扩展点"></a>
## MCP 扩展点

[文档首页](../README.md) / [MCP](../mcp/README.md)

MCP 模块是给外部项目导入的规范：协议、权限、审计和存储都通过 `mcp-api` 里的接口（SPI）定义，默认实现都带有 `@ConditionalOnMissingBean`。注册同类型的 Bean 就会替换默认实现，不需要继承框架的具体类，也不需要开启 Bean 覆盖。各扩展点互相独立，可以只替换其中一个。

<a id="ai-mcp-extension-稳定性约定"></a>
### 稳定性约定

- 标注 `@McpSpi` 的类型是对外扩展点。`STABLE`（默认）在 3.x 内只做向后兼容的增加，新增方法带默认实现；`EXPERIMENTAL` 对应的能力还在后续阶段实现，签名可能调整。
- 标注 `@McpInternal` 或没有 `@McpSpi` 的公开类型属于框架内部实现，外部项目不要依赖。
- 业务工具用到的 `@McpTool` / `@McpPermission` / `@McpAudit`、`ToolDefinition`、`McpCallContext`、`McpToolException` 也在 `mcp-api` 中，见[业务工具](#ai-mcp-tools)；`@McpPrompt` / `@McpPromptArgument` 见[提示词模板](#ai-mcp-prompts)。

<a id="ai-mcp-extension-一览"></a>
### 一览

| SPI（`mcp-api`） | 用途 | 默认实现 | 稳定性 |
| --- | --- | --- | --- |
| `ToolProvider` | 显式注册工具和 instructions 段落，可以有多个 | `@McpTool` 方法自动注册；可选模块各自提供 | STABLE |
| `ResourceProvider` / `PromptProvider` | 提供 MCP 资源 / 提示词模板；存在时才声明对应能力 | `@McpPrompt` 方法自动注册；`mcp-tools-data` 提供 `data://` 资源和数据模板，`mcp-tools-ops` 提供运维模板，见[提示词模板](#ai-mcp-prompts) | STABLE |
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
| `SchemaCustomizer` | `mcp-server` | 调整 `@McpTool` 自动生成的 Schema，可以有多个，见[业务工具](#ai-mcp-tools-schemacustomizer) | 无 |
| `McpInterceptor` / `ToolInterceptor` | `mcp-server` | 追加请求级 / 工具级拦截器，可以有多个，见[拦截器](#ai-mcp-extension-拦截器) | 内置链 |
| `MethodHandler` | `mcp-server` | 注册额外的 JSON-RPC 方法（例如 `resources/templates/list`） | 无 |
| `CommandExecutor` | `mcp-tools-ops` | 本机命令启动方式：`start(command, directory)` 返回受任务服务跟踪的 `Process` | `LocalCommandExecutor`（`<shell> -c`） |
| `TaskOutputResolver` | `mcp-tools-ops` | 任务输出文件路径；参数是已校验过的 32 位十六进制任务 ID | `output-directory/application-id/instance-id/output/{id}.log` |

缺少必需 Bean（`TokenStore`、`SettingStore`、`AccountResolver`）时启动失败，错误信息列出缺少的类型。

<a id="ai-mcp-extension-拦截器"></a>
### 拦截器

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

<a id="ai-mcp-extension-授权mcpauthorizer"></a>
### 授权：`McpAuthorizer`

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

默认的 `RbacMcpAuthorizer` 读取账号权限码中以 `mcp:` 开头的部分，写法见[快速接入](#ai-mcp-integration-3-授予权限)。

<a id="ai-mcp-extension-认证方式mcpauthenticator"></a>
### 认证方式：`McpAuthenticator`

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

`Credential` 的字段：`type`、`id`（审计和任务归属使用）、`name`、`accountId`、`scope`（[写法](#ai-mcp-tokens-范围scope)）、`attributes`、`rateLimit`。不论使用哪种认证器，框架都会统一执行：全局开关、`AccountResolver.load`、`mcp:use`、限流、scope 和 `McpAuthorizer` 校验。

<a id="ai-mcp-extension-存储"></a>
### 存储

不引入 `mcp-store-orm` 时由应用提供存储 Bean。所有实现都必须按 `application-id` 隔离数据，并且不能只靠单 JVM 锁保证并发安全（可能有多个实例）。

<a id="ai-mcp-extension-tokenstore"></a>
#### `TokenStore`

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

<a id="ai-mcp-extension-settingstoreidempotencystoretaskstore"></a>
#### `SettingStore`、`IdempotencyStore`、`TaskStore`

- `SettingStore`：`get(key)` / `put(key, value)` 的键值存储，`get` 必须读到其他实例已提交的变更。
- `IdempotencyStore`：`claim(record)` 必须**原子**地占用 key，已存在时返回 `false`，不能用覆盖写模拟；`release(key)` 只删除尚未完成的占用；`deleteExpired(now)` 由 starter 每小时调用。
- `TaskStore`：`insert`、`find`、乐观锁 `update(task, expectedVersion)`、`list(accountId, state, page, size)`（按 `createdAt` 倒序）、`deleteFinishedBefore(cutoff, finishedStates)`。

<a id="ai-mcp-extension-契约测试"></a>
#### 契约测试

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

<a id="ai-mcp-extension-审计"></a>
### 审计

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
| 令牌管理操作 | `finish(record, false)`，`tool` 为 `token.issue`、`token.revoke` 等，见[令牌管理](#ai-mcp-tokens-管理操作审计) |

- `AuditRecord` 字段：`id`、`applicationId`、`credentialId`、`accountId`、`tool`、`state`（`STARTED` / `SUCCEEDED` / `FAILED`）、`target`、`startedAt`、`finishedAt`、`durationMs`、`errorCode`、`instanceId`、`requestId`。
- `target` 只放可展示的标识，由工具通过 `@McpAudit` 或 `ToolDefinition.auditFields(args)` 声明，见[业务工具](#ai-mcp-tools)。数据工具记录数据源组和命令开头，运维工具记录实例和命令原文。不要放入密码、令牌或文件内容。
- `finish` 的异常只记日志，不影响工具结果。`STARTED` 而没有结束记录表示结果未确认，不能据此自动重试写操作。

需要在管理页面查看审计时，再实现 `AuditQuery`：

```java
@Bean
AuditQuery auditQuery(AuditRepository repository) {
    return criteria -> repository.search(criteria);   // AuditCriteria：credentialId、accountId、tool、from、to、page、size，按 startedAt 倒序
}
```

有 `AuditQuery` Bean 时，管理接口会注册 `GET /api/mcp/audit` 和 `GET /api/mcp/credentials/{id}/usage`，见[令牌管理](#ai-mcp-tokens-管理接口)。

<a id="ai-mcp-extension-多实例"></a>
### 多实例

- `InvalidationBus`：令牌、开关、账号快照修改后广播失效（主题 `mcp.token`、`mcp.setting`、`mcp.account`）。默认只通知本实例，其他实例最多延迟 `auth.token.cache-seconds`。基于 Redis Pub/Sub 等实现后可以立即生效；`publish` 失败不得抛异常。
- `RateLimiter`：`acquire(key, permitsPerMinute)` 返回 `Decision(allowed, retryAfterMs)`。默认按单实例计数，需要全局限流时用共享存储实现。
- `TaskLease`：任务租约（实验性），`acquire(taskId, owner, ttl)` / `release`。

<a id="ai-mcp-extension-管理接口防护mcpmanagementguard"></a>
### 管理接口防护：`McpManagementGuard`

`checkRead(request)` 和 `checkWrite(request)` 分别在管理接口的读、写请求前调用。覆盖时应当保留 Origin 校验，再追加自己的规则；不能只校验固定请求头而忽略 Origin。
