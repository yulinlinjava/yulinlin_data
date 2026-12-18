# yulinlin-data AI 指南：缓存

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「缓存」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [缓存选择与公共配置](#ai-cache-config)
- [Caffeine 内存缓存](#ai-cache-caffeine)
- [Ehcache 持久化缓存](#ai-cache-ehcache)
- [Redis 与可选本地缓存](#ai-cache-redis)
- [缓存序列化](#ai-cache-serialization)
- [ORM 查询缓存](#ai-cache-query)
- [CacheClient 业务缓存](#ai-cache-client)
- [缓存 Key、失效与一致性](#ai-cache-invalidation)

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
| 外部 AI 调用业务工具（`@McpTool`）、令牌管理 | mcp-spring-boot-starter + mcp-store-orm；复用 security 和 starter，本身不带工具，见 [MCP 接入](mcp.md#ai-mcp-integration) |
| 外部 AI 运维服务器（命令、sh 脚本、进程、服务器信息） | 再加 mcp-tools-ops；引入后仍需打开 `yulinlin.mcp.tools.ops.command.enabled` 等开关，见 [AI 运维](mcp.md#ai-mcp-ops) |
| 外部 AI 读取项目数据（JDBC / ES）、修改数据 | 再加 mcp-tools-data；配置 `yulinlin.mcp.tools.data.groups`，见 [数据工具](mcp.md#ai-mcp-data) |
| 外部 AI 在服务端做 JavaScript 数据分析 | 再加 mcp-tools-script（依赖 mcp-tools-data，带 GraalJS），见 [数据工具](mcp.md#ai-mcp-data-data-analyze) |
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

<a id="ai-cache-config"></a>
<!-- source: doc/cache/config.md -->
<a id="ai-cache-config-缓存选择与公共配置"></a>
## 缓存选择与公共配置

[文档首页](../README.md) / [缓存](../cache/README.md)

可选实现、默认缓存选择、TTL 和启动规则。

<a id="ai-cache-config-本页导航"></a>
### 本页导航

- [公共配置](#ai-cache-config-公共配置)
- [选择实现](#ai-cache-config-选择实现)
- [启动规则](#ai-cache-config-启动规则)

<a id="ai-cache-config-公共配置"></a>
### 公共配置

```yaml
yulinlin:
  cache:
    ttl: 10m
    table-ttl:
      sys_user: 30m
      video: 5m
      "mysql.sys_config": 1h
    ttl-in-key: false
    clear-on-write: true
```

| 配置 | 默认值 | 作用 |
| --- | --- | --- |
| `default` | 不指定 | 单实现自动选中；多个实现共存时必须指定 `caffeine`、`ehcache` 或 `redis` |
| `ttl` | `10m` | 查询缓存默认有效期 |
| `table-ttl` | `{}` | 按物理表名覆盖 ORM 查询 TTL；也可写 `group.table` 精确区分数据源，所有值必须大于 `0` |
| `ttl-in-key` | `false` | TTL 是否参与 ORM 查询缓存 Key；不影响 `CacheClient` 业务缓存 |
| `clear-on-write` | `true` | 成功写入后是否默认清理相关 ORM 查询缓存 |

`yulinlin.cache.clear-on-write`默认 `true`，控制写操作未显式选择时是否在提交成功后清理默认缓存中的相关 ORM 查询缓存。它不控制查询是否启用缓存，也不会清理 `CacheClient` 业务缓存或广播到其他缓存实现。`QueryCacheProperties` 由 cache-core 自动配置注册；未引入 Provider 且未显式指定 default 时使用空缓存，写路径不执行 namespace 解析和失效处理。

ORM 查询 TTL 的优先级为：请求 `.cache(Duration)` 或 Repository 方法 `@JoinCache(ttl=...)`、`group.table`、普通表名、全局 `ttl`。JOIN、`JoinTableList` 或显式声明多个缓存 namespace 时，每张表先按该顺序得到 TTL，最终使用最短值；未配置的表以全局 TTL 参与比较。自定义 SQL 无法识别资源时使用全局 TTL，调用 `cacheNamespaces("table_name")` 后可以参与表级规则。

`table-ttl` 只调整已经显式启用的 ORM 查询缓存时间，不控制是否缓存。业务不需要缓存时不调用 `.cache()`，或者使用 `.cache(false)` / `CacheMode.NONE`；表级 TTL 和全局 TTL 都必须大于 `0`。这套规则不影响 `CacheClient` 业务缓存，也不改变写入后的 namespace 失效逻辑。表名按框架解析后的物理资源名匹配，不写实体类名。

普通 `sys_user` 规则对所有数据源组中的同名表生效；`mysql.sys_user` 表示“group 为 mysql、物理表为 sys_user”的精确规则，不会修改 SQL 表名。两者同时存在时，mysql 组使用精确规则，其他组继续使用普通表规则。一般项目只写物理表名，确实存在跨数据源同名表且 TTL 不同时再加 group。

默认关闭时，只要查询条件、数据源和 namespace 版本相同，不同 TTL 的查询就会复用同一个缓存条目。已有条目被命中时不会修改其过期时间；`REFRESH`或未命中重新写入时，才使用本次请求的 TTL。这样可以减少重复数据并提高缓存复用率。

需要让不同 TTL 的相同查询完全隔离时开启：

```yaml
yulinlin:
  cache:
    ttl-in-key: true
```

开启后，解析出的全局、表级或请求级 TTL 会参与物理 Key，同一查询使用不同 TTL 时会保存为不同条目。namespace 名称和版本始终参与 Key，不受此开关影响。

<a id="ai-cache-config-选择实现"></a>
### 选择实现

三个实现可以同时引入，固定名称为 `caffeine`、`ehcache`、`redis`，不用再配置各模块的 group。它们都会传递引入 `cache-core`，业务不需要重复声明。示例（需引入对应模块，并按 Redis 专题配置连接）：

```yaml
yulinlin:
  cache:
    default: redis
    ttl: 10m
    caffeine:
      maximum-size: 10000
    ehcache:
      directory: data/cache
    redis:
      key-prefix: dev
```

- 没有实现且省略 default：照常启动，ORM 无缓存，客户端未命中。
- 只有一个已注册实现：无需配置 default，自动使用它。
- 多个实现：必须明确指定 default，禁止按 Bean 顺序随机挑选。
- 显式 default 或客户端指定的缓存名称不存在：明确报错，不回退。缓存名称重复也报错。判断依据是实际注册的 Provider，不是只看 YAML 配置块；例如没有 RedisConnectionFactory 时不会注册 Redis Provider。
- ORM 的 `.cache()`、CacheMode、TTL、`@JoinCache` 用法不变，只使用默认实现，不增加缓存名参数；配置默认缓存并不会自动让所有查询启用缓存。
- 客户端可指定其他实现，缓存内容各自独立，不自动复制，不按多个 Provider 依次查找，也不广播清理。

公共 ttl 等配置由这些实现复用；每个实现的容量、持久化、序列化等配置继续独立。选择在启动时固定，修改默认值需要重启。`table-ttl` 中的 `group.table` 仍指**数据源 group**，不是缓存名称。

`cache-redis` 自带的 Caffeine L1 属于 `redis`，不依赖、不注册 `cache-caffeine` Provider。只引入 Redis 模块仍然算一个缓存实现；同时引入 cache-caffeine 后，独立的 caffeine 与 redis 内部 L1 也不会共享数据。

<a id="ai-cache-config-启动规则"></a>
### 启动规则

| 项目依赖 | 启动结果 |
| --- | --- |
| 不引入缓存模块 | 正常启动；`cacheClient.getCache().available()`为 false，缓存优先查询直接访问数据源 |
| 只引入 `cache-caffeine` | 启用内存缓存 |
| 只引入 `cache-ehcache` | 启用 Heap + Disk 缓存 |
| 只引入 `cache-redis` | 启用 Redis L2；默认同时启用模块内置 Caffeine L1 |
| 多个实现且已配置 `yulinlin.cache.default` | 正常启动；ORM 仅使用默认实现，客户端可显式选择 |
| 多个实现但未配置 default | 启动报错，要求指定默认缓存 |
| 显式指定未注册名称 / 名称重复 | 报错，不静默回退 |

第一种情况下不会创建 `QueryCacheProperties`，也不会因 `clearCache(true)` 解析表 namespace。这不是“空缓存执行一遍失效”，而是写路径直接跳过整套缓存失效逻辑。

Session 的缓存由对应工厂在 `create(...)` 内初始化，`RouteSession.registerSession` 只登记已配置完成的节点，不注入或覆盖缓存。JDBC、Elasticsearch 工厂与 RouteSession 使用容器中的同一个 QueryCache：Session 负责查询缓存，路由负责协调写后失效；没有 Provider 时统一使用 NoOpQueryCache。

第三方数据源继承 `AbstractSession` 时，由工厂调用其 `setQueryCache`；该初始化方法不属于 `EntitySession` 执行接口。直接实现 `EntitySession` 时，由自有工厂完成缓存集成，不要求额外实现缓存 setter。工厂和路由必须复用同一个缓存 Bean，不要各自创建 Provider，否则查询与失效可能操作不同的缓存。

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-caffeine"></a>
<!-- source: doc/cache/caffeine.md -->
<a id="ai-cache-caffeine-caffeine-内存缓存"></a>
## Caffeine 内存缓存

[文档首页](../README.md) / [缓存](../cache/README.md)

引入依赖、容量、淘汰和统计配置。

<a id="ai-cache-caffeine-本页导航"></a>
### 本页导航

- [Caffeine 内存缓存](#ai-cache-caffeine-caffeine-内存缓存-1)

<a id="ai-cache-caffeine-caffeine-内存缓存-1"></a>
### Caffeine 内存缓存

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-cache-caffeine</artifactId>
    <version>4.0</version>
</dependency>
```

调用链为 `Caffeine → 数据源`。它适合追求最低本地延迟、允许应用重启后缓存消失的服务。

```yaml
yulinlin:
  cache:
    ttl: 10m
    ttl-in-key: false
    caffeine:
      initial-capacity: 128
      maximum-size: 10000
      expiration-policy: after-write
      use-system-scheduler: false
      executor: common-pool
      record-stats: false
```

| 配置 | 默认值 | 作用 |
| --- | --- | --- |
| `initial-capacity` | `16` | Caffeine 内部表的初始容量；只影响扩容次数，不会一次性创建全部缓存对象 |
| `maximum-size` | `10000` | 最大条目数；ORM 查询缓存与 `CacheClient` 业务缓存共用该容量 |
| `expiration-policy` | `after-write` | `after-write` 写入后固定 TTL；`after-access` 每次命中后按该条目的 TTL 续期 |
| `use-system-scheduler` | `false` | 使用 JDK 系统调度器更及时地触发过期维护；关闭时由正常读写维护，过期项仍不会被命中 |
| `executor` | `common-pool` | `common-pool` 异步执行维护任务；`direct` 在调用线程执行，少一次调度但可能增加请求延迟 |
| `record-stats` | `false` | 是否记录命中率、淘汰数和加载统计；需要观测时显式开启，默认关闭以减少热点路径计数开销 |

`expiration-policy`同时作用于 ORM 查询缓存和业务缓存。请求级 `cache(Duration)` 或 `Cache.set(..., Duration)` 仍决定各条目的 TTL，策略只决定读取命中后是否重新开始计时。大多数接口服务建议保留 `after-write + common-pool`；会话类热点数据才考虑 `after-access`。

需要监控时先配置 `record-stats: true`，再直接注入具体实现：

```java
@Resource
private CaffeineQueryCache caffeineQueryCache;

long entries = caffeineQueryCache.estimatedSize();
CacheStats stats = caffeineQueryCache.stats();
caffeineQueryCache.cleanUp(); // 主动执行待处理的过期和容量淘汰维护
```

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-ehcache"></a>
<!-- source: doc/cache/ehcache.md -->
<a id="ai-cache-ehcache-ehcache-持久化缓存"></a>
## Ehcache 持久化缓存

[文档首页](../README.md) / [缓存](../cache/README.md)

内存与磁盘容量、持久化及配置边界。

<a id="ai-cache-ehcache-本页导航"></a>
### 本页导航

- [Ehcache 持久化缓存](#ai-cache-ehcache-ehcache-持久化缓存-1)

<a id="ai-cache-ehcache-ehcache-持久化缓存-1"></a>
### Ehcache 持久化缓存

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-cache-ehcache</artifactId>
    <version>4.0</version>
</dependency>
```

调用链为 `Ehcache Heap → Ehcache Disk → 数据源`。Ehcache 自己管理内存热点层和磁盘层，不需要再引入 Caffeine。

```yaml
yulinlin:
  cache:
    ttl: 10m
    ttl-in-key: false
    ehcache:
      directory: ./data/cache
      heap-entries: 10000
      offheap-size-mb: 0
      disk-size-mb: 1024
      persistent: true
      expiration-policy: after-write
      disk-threads: 2
      serializer: json
      maximum-entry-size-mb: 16
      record-statistics: false
```

| 配置 | 默认值 | 作用 |
| --- | --- | --- |
| `directory` | `data/cache` | 磁盘缓存目录，同一时间只能由一个 CacheManager 占用 |
| `heap-entries` | `10000` | JVM 堆内热点条目数，ORM 查询与 `CacheClient` 共用 |
| `offheap-size-mb` | `0` | JVM 直接内存中的可选中间层；`0` 表示关闭。可降低大缓存对 GC 的影响，速度通常快于磁盘，但会增加序列化、内存复制和进程总内存占用 |
| `disk-size-mb` | `1024` | 整个 Ehcache 磁盘层的容量上限，不是单条缓存上限；空间满后淘汰旧条目。Ehcache 磁盘资源池要求设置有限容量，不提供无限增长模式 |
| `persistent` | `true` | 是否在正常关闭并重启后保留磁盘缓存 |
| `expiration-policy` | `after-write` | `after-write` 写入后固定 TTL；`after-access` 每次命中后按该条目的 TTL 续期 |
| `disk-threads` | `2` | Ehcache 磁盘层固定工作线程数；本地 SSD 通常使用 `2` 到 `4` |
| `serializer` | `json` | Value 格式：`json`、`smile` 或 `kryo` |
| `maximum-entry-size-mb` | `16` | 单条序列化结果上限，超出后记录并跳过，防止一个大列表挤占缓存 |
| `record-statistics` | `false` | 是否记录框架层命中、未命中、写入、超大条目和序列化失败计数；需要观测时显式开启 |

正常关闭时框架调用 `close()`。即使 `persistent: true`，缓存仍应被视为可丢失数据；缓存损坏或反序列化失败会删除对应项并回源查询。缓存量不大时保持 `offheap-size-mb: 0` 即可；只有缓存较大或 GC 压力明显时才建议从 `256` 或 `512` MB 开始启用。容器内存预算必须同时包含 Heap、Off-Heap、线程栈和 JVM 自身开销。

Ehcache 的业务 Value 统一保存为带序列化格式和 TTL 的原始 `byte[]`，Heap、Off-Heap、Disk 不额外保存 Java 包装对象。格式信息随条目保存，因此切换 `json`、`smile` 或 `kryo` 后仍可读取尚未过期的其他格式条目。

需要监控时先配置 `record-statistics: true`，再直接注入具体实现读取和重置统计：

```java
@Resource
private EhcacheQueryCache ehcacheQueryCache;

EhcacheQueryCache.Stats stats = ehcacheQueryCache.stats();
ehcacheQueryCache.resetStatistics();
```

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-redis"></a>
<!-- source: doc/cache/redis.md -->
<a id="ai-cache-redis-redis-与可选本地缓存"></a>
## Redis 与可选本地缓存

[文档首页](../README.md) / [缓存](../cache/README.md)

Redis 连接、L1 开关、同步与异步写入。

<a id="ai-cache-redis-本页导航"></a>
### 本页导航

- [Redis 共享缓存与可选 Caffeine L1](#ai-cache-redis-redis-共享缓存与可选-caffeine-l1)

<a id="ai-cache-redis-redis-共享缓存与可选-caffeine-l1"></a>
### Redis 共享缓存与可选 Caffeine L1

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-cache-redis</artifactId>
    <version>4.0</version>
</dependency>
```

模块使用 Spring Boot 默认的 Lettuce 和 `RedisConnectionFactory`，不需要业务代码创建 `RedisClient`。默认调用链为 `Caffeine L1 → Redis L2 → 数据源`；关闭 L1 后为 `Redis → 数据源`。

```yaml
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379

yulinlin:
  cache:
    ttl: 10m
    ttl-in-key: false
    clear-on-write: true
    redis:
      key-prefix: video:prod
      write-mode: async
      batch-size: 128
      serializer: smile
      maximum-entry-size-mb: 16
      record-statistics: false
      caffeine:
        enabled: true
        maximum-size: 10000
```

| 配置 | 默认值 | 作用 |
| --- | --- | --- |
| `key-prefix` | `dev` | 隔离不同系统、环境和版本的 Redis Key；默认用于本地开发，生产环境建议显式设置为“项目名:环境” |
| `write-mode` | `async` | `async` 先写 L1，再由虚拟线程写 Redis；`sync` 在当前线程完成 Redis 写入 |
| `batch-size` | `128` | 一次 Redis Pipeline 最多提交多少条；收到第一条任务就立即提交当前已有任务，不会等队列凑满 128 条 |
| `serializer` | `smile` | Redis Value 格式：`smile`、`json` 或 `kryo`；JSON 系列使用 Jackson Blackbird |
| `maximum-entry-size-mb` | `16` | 单条序列化结果上限；超出后跳过缓存，避免大列表占满 Redis 和异步队列 |
| `record-statistics` | `false` | 是否记录 L1/Redis 命中、未命中、写入失败和异步丢弃统计；默认关闭热点计数 |
| `caffeine.enabled` | `true` | 是否启用进程内 L1；关闭后每次缓存读取和版本判断都访问 Redis |
| `caffeine.maximum-size` | `10000` | L1 最大条目数，ORM 查询与 `CacheClient` 共用 |
| `caffeine.broadcast` | `true` | 失效时通过 Redis Pub/Sub 通知其他实例，使其 L1 立即改用新版本 |
| `caffeine.version-refresh` | `1s` | 本地版本号的租约；到期后重新读取 Redis 共享版本，是广播丢失时多实例之间的最长陈旧时间。设为 `0` 表示每次都读 Redis 版本 |

`async`只用于写入普通缓存值。删除、namespace 失效、按主键行失效和清空操作始终同步写 Redis，避免旧缓存继续可达。后台线程取到第一条任务后立即 `drainTo` 当时已经存在的任务，并使用 Pipeline 批量发送；`batch-size`是单批上限，不是等待阈值。异步队列满时仅跳过该条 Redis L2 写入，查询仍可回源，不做重试。

多实例部署时，L1 通过两种方式跟上其他实例的写入：

- 广播：某个实例提交后递增 Redis 中的版本，并通过 `<key-prefix>:meta:events` 频道通知其他实例；收到消息的实例立即推进本地版本，旧 L1 条目随即不可达，通常在毫秒级生效。
- 版本租约：本地版本号最多使用 `version-refresh`（默认 1 秒）就重新读取 Redis。订阅断线、重连期间漏掉的消息由租约兜底，因此多实例之间的陈旧时间不超过一个租约。

这不是强一致协议：广播与租约之间仍可能有短暂窗口，事务外要求绝对实时的查询使用 `CacheMode.NONE`，或关闭 L1（`caffeine.enabled=false`）让每次读取都按 Redis 版本判断。

版本读取会合并：普通查询用一次 `HMGET` 取全局版本和所有相关表版本；单条件查询用一个 Lua 脚本取得条件值版本和回源前的写入水位，未命中回源后再用一个脚本登记结果行；每次写入用一个脚本完成条件值失效、行释放和字段失效。L1 租约内复用条件值作用域，不访问 Redis。同一张表的元数据、条件值版本、行绑定和行修改记录的 Key 共用 `{...}` hash tag，Redis Cluster 下脚本涉及的 Key 位于同一槽位。

按主键行失效在 Redis 中的数据结构（`<key-prefix>:meta:partition:{表}` 开头）：`:rs` 元数据 hash，`:rv:...` 条件值版本，`:b:<行>` 行绑定集合，`:m:<行>` 行修改序号。同一个 `key-prefix` 下的所有实例必须使用同一框架版本；不同版本的实例混跑时，一方的写入可能不会让另一方的行级条目失效，这时为它们使用不同的 `key-prefix`。

L1 与 Redis 使用同一个解析后的 TTL，但 Redis 命中后重新放入 L1 会从当前时间重新计算该 TTL，因此 L1 最晚可能比 Redis 条目多存活一个 TTL。这只影响按 TTL 自然过期的数据（例如绕过 ORM 直接改库的数据）；经 ORM 写入触发的失效会通过版本号立即生效。需要严格以 Redis 过期时间为准时关闭 L1。

Redis 中保存的是 Smile/JSON/Kryo 原始字节，不做 Base64。缓存值带有版本、序列化格式和 TTL 信封，因此修改 `serializer` 后仍能读取未过期的旧格式条目。使用 `smile` 或 `json` 时，实体和业务缓存对象必须符合 Jackson 反序列化要求。

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-serialization"></a>
<!-- source: doc/cache/serialization.md -->
<a id="ai-cache-serialization-缓存序列化"></a>
## 缓存序列化

[文档首页](../README.md) / [缓存](../cache/README.md)

格式选择、兼容性与失败处理。

<a id="ai-cache-serialization-本页导航"></a>
### 本页导航

- [序列化格式选择](#ai-cache-serialization-序列化格式选择)

<a id="ai-cache-serialization-序列化格式选择"></a>
### 序列化格式选择

| 格式 | 适合场景 | 特点 |
| --- | --- | --- |
| `json` | 兼容性、可排障性优先 | 默认用于 Ehcache；文本可读，类升级和跨版本排障最直观 |
| `smile` | 性能、体积与兼容性的平衡 | Redis 默认；二进制 JSON，仍复用项目 Jackson 配置 |
| `kryo` | 复杂对象、循环引用、希望使用成熟二进制格式 | Kryo 5 二进制对象图；无需预注册业务类，实例通过线程安全对象池复用，适配虚拟线程 |

Kryo 本身不是线程安全的，框架使用线程安全对象池复用实例，不会在每个虚拟线程中创建一份 `ThreadLocal`。Kryo 会在缓存字节中携带 Java 类型信息，框架无法预先注册全部业务实体，因此只应用于可信缓存存储；不要让用户提交的任意字节直接进入 Redis 或 Ehcache 磁盘目录。读取失败时，框架会删除损坏条目并回源数据源。

`kryo` 更适合可丢弃、短生命周期缓存，不应把缓存字节当作长期持久化协议。实体字段结构或 Kryo 版本发生较大变化时，旧条目可能无法读取，但框架会删除该条目并重新查询数据源。它不经过 Jackson，因此 Jackson 自定义序列化器不会作用于 Kryo 格式。

Kryo 不需要额外 JVM 参数，启用方式如下：

```yaml
yulinlin:
  cache:
    ehcache:
      serializer: kryo
    # 使用 cache-redis 时改为：
    # redis:
    #   serializer: kryo
```

需要观测时开启统计并注入具体实现：

```java
@Resource
private RedisQueryCache redisQueryCache;

RedisQueryCache.Stats stats = redisQueryCache.stats();
long localEntries = redisQueryCache.estimatedLocalSize();
redisQueryCache.resetStatistics();
```

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-query"></a>
<!-- source: doc/cache/query.md -->
<a id="ai-cache-query-orm-查询缓存"></a>
## ORM 查询缓存

[文档首页](../README.md) / [缓存](../cache/README.md)

cache()、CacheMode、默认 TTL 和查询行为。

<a id="ai-cache-query-本页导航"></a>
### 本页导航

- [启用查询缓存](#ai-cache-query-启用查询缓存)
- [CacheMode](#ai-cache-query-cachemode)

<a id="ai-cache-query-启用查询缓存"></a>
### 启用查询缓存

`cache()` 不传参数时使用系统默认值 `yulinlin.cache.ttl`，默认 10 分钟；`cache(Duration)` 只覆盖当前查询：

```java
List<SysUser> users = ModelSelectWrapper
        .newInstance("mysql", SysUser.class)
        .cache() // 使用 yulinlin.cache.ttl
        .where(where -> where.eq("status", 1))
        .selectList();

List<SysUser> shortLived = ModelSelectWrapper
        .newInstance("mysql", SysUser.class)
        .cache(Duration.ofSeconds(30))
        .where(where -> where.eq("status", 1))
        .selectList();
```

自定义 SQL 同样支持缓存：

```java
QueryRequest<SysUser> request = QueryRequest.newInstance(
        "select * from sys_user where status = #{status}",
        Map.of("status", 1),
        SysUser.class
);
request.setSession("mysql");
request.cache(); // 默认 TTL；也可 cache(Duration.ofSeconds(30))
List<SysUser> users = request.selectList();
```

列表、分页内部的 count、group、统计结果和空列表都可以进入缓存。查询异常不会缓存。级联查询、批量预加载和懒加载会继承入口查询的缓存模式与请求级 TTL。

同一条查询使用不同 TTL 时会生成不同物理 Key，互不覆盖。默认 `after-write` 下读取不会续期；Provider 配置为 `after-access` 时，命中会按该条目的 TTL 重新计时。

<a id="ai-cache-query-cachemode"></a>
### CacheMode

`CacheMode`明确控制一次查询是否读缓存、访问数据源和写缓存：

| 模式 | 读缓存 | 未命中访问数据源 | 写缓存 |
| --- | --- | --- | --- |
| `NONE` | 否 | 是 | 否 |
| `CACHE_ONLY` | 是 | 否 | 否 |
| `READ_THROUGH` | 是 | 是 | 是 |
| `REFRESH` | 否 | 是 | 是 |

```java
// cache() 等价于 READ_THROUGH
List<SysUser> cached = ModelSelectWrapper.newInstance("mysql", SysUser.class)
        .cache(CacheMode.READ_THROUGH)
        .selectList();

// 只允许读取已有缓存；未命中抛出 CacheMissException，绝不查询数据库
List<SysUser> offline = ModelSelectWrapper.newInstance("mysql", SysUser.class)
        .cache(CacheMode.CACHE_ONLY)
        .selectList();

// 强制查询数据库并覆盖缓存
List<SysUser> refreshed = ModelSelectWrapper.newInstance("mysql", SysUser.class)
        .cache(CacheMode.REFRESH, Duration.ofMinutes(5))
        .selectList();
```

未调用 `cache(...)` 时为 `NONE`。没有引入缓存 Provider 时，`READ_THROUGH`和`REFRESH`仍能查询数据源，但不会保存结果；`CACHE_ONLY`一定抛出 `CacheMissException`。

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-client"></a>
<!-- source: doc/cache/client.md -->
<a id="ai-cache-client-cacheclient-业务缓存"></a>
## CacheClient 业务缓存

[文档首页](../README.md) / [缓存](../cache/README.md)

选择缓存对象，读写、回源、批量和清理。

<a id="ai-cache-client-本页导航"></a>
### 本页导航

- [业务缓存：CacheClient 管理，Cache 操作](#ai-cache-client-业务缓存cacheclient-管理cache-操作)

<a id="ai-cache-client-业务缓存cacheclient-管理cache-操作"></a>
### 业务缓存：CacheClient 管理，Cache 操作

框架始终暴露一个可注入的 `CacheClient` Bean，仅负责选择、查看缓存。通过它获取 `Cache` 对象后进行业务数据读写。两个接口位于 `com.yulinlin.data.cache`（cache-core 模块），不要与 Spring 的同名 Cache 接口混用。业务缓存与 ORM 使用独立的 Key 和版本域，数据库写操作不会误删验证码、接口结果等业务缓存。

```java
@Resource
private CacheClient cacheClient;

Cache cache = cacheClient.getCache();
cache.set("user", "10001", user); // 使用系统默认 TTL
cache.set("user", "10002", user, Duration.ofMinutes(30));

SysUser cachedUser = cache.get("user", "10001", SysUser.class);
boolean exists = cache.exists("user", "10001");
cache.remove("user", "10001");
cache.clear("user"); // 整个业务命名空间立即失效
cache.clear();       // 只清理当前实现的业务缓存，不清理 ORM 查询缓存
```

选择指定实现，不改变全局默认缓存：

```java
Cache local = cacheClient.getCache("caffeine");
Cache redis = cacheClient.getCache("redis");
local.set("user", "10001", user);
redis.set("user", "10001", user, Duration.ofMinutes(5));

SysUser loaded = redis.getOrLoad(
        "user", "10003", SysUser.class, Duration.ofMinutes(5),
        () -> loadUser("10003")); // loadUser 是业务自行提供的方法

String defaultName = cacheClient.defaultName();
boolean hasRedis = cacheClient.contains("redis");
Set<String> names = cacheClient.names();
Map<String, Cache> caches = cacheClient.caches(); // 只读视图
```

单实现不必配置默认值；多实现必须配置 `yulinlin.cache.default`。每个实现复用一个 `Cache` 对象及其加载锁，默认选择与显式选择同一实现得到同一个对象。名称不存在直接报错；`contains` 对不存在、null 或空白名称返回 false。不提供运行时注册、删除或切换默认值。

`Cache.name()` / `available()` 描述当前缓存；`clear(namespace)` 仅清当前实现的对应业务命名空间，`clear()` 仅清当前实现的全部业务缓存。都不会广播到其他实现，不执行 Redis FLUSHDB，也不清 ORM 缓存。

`CacheClient` 本身只负责选择缓存：数据读写都通过 `getCache()` 或 `getCache(name)` 返回的缓存对象完成。

集合等泛型数据使用 Jackson `TypeReference`：

```java
List<SysUser> users = cache.get(
        "user-list", "enabled",
        new TypeReference<List<SysUser>>() {}
);
```

`getOrLoad`支持 Class 和 TypeReference，均有默认 TTL 和指定 TTL 两种重载。单进程同一缓存对象内使用分段锁和二次检查，不保证跨进程只回源一次；加载结果为 null 时不写入缓存，加载异常向调用方传递：

```java
SysUser loadedUser = cache.getOrLoad(
        "user", userId, SysUser.class, Duration.ofMinutes(10),
        () -> userService.findById(userId)
);

List<SysUser> users = cache.getOrLoad(
        "user-list", "enabled", new TypeReference<List<SysUser>>() {},
        () -> loadEnabledUsers());

cache.setAll("user", Map.of("10001", user1, "10002", user2));
cache.setAll("user", Map.of("10003", user3), Duration.ofMinutes(5));
Map<String, SysUser> hits = cache.getAll(
        "user", List.of("10001", "10002"), SysUser.class);
cache.removeAll("user", List.of("10001", "10002"));
```

批量操作当前复用逐条 API，不新增线程或队列，不保证原子性；中途失败可能已有部分生效。`getAll` 只返回命中的条目。Redis 原有异步写入模式继续有效，批量方法返回不等于所有 Redis 写入均已完成。

业务缓存不接受空 namespace、空 key 或 `set(..., null)`。不传 TTL 或传 null 使用配置默认 TTL。不引入任何缓存实现时，ORM 正常启动并直接访问数据库；`getCache()` 返回空缓存，`available()` 为 false，读取未命中，写入/清理无操作，`getOrLoad` 正常执行加载函数。此时 `defaultName()` 返回 null，`names()` / `caches()` 为空；显式 `getCache("redis")` 仍报错。

`CacheClient` 不提供按表、实体或全部 ORM 缓存的手动清理入口，也不解析数据源和实体注解。ORM 写入后的失效由 `clear-on-write` / `clearCache(true)` 控制；需要刷新某条查询时使用 `.cache(CacheMode.REFRESH)`。绕过框架直接修改数据库不会自动触发 ORM 缓存失效，需要等待 TTL 或针对受影响查询刷新。业务缓存的 `Cache.clear(...)` 不能用于清理 ORM 查询缓存。

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。

---

<a id="ai-cache-invalidation"></a>
<!-- source: doc/cache/invalidation.md -->
<a id="ai-cache-invalidation-缓存-key失效与一致性"></a>
## 缓存 Key、失效与一致性

[文档首页](../README.md) / [缓存](../cache/README.md)

按主键行失效、表命名空间、多数据源隔离及并发边界。

<a id="ai-cache-invalidation-本页导航"></a>
### 本页导航

- [Key 规则](#ai-cache-invalidation-key-规则)
- [失效和一致性](#ai-cache-invalidation-失效和一致性)
- [单条件按主键行失效](#ai-cache-invalidation-单条件按主键行失效)
- [并发与对象边界](#ai-cache-invalidation-并发与对象边界)

<a id="ai-cache-invalidation-key-规则"></a>
### Key 规则

Key 在 `core` 中统一生成，不依赖某一种数据库最终 SQL：

```text
MurmurHash3-x64-128(
    版本
  + 路由后的 group/cluster
  + Session 类型
  + entityClass/fromClass
  + 查询类型
  + 完整 INode 元数据
  + 实际 TTL
  + 全局版本与依赖表版本
)
```

元数据直接流入128位哈希器，不构建完整中间字符串。`CacheKey` 在内存中只保存两个 `long`；Caffeine 直接使用该对象作为 Key，Ehcache/Redis 持久化或日志输出时才按需生成 `v2:` 开头的32位十六进制文本。实体反射字段通过 `ClassValue` 缓存，不会在每次查询时重新扫描、排序。

`CommandNode` 的 SQL、参数名、参数类型和值都属于 INode 元数据。因此相同 SQL 的不同参数不会共用结果；MySQL、PostgreSQL、SQLite、H2、Elasticsearch 以及第三方 `AbstractSession` 实现都使用同一规则。Map 参数按键排序，参数插入顺序不会造成无意义的 Key 差异。

缓存命中时不会访问数据源，因此数据库模块的 `log=true` 不会打印 SQL。排障时可将 `com.yulinlin.data.cache.QueryCache` 调整为 DEBUG，查看 `HIT`、`MISS`、`REFRESH`、等待后命中以及事务/行锁绕过等事件；日志只记录哈希 Key，不记录缓存值。需要确认物理 SQL 时使用 `CacheMode.REFRESH` 或暂时关闭该次查询缓存。

分页内部的 `count` 使用独立的逻辑 Key：普通查询只保留 `from/join + where`，因此不同页码、页大小、排序、返回字段、高亮和行锁会复用同一个总数；聚合查询还会保留 `aggregations + metrics + having`，避免不同分组统计误命中。普通列表 Key 仍然包含分页和排序。未知的第三方 Wrapper 不做字段裁剪，继续使用完整节点生成 Key，以正确性优先。

数据源 group 必须进入 Key。同一个实体和条件在 `mysql`、`pgsql` 或其他 group 中不会串缓存；同一个逻辑 group 下的负载均衡节点可以共享逻辑 Key。

<a id="ai-cache-invalidation-失效和一致性"></a>
### 失效和一致性

缓存始终受 TTL 约束。引入缓存 Provider 后，标准 `insert/update/delete` 未指定策略时继承 `yulinlin.cache.clear-on-write`，默认在提交成功后清理相关查询缓存：

```java
int affected = ModelUpdateWrapper
        .newInstance("mysql", patch)
        .execute();

int deleted = ModelDeleteWrapper
        .newInstance("mysql", SysUser.class)
        .eq("status", 0)
        .clearCache(false) // 明确接受 TTL 窗口内的旧结果时，关闭本次清理
        .execute();
```

写操作只提供一个请求级 API：

| API | 行为 |
| --- | --- |
| 不调用 `clearCache(...)` | 继承 Provider 配置 `yulinlin.cache.clear-on-write` |
| `clearCache(true)` | 本次写入提交成功后清理相关查询缓存，覆盖全局 `false` |
| `clearCache(false)` | 本次写入不清理查询缓存，覆盖全局 `true` |

<a id="ai-cache-invalidation-单条件按主键行失效"></a>
#### 单条件按主键行失效

这是缓存 Provider 的内置能力，始终自动开启，不需要配置，也没有额外 API。只有已经调用 `cache(...)` 或使用 `@JoinCache` 的查询才会进入缓存；它不会让普通查询自动启用缓存。

单表、单个等值条件的缓存查询会记住结果里包含哪些主键行。之后的写入只让“结果可能变化”的缓存失效，其他缓存继续命中：

```java
List<SysUser> alice = ModelSelectWrapper.newInstance("mysql", SysUser.class)
        .eq("username", "Alice")
        .cache()
        .selectList();
```

以 `id` 为主键、已缓存 `id = 1`、`id = 2`、`username = '123456'`（结果是 id=1）、`username = 'other'`（结果是 id=2）为例：

| 写入 | 失效的缓存 | 保留的缓存 |
| --- | --- | --- |
| `update ... set status = ? where id = 1` | 结果包含 id=1 的：`id = 1`、`username = '123456'`；以及所有 `status = ?` 条件 | `id = 2`、`username = 'other'` |
| `update ... set username = ? where id = 2` | 结果包含 id=2 的；以及所有 `username = ?` 条件（改名可能让任何用户名查询的结果变化） | `id = 1` |
| `insert (id=5, username='abc', status=1)` | `id = 5`、`username = 'abc'`、`status = 1` 这三个条件值；自增主键（插入时没给 id）时再加上所有空结果的缓存；插入时没给值的字段（由数据库默认值决定）整体失效 | 其他条件值 |
| `delete ... where id = 1` | 结果包含 id=1 的 | 其他 |
| `update/delete ... where status = 2`（非主键条件） | `status = 2` 本身；不知道改了哪些行，其他字段的条件全部失效 | `status` 的其他值 |
| 多条件、`in`、范围、自定义 SQL、无法解析的写入 | 这张表的全部条件缓存 | 无 |

没有写入时这些缓存一直有效，直到 TTL 到期或被淘汰。用实体对象整体更新（`ModelUpdateWrapper.newInstance(user)`）时，SET 包含所有非空字段，即使值没变也按“修改了这些字段”处理；只想精确失效时，只设置真正修改的字段，例如 `ModelUpdateWrapper.newInstance(SysUser.class).field("status", 1).eq("id", 1)`。

识别规则：

- 查询必须是单表、非行锁，并且有效条件只有一个 `Eq`；框架工厂产生的空 `And/Or` 包装会被忽略。同一张表可以同时有多个字段的条件缓存，不会因为出现第二个字段而整表降级。
- 条件字段只识别普通列名或当前表已验证的别名前缀；JSON 路径、函数、引号字段和未知前缀直接按整表处理。
- 字段名先走实体的 `JoinField`/驼峰映射，条件值先走当前 Session 的 Coder；映射或编码结果无法安全识别时同样按整表处理。
- 结果实体必须恰好有一个 `@JoinMeta(primaryKey = true)` 字段才能登记具体行。没有主键、联合主键，或结果超过 64 行时，这条缓存登记为“依赖整张表”，这张表的任何写入都会让它失效。空结果登记为“空”，插入未知主键的行时失效。
- 更新、删除只有一个 `Eq` 时按上表处理；条件字段是主键时只影响这些行。
- 列表、分页、Count、聚合等缓存仍按表失效，不受本功能影响。
- 状态按 `Session 类型 + group + 物理表` 隔离；同表对应多个实体类时共享同一判断。主键字段以第一次登记为准，主键不一致的实体查询按“依赖整张表”处理。

回源期间的并发写入：查询在访问数据库前记下这张表的写入水位，回源后登记结果行时检查这些行有没有在水位之后被修改过、条件值版本有没有变化；任一不满足就不写缓存，这次查询的结果照常返回给调用方。依赖整张表或空结果的条目则要求回源期间这张表没有任何写入。

内存占用有上限：Caffeine、Ehcache 每张表最多保留 8192 个条件值版本、8192 个行绑定和 8192 个行修改记录，淘汰时一律按保守方向处理（淘汰行绑定前先让它关联的条件失效，忘记行修改记录时提高最低水位）。Redis 中条件值版本、行绑定都随查询 TTL 过期，行修改记录保留 10 分钟，回源超过 5 分钟的结果不写缓存。

分区 Key 仍保留完整查询信息，因此不同分页、排序、投影和 TTL 不会错误命中；条件值版本只负责让同一个条件值下的这些条目一起失效。没有引入缓存模块，或第三方 Provider 未实现 `scopeRows/registerRows/invalidateRows` 时，会安全回退为整表失效。

实体查询和写入优先从过滤器增强后的 `INode`、From/Join/Store 提取实际表名，节点无法识别表时才回退到 `@JoinTable`、`@JoinTableList`。动态分表不会同时混入注解中的原始逻辑表，Key、表级 TTL 和失效范围使用最终物理表；显式 `cacheNamespaces(...)` 始终追加。原始 SQL 不做表名猜测，有动态表或隐藏依赖时须显式声明实际命名空间。自定义 SQL 没有实体或节点表信息时，启用清理会退化为清理全部 ORM 查询缓存并输出警告：

```java
ExecuteRequest<Object> write = ExecuteRequest.newInstance(
        "update sys_user set status=#{status} where id=#{id}",
        Map.of("status", 1, "id", 7)
);
write.setSession("mysql");
int affected = write.clearCache(true).execute();
```

自定义查询若没有带 `@JoinTable` 的 `fromClass`，可用 `cacheNamespaces("sys_user", "sys_role")` 声明依赖表。这样任一表失效时，该复杂 SQL、JOIN 或聚合结果都会同时失效。

延迟写队列在真正写入成功后才清理，不在入队时清理。相同 `Session + 操作类型 + fromClass` 的请求合并时使用三态规则：任一请求显式 `true`，合并组就是 `true`；全部显式 `false`，合并组才是 `false`；包含未指定且没有 `true` 时保持未指定，执行时继承全局配置。

失效采用“命名空间版本号”，不会遍历百万级 Key：普通查询 Key 携带 `Session 类型 + group + 表名` 的版本快照；单条件查询携带表版本和对应条件值版本。写入成功后只递增相关版本，旧 Key 立即不可达，随后按自身 TTL 自然回收。Ehcache 的普通 namespace 版本会持久化；分区条目在进程重启后使用新的运行期版本，不会重新命中重启前的旧分区结果。Redis 会把普通版本和分区版本都保存在共享 Redis 元数据中；关闭 L1 时，各节点每次都读取共享版本。

事务规则：

- 普通单次写入在底层 Session 提交成功后按 `clearCache` 策略清理。
- `RouteSession` 多数据源事务会合并重复表名，只在最外层提交成功后统一清理。
- 多数据源提交中途失败、结果无法确定时会保守清理待处理缓存；最多多一次回源，不保留可能已提交数据的旧缓存。
- Spring 事务在 `afterCommit` 阶段清理；回滚或提交失败不清理。
- 活动事务内的查询直接访问数据源，不读取也不写入全局查询缓存，防止未提交结果在回滚后残留；事务内使用 `CACHE_ONLY` 会直接报告缓存不可用。
- `lock()` 行锁查询始终访问数据库，不会因为 `cache()` 命中而跳过加锁。
- 查询回源期间若并发发生更新，旧查询只能写入旧版本 Key，不能重新污染新版本缓存；单条件查询回源后还要登记结果行，结果行在回源期间被修改时直接放弃写缓存。

即使有主动失效，也应把 TTL 设置为业务可接受的最大兜底陈旧时间。事务外要求绝对强一致的查询使用 `CacheMode.NONE`。

<a id="ai-cache-invalidation-并发与对象边界"></a>
### 并发与对象边界

同一个 Key 回源时使用分段锁和二次检查，降低缓存到期瞬间的重复查询。缓存保存查询增强前的数据；返回给业务前会复制模型并创建当前调用需要的统一实体代理，旧事务代理不会被保存复用。

Ehcache 默认使用 JSON 字节保存结果，Redis 默认使用 Smile 字节保存结果；选择 JSON/Smile 时实体应符合 Jackson 的反序列化要求。连接、流、Statement、ResultSet 等资源对象不能作为缓存查询结果。

---

下一步：返回[缓存主题目录](../cache/README.md)按需选择相关专题。
