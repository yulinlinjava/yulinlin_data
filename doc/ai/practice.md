# yulinlin-data AI 指南：项目实践

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「项目实践」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [项目开发规范](#ai-practice-conventions)
- [公共实体与页面参数](#ai-practice-models)
- [通用 Service 与树服务](#ai-practice-service)
- [完整 CRUD 分层案例](#ai-practice-crud-example)
- [Admin RBAC 与 JWT 登录案例](#ai-practice-rbac)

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

<a id="ai-practice-conventions"></a>
<!-- source: doc/practice/conventions.md -->
<a id="ai-practice-conventions-项目开发规范"></a>
## 项目开发规范

[文档首页](../README.md) / [项目实践](../practice/README.md)

分层、事务、缓存、日志、批量和上线前检查。

<a id="ai-practice-conventions-本页导航"></a>
### 本页导航

- [核心规则](#ai-practice-conventions-核心规则)
- [推荐目录结构](#ai-practice-conventions-推荐目录结构)
- [事务与自动更新](#ai-practice-conventions-事务与自动更新)
- [推荐写法](#ai-practice-conventions-推荐写法)
- [缓存规范](#ai-practice-conventions-缓存规范)
- [日志规范](#ai-practice-conventions-日志规范)
- [多数据源规范](#ai-practice-conventions-多数据源规范)
- [批量写入规范](#ai-practice-conventions-批量写入规范)
- [Schema 管理规范](#ai-practice-conventions-schema-管理规范)
- [常见反例](#ai-practice-conventions-常见反例)
- [上线前评审清单](#ai-practice-conventions-上线前评审清单)

<a id="ai-practice-conventions-核心规则"></a>
### 核心规则

| 层次 | 应该负责 | 不应负责 |
| --- | --- | --- |
| Controller | HTTP 参数校验、身份与响应 DTO | 组装 Wrapper、开启事务、返回可变持久化实体 |
| Service | 业务规则、事务边界、自动更新作用域、结果组装 | 依赖 Controller 或吞掉异常 |
| Repository | 声明式查询和标准 CRUD，可选查询缓存与数据源路由 | 业务事务、跨多个 Repository 的流程 |
| Entity | 表映射、字段与索引元数据 | Controller 响应协议和与表无关的业务状态 |
| DTO/VO | 请求、响应、JoinQuery 投影或统计结果 | 拥有表结构；不要与完整 Entity 同时 `autoSchema=true` |

默认决策：

1. 事务标在 Spring 管理的 Service public 方法上。
2. 需要 setter 自动回写时，在同一个 Service 方法上组合 `@Transactional + @JoinSync`。
3. Repository 默认不承担业务事务；缓存只标记查询方法。
4. 一般查询返回 DTO；需要修改的代理 Entity 不逃离原始线程和事务。
5. 多数据源时明确 group；不依赖 Bean 注册顺序或 `primary` 名称。
6. 查询缓存是可丢失的加速层，不是事务一致性或业务状态存储。
7. 写入必须校验主键或条件，并检查影响行数；不假设“调用没报错”等于写入成功。
8. 同一物理表只有一个完整 Entity 拥有自动 Schema；字段改名、改类型和数据搬迁使用版本化脚本。
9. 默认开启驼峰转下划线映射；标准映射不要重复填写 `@JoinField.name`。

例如下面的属性会自动映射到数据库列 `base_pushes`：

```java
@JoinField(description = "基础推荐量")
private long basePushes;
```

`basePushes -> base_pushes`、`tenantId -> tenant_id`、`crtTime -> crt_time` 都属于标准映射。只有物理列名无法由属性名按该规则得到时，才显式填写 `name`，例如属性 `username` 对应历史列 `user_name`；如果关闭某个数据源的 `map-underscore-to-camel-case`，则以该数据源的实际映射规则为准。

<a id="ai-practice-conventions-推荐目录结构"></a>
### 推荐目录结构

按业务域组织代码，不要把整个项目的 Controller、Service、Entity 分成三个巨型目录：

```text
com.example.app
├── user
│   ├── api
│   │   ├── UserController.java
│   │   └── UserResponse.java
│   ├── domain
│   │   └── UserEntity.java
│   ├── repository
│   │   └── UserRepository.java
│   └── service
│       └── UserService.java
├── video
│   └── ...
└── shared
    ├── config
    └── error
```

Repository 扫描和 Schema 扫描是两件事：`yulinlin.repository.scan-packages` 找接口，`yulinlin.<module>.schema-packages` 找显式 `autoSchema=true` 的完整实体。两者都可按业务包递归扫描。

<a id="ai-practice-conventions-事务与自动更新"></a>
### 事务与自动更新

<a id="ai-practice-conventions-推荐写法"></a>
#### 推荐写法

```java
@Transactional
@JoinSync
public void changeProfile(String id, String username) {
    UserEntity user = repository.findByIdEq(id);
    if (user == null) throw new IllegalArgumentException("user not found");
    user.setUsername(username);
}
```

- `@Transactional` 和 `@JoinTransaction` 由同一个 ORM Advisor 委托 RouteSession，嵌套使用 JDBC 保存点，不注册 Spring 事务管理器。`@JoinSync` 只决定查询是否返回自动更新代理。
- 默认对所有逃出事务范围的异常回滚，包括受检异常；显式 noRollbackFor 可覆盖普通业务异常。非默认 Spring 传播、隔离、超时、只读或事务管理器配置会报错，详见[注解兼容](relations.md#ai-relations-transactions-spring-transactional)。
- 必须通过 Spring Bean 从外部调用 public 方法；`this.changeProfile(...)` 式自调用会绕过 Spring AOP。
- 不要将代理 Entity 传给异步任务、虚拟线程或事务外的 Controller。它只能在创建它的原线程和原事务中 setter。
- 业务失败让异常离开事务范围；可忽略的操作包进内层 transaction，并在外层捕获。内层回滚后外层可继续，致命资源错误除外。
- 只读方法不加 `@JoinSync`。全局 `yulinlin.data.auto-update=true` 适合对边界非常一致的项目；一般项目优先显式方法注解。
- Repository 方法可使用 `@JoinSync` 只增强特定查询，但仍需外层 Service 活动事务。推荐默认放在 Service，避免事务和更新意图分散。

自动更新跳过 null，`setX(null)` 不表示把列清为 SQL NULL。如果业务必须清空列，使用参数化自定义 SQL；不要利用字符串拼接绕过参数绑定。

<a id="ai-practice-conventions-缓存规范"></a>
### 缓存规范

```java
@JoinCache
UserEntity findByUsernameEq(String username);
```

- 只缓存价值明确、读多写少且可接受 TTL 窗口的查询。不是每个 Repository 方法都应该加缓存。
- 引入缓存 Provider 后，`yulinlin.cache.clear-on-write`默认 `true`；标准 insert/update/delete 在事务提交成功后按表 namespace 清理缓存，回滚不清理。
- 写 Wrapper 和 `ExecuteRequest` 只使用 `clearCache(boolean)` 覆盖单次行为。一般保持默认；只有明确接受 TTL 窗口内旧结果时才使用 `clearCache(false)`。
- 自定义查询或跨表投影无法完整推导依赖时，通过 `@JoinCache.namespaces` 或查询请求的 `cacheNamespaces(...)` 补充表命名空间；自定义写 SQL 开启清理时会退化为清理全部 ORM 查询缓存。
- 事务内必须读到最新数据的查询使用 `CacheMode.NONE`；强制回源并重写缓存使用 `CacheMode.REFRESH`。
- 未引入缓存 Provider 时，普通查询安全回源数据库，`QueryCacheProperties` 不会启用，写路径也不解析 namespace 或执行失效。一个应用只选 Caffeine、Ehcache 或 Redis 之一；`cache-redis` 已自带可选 Caffeine L1，不要再重复引入 `cache-caffeine`。
- 默认 TTL 放在 `yulinlin.cache.ttl`，默认不让 TTL 参与 Key。监控统计默认关闭，只在确实需要观测时开启。

<a id="ai-practice-conventions-日志规范"></a>
### 日志规范

面向开发和运维人员的日志描述统一使用中文。SQL 执行日志的指标也使用中文，如 `数据源`、`节点`、`总耗时`、`平均每条耗时`、`参数`；类名、SQL、异常类型以及数据库标识值保持原样。业务日志和事务生命周期日志可保留既有结构化键，避免不必要的接口变化；日志采集规则需按实际格式配置。

推荐写法：

```java
log.info("订单创建成功 orderId={} userId={}", orderId, userId);
log.warn("缓存条目超过大小限制，已跳过 key={} sizeBytes={} limitBytes={}",
        key, actualBytes, limitBytes);
log.error("支付回调处理失败 orderId={} channel={}", orderId, channel, error);
```

统一规则：

- 描述动作和结果，例如“SQL执行成功”“延迟写队列刷新完成”“控制器发生未处理异常”，不要只写“失败”或一串对象值。
- 使用 `{}`占位符记录上下文，不使用字符串拼接；字段键保持稳定，便于日志平台查询。
- 捕获异常时把 `Throwable`作为最后一个参数传入，保留完整堆栈；不要只打印 `error.getMessage()`。
- `DEBUG`用于批次、缓存命中等高频诊断；`INFO`用于重要生命周期和明确成功事件；`WARN`用于可恢复、已降级或将重试的问题；`ERROR`用于本次操作失败、数据被丢弃或必须人工处理的问题。
- 同一异常只在能够补充业务上下文或最终处理它的层记录一次，随后继续抛出的中间层不要重复打印相同堆栈。
- 不记录密码、密钥、令牌、完整身份证号、银行卡号和未脱敏请求体。SQL参数日志也必须遵守长度限制与脱敏策略。
- 日志文字修改不应改变监控数据结构。数据库监控使用独立记录对象，`elapsedMs`等字段含义保持稳定。

SQL 日志在同一事件内分行展示，方便控制台阅读：

```text
SQL慢查询 事务ID=none 数据源=mysql 节点=master 操作=select 总耗时=800ms
SQL="select ..."
参数=[...]
```

参数行只在 log-params 开启时输出。批量成功时增加平均每条耗时（分组总耗时 ÷ 操作数量，三位小数），失败不展示平均值；参数标签统一为“参数”，批量只打印受限参数摘要。并行各组耗时不能相加当作请求耗时。不要依赖整段日志文本进行业务控制；程序判断应使用异常、返回值或监控接口。采集日志文本时配置多行合并，内置 monitor 不依赖日志文本格式。

<a id="ai-practice-conventions-多数据源规范"></a>
### 多数据源规范

只有一个 group 时可省略指定；同时注册多个 group 时设定默认组：

```yaml
yulinlin:
  datasource:
    default-group: mysql
```

一个 Repository 始终属于同一数据源时，可在接口标记：

```java
@JoinRepository
@JoinSession("postgresql")
public interface SearchRepository extends BaseRepository<SearchEntity> {
    // 默认使用 postgresql
}
```

只有个别方法需要切换时使用方法级 `@JoinSession`。代码中显式 group 的 Request 优先级更高。不要在一条原始 SQL 中假设框架会自动翻译 MySQL、PostgreSQL、SQLite 和 H2 方言。

跨多个 group 的业务可使用 Service 层 `@JoinTransaction` 或 `RouteSession.transaction(...)` 统一收集参与会话。这是多个本地事务的协调提交，不是 2PC/XA；对严格原子性业务使用消息、补偿、幂等或专用分布式事务方案。

<a id="ai-practice-conventions-批量写入规范"></a>
### 批量写入规范

```java
@Transactional
public int importUsers(List<UserEntity> users) {
    if (users == null || users.isEmpty()) return 0;
    return ModelInsertWrapper.newInstance("mysql", users)
            .batch()
            .execute();
}
```

- 普通集合写入先使用 JDBC batch；事务外显式 batch 可拆独立连接并允许部分成功。需要整批原子性时包进 transaction，事务内自动单连接。
- `parallel-connections` 控制一个框架事务的最大物理连接数，`execute-batch-size` 控制一次 `executeBatch()` 的行数，都应结合连接池和数据库实测。
- SQLite 单文件只有一个写者，Session 会拒绝多连接拆组；不要用增加写线程的方式解决 SQLite 锁竞争。
- 业务上可以每批 128 个对象提交给上层，底层仍由 `execute-batch-size` 限制 JDBC 批大小。不为每 128 条数据创建一个新线程或新事务。
- 大文本、JSON 和二进制内容应限制单条大小；不把不受控的 InputStream 或超大对象混入普通批次。

允许一分钟左右最终一致的点赞、浏览统计等小批写入，可使用 `.queue().execute()` 交给全局 `yulinlin.data.queue` 合并；当前活动队列的 Node 总数达到 `flush-size`（默认 `1024`）会立即异步刷新，即使这些 Node 分布在多个不同分组中。它返回 `0` 只表示入队成功，不能放在事务内，也不适合依赖自增 ID、实际影响行数或严格操作顺序的业务。进程内队列没有硬容量上限；持续生产快于写入时会继续占用内存，应限流并监控积压。它也不是持久化消息系统，关键数据仍使用同步事务或可靠消息；大数据导入直接在业务异步任务中调用 `.batch()`，不通过延迟队列拆事务。

<a id="ai-practice-conventions-schema-管理规范"></a>
### Schema 管理规范

- 生产项目默认使用版本化 DDL 迁移；框架 `CREATE` 模式更适合本地数据库、新项目和可控表。
- 只有拥有全部持久化列的 Entity 设置 `autoSchema=true`。投影 DTO、Join 模型和统计模型保持 false。
- 自动 Schema 可创建表、缺失普通列和声明索引，不会安全推断字段改名、类型变更、删列、外键或数据转换。
- 先用 `EntitySession.createTableSql(Entity.class)` 审查 DDL，再在目标环境启用自动初始化。所有执行的 Schema SQL 都应在日志中可见。

<a id="ai-practice-conventions-常见反例"></a>
### 常见反例

| 反例 | 问题 | 推荐替代 |
| --- | --- | --- |
| Controller 直接调 Wrapper | 协议层与数据层耦合，无法统一事务 | Controller 只调 Service |
| 在 Repository 方法开事务，返回后再 setter | Repository 返回时事务可能已结束 | Service 上组合 `@Transactional + @JoinSync` |
| 实现 `ISuperService` 后不声明事务 | 接口默认方法只封装 CRUD，不会自动开启事务 | 在具体 Service 业务入口上使用 `@Transactional` |
| 把 `save()` 当成无竞态 UPSERT | 实际是先查后分组写入，并发请求可同时判断为不存在 | 已知操作类型时使用 `insert/update`，并依赖唯一索引保底 |
| 将 `ITreeService.deleteById*` 当作普通单行删除 | 该默认实现会级联删除后代节点 | 事务内执行，接口命名和二次确认明确告知级联语义 |
| 全局开启自动更新，却大量无事务查询 | 需要代理的查询会明确报“请开启事务” | 默认关闭，在写业务方法显式 `@JoinSync` |
| 将 `@JoinCache` 加到写方法 | 缓存注解是查询策略，不是写入清理开关 | 保留全局 `clear-on-write`，或在写 Wrapper 上调用 `clearCache(boolean)` |
| 多 group 不配默认值，也不显式路由 | 框架无法判断业务数据库 | 配置 `default-group` 或使用 group/`@JoinSession` |
| 在事务中启动 `CompletableFuture` 修改同一实体 | ThreadLocal、连接和代理不自动跨线程 | 同一事务同步完成；异步任务自建业务边界 |
| 日志只写英文短语、拼接对象或只打印异常消息 | 难以直接阅读、无法稳定检索且丢失堆栈 | 中文描述 + 稳定字段键 + `{}`占位符，异常放最后一个参数 |
| 用 null 期望清空数据库列 | 普通更新和自动更新都跳过 null | 参数化自定义 SQL |
| 多个不完整模型共同拥有一张表的 Schema | 可创建残缺表或发生拥有者冲突 | 只让一个完整 Entity `autoSchema=true` |
| 把跨库本地协调当作分布式原子事务 | 某库提交后另一库仍可失败 | 设计幂等、补偿或专用分布式方案 |

<a id="ai-practice-conventions-上线前评审清单"></a>
### 上线前评审清单

- [ ] 所有写 Service 都有清晰的事务边界，通过 Spring Bean 外部调用。
- [ ] 使用 `@JoinSync` 的查询、setter 和提交处在同一线程与事务。
- [ ] 实体基类与物理表列一致；未重复声明继承的主键、审计时间或树字段。
- [ ] 实体具有无参构造、完整主键映射和可预期的列名；非列字段明确 `exist=false`。
- [ ] 更新和删除校验主键/条件及影响行数，已考虑 null 跳过语义。
- [ ] 缓存仅用于查询，TTL、namespace、`clear-on-write` 默认值和单次覆盖策略已明确，应用未同时引入两个 Provider。
- [ ] 多数据源项目设置了默认 group 或显式路由，原始 SQL 已按目标方言审查。
- [ ] 业务日志使用中文描述和稳定字段键，异常保留完整堆栈，敏感信息已经脱敏。
- [ ] 多连接批处理已在真实驱动、连接池和数据库上压测；SQLite 未强行并发写入。
- [ ] 每张自动表只有一个 Schema 拥有者，生产字段改名和类型变更都有可回滚迁移脚本。
- [ ] 测试至少覆盖成功提交、异常回滚、缓存未命中/失效、批量失败和多数据源路由。

如果项目不使用 Repository，保留相同的分层和事务规则，在 Service 中使用 Model Wrapper 即可。Repository 是声明式入口，不是使用事务、缓存或自动更新的强制前提。

---

下一步：返回[项目实践主题目录](../practice/README.md)按需选择相关专题。

---

<a id="ai-practice-models"></a>
<!-- source: doc/practice/models.md -->
<a id="ai-practice-models-公共实体与页面参数"></a>
## 公共实体与页面参数

[文档首页](../README.md) / [项目实践](../practice/README.md)

PagePo、JoinWhere、R、IdEntity、SuperEntity 和 TreeEntity。

<a id="ai-practice-models-本页导航"></a>
### 本页导航

- [公共业务模型](#ai-practice-models-公共业务模型)
- [页面查询对象：`PagePo + @JoinWhere`](#ai-practice-models-页面查询对象pagepo--joinwhere)
- [统一 Controller 响应：`R<E>`](#ai-practice-models-统一-controller-响应r)
- [基础实体选择](#ai-practice-models-基础实体选择)
- [`IdEntity`](#ai-practice-models-identity)
- [`SuperEntity`](#ai-practice-models-superentity)
- [`TreeEntity`](#ai-practice-models-treeentity)
- [自定义项目基类](#ai-practice-models-自定义项目基类)

<a id="ai-practice-models-公共业务模型"></a>
### 公共业务模型

框架把常见的页面查询、分页结果和 Web 响应模型集中提供给业务项目，避免每个模块重复声明 `pageNumber`、`pageSize`、排序、ID 和列表等字段。它们是对外公共 API，不是 ORM 内部临时对象。

| 类型 | 所属模块 | 用途 |
| --- | --- | --- |
| `PagePo` | `common` | 页面查询入参基类，统一分页、排序和运行时追加条件 |
| `OrderItem` | `common` | 一个排序字段及升降序 |
| `PageVo<E>` | `common` | Web 层分页响应类型，继承 `Page<E>` |
| `Page<E>` | `lang` | ORM 和 Service 共用的分页结果，包含当前页列表、总数和扩展值 |
| `IdPo` | `starter` | Web 接口的单个字符串 ID 入参 |
| `ListPo<E>` | `starter` | Web 接口的通用列表入参 |
| `R<E>` | `starter` | 标准 Web 响应体 |

这些类型按使用的门面模块引入。只使用 ORM 的项目可直接使用 `PagePo`和 `Page`，不必为了 `IdPo`或 `R`引入 Web Controller。它们也不要求实现 Java `Serializable`，HTTP JSON 仍由 Spring/Jackson 处理。

<a id="ai-practice-models-页面查询对象pagepo--joinwhere"></a>
#### 页面查询对象：`PagePo + @JoinWhere`

页面列表查询推荐为每个业务页面定义一个很薄的 `XxxPo extends PagePo`。父类统一携带分页和排序，子类只声明本页面的业务条件：

```java
package com.example.app.pay.api;

import com.yulinlin.data.common.domain.po.PagePo;
import com.yulinlin.data.core.anno.ConditionEnum;
import com.yulinlin.data.core.anno.JoinWhere;
import com.yulinlin.data.lang.util.DateTime;
import lombok.Data;

import java.util.List;

@Data
public class PayChannelPo extends PagePo {

    @JoinWhere(condition = ConditionEnum.eq)
    private String platformId;

    @JoinWhere(condition = ConditionEnum.eq)
    private String status;

    @JoinWhere(condition = ConditionEnum.between)
    private List<DateTime> crtTime;
}
```

Controller 只接收业务查询对象，Service 复用 `ISuperService.page(PagePo)`：

```java
@PostMapping("/page")
public R<Page<PayChannelEntity>> page(@RequestBody PayChannelPo po) {
    return R.ok(payChannelService.page(po));
}
```

请求可以同时携带业务条件、分页和排序：

```json
{
  "pageNumber": 1,
  "pageSize": 20,
  "platformId": "web",
  "status": "enabled",
  "crtTime": ["2026-10-01 00:00:00", "2026-10-15 23:59:59"],
  "orderList": [
    { "name": "crtTime", "asc": false }
  ]
}
```

`ISuperService.page(po)`先使用 `ReflectionUtil.hasField(实体类, name)` 校验 `PagePo.and/or` 和 `orderList` 中的字段名，全部通过后再创建 Wrapper、解析查询对象、合并条件并应用分页和排序。业务使用服务入口即可：

```java
Page<PayChannelEntity> result = payChannelService.page(po);
```

查询对象解析遵循以下规则：

- 只有带 `@JoinWhere` 且实际提供值的子类字段生成 WHERE；`pageNumber`、`pageSize`和 `orderList`没有该注解，不会成为查询条件。
- `@JoinWhere.name`省略时使用查询对象的 Java 属性名；查询属性与实体属性不同时显式填写实体属性名。
- `between`传入按“起始、结束”排列的两个值，`in`传集合；字段类型继续使用框架现有 SQL 编解码规则。
- `PagePo.and(...)`和 `or(...)`用于运行时才知道字段或操作符的补充条件，不是普通页面查询的必写步骤。
- `and/or` 的 Field.name 和 `orderList.name` 必须精确匹配实体类的实例字段，包含父类字段，排除静态字段；只声明 getter 而没有字段也不接受。不转换大小写、不去除首尾空格，不接受 SQL 表达式、表名前缀、模板、引号或与属性名不同的数据库列名。例如属性 `crtTime` 映射列 `crt_time`，客户端应传 `crtTime`。
- 非法字段、null 条目或缺失的条件运算符会在构造查询前抛出 `IllegalArgumentException`，不执行分页 count 或列表查询，由业务异常处理器返回提示。空列表和 null 列表仍表示不追加该类条件。
- 这个校验只判断属性存在，不代表当前用户可以筛选密码、密钥等内部字段，也不检查该属性是否对应真实数据库列。接口需要字段权限时，业务进一步限制允许筛选、排序的属性。
- 复杂嵌套 AND/OR、子查询或数据库专用表达式继续使用 Wrapper，不要把所有 SQL 逻辑塞进 PO。

不通过 `ISuperService`时，也可以直接把同一个查询对象传给指定数据源；手动从前端参数拼装动态条件或排序的代码，应先调用 `ReflectionUtil.hasField(实体类, name)` 校验并拒绝不合法名称，底层 Wrapper 的字符串入口仍可表达服务端可信的 SQL：

```java
Page<PayChannelEntity> result = ModelSelectWrapper
        .newInstance("mysql", PayChannelEntity.class, po)
        .page(po.getPageNumber(), po.getPageSize())
        .selectPage();
```

`PayChannelEntity.class`决定表、返回字段和结果类型，`PayChannelPo`只描述 WHERE、分页和排序输入。查询 PO 不需要 `@JoinTable`，也不应开启自动 Schema。`@JoinWhere`支持的操作符、空值和 AND/OR 精确语义见[查询条件对象](orm.md#ai-orm-query-查询条件对象)。

<a id="ai-practice-models-统一-controller-响应r"></a>
#### 统一 Controller 响应：`R<E>`

普通 JSON Controller 统一使用 `@PostMapping + @RequestBody`并显式返回 `R<E>`。查询、详情、创建、修改和删除都把参数放进一个 JSON 请求体；配置设备密钥或自定义 CryptoCodec 后，无注解接口也使用全局加解密规则，`@ApiCrypto(false)` 用于兼容明密文请求、保持响应明文。框架不会自动把任意返回对象包装为 R。

```java
@PostMapping("/page")
public R<Page<PayChannelEntity>> page(@RequestBody PayChannelPo po) {
    return R.ok(payChannelService.page(po));
}

@PostMapping("/delete")
public R<Void> delete(@RequestBody IdPo po) {
    payChannelService.delete(po.getId());
    return R.ok();
}
```

标准工厂方法：

| 方法 | 结果 |
| --- | --- |
| `R.ok()` | 成功且没有响应数据 |
| `R.ok(data)` | 成功并返回数据 |
| `R.ok(data, message)` | 成功并返回数据和提示 |
| `R.fail(message)` | 默认 `500`失败响应 |
| `R.fail(code, message)` | 指定错误码的失败响应 |

成功响应默认 `code=200`、`ok=true`；失败工厂始终设置 `ok=false`。每个新响应都会写入当前 `timestamp`，`crypt`默认 false。

`starter`默认注册最低优先级的异常处理器：参数绑定或 JSON 格式错误返回 `400`；`ApiException`携带 `400–599`标准 HTTP 错误码时使用该状态，其他数值按 `400`处理；`ResponseStatusException`保留 HTTP 状态；未识别异常记录完整服务端日志并返回 `500 + 系统繁忙，请稍后重试`。错误 HTTP 状态和 `R.code`保持一致；业务项目可以提供更高优先级的 `@RestControllerAdvice`覆盖细分规则。不要把 SQL、文件路径、密钥或异常堆栈写进客户端 `msg`。

接口按全局规则需要加密且返回 `R`时，只替换并加密 `data`，随后设置 `crypt=true`；`code`、`ok`、`msg`和 `timestamp`保持明文。`data == null`时跳过加密并保持 `crypt=false`，错误提示因此无需客户端先解密。详细协议见[接口安全](../security/README.md)。

业务 JSON 接口不要用 `@GetMapping`、`@PutMapping`、`@PatchMapping`或 `@DeleteMapping`承载加密参数，也不要把敏感条件放在 query/path 中。监控页面、静态资源、健康检查、文件下载、图片/视频/音频流、SSE、重定向以及直接写 `HttpServletResponse`的接口不受这条约束；流式响应不使用 `R`包装，应配置 `crypto.exclude-paths` 跳过 JSON 加解密流程，不能仅靠不写注解规避。

<a id="ai-practice-models-基础实体选择"></a>
### 基础实体选择

`common` 模块提供了几个可复用实体。它们不只是字段集合，还实现了 `AbstractModel` 的 CRUD 便捷入口和写入前生命周期，因此应按表结构选择，不要为了少写字段而继承。

| 类型 | 持久化字段 | 自动行为 | 适用场景 |
| --- | --- | --- | --- |
| 普通 POJO | 自行定义 | 无 | 数据库自增主键、`Long`/UUID 主键、投影结果或非标准表 |
| `IdEntity<E>` | `String id` | 插入前在 `id` 为 null 或空串时生成 Snowflake 字符串 ID | 大多数由应用生成字符串主键的业务表 |
| `SuperEntity<E>` | `id`、`crtTime`、`uptTime` | 包含 `IdEntity` 行为，插入时补齐空的创建/更新时间 | 同时具有主键和审计时间列的表 |
| `TreeEntity<E>` | `id`、`crtTime`、`uptTime`、`parentId`、`parentPath` | 默认根节点 ID 为 `"0"`，`selectTree()` 可按 `ITreeNode` 组装 `children` | 菜单、部门和分类等树表 |
| `EntityCounter` | 不持有表字段 | 按主键立即/聚合自增更新；或按非数字维度聚合数字字段后批量插入统计记录 | 播放量、点击量、热度和分渠道统计；它是写入门面，不作为实体父类 |

<a id="ai-practice-models-identity"></a>
#### `IdEntity`

```java
@JoinTable(value = "sys_user", autoSchema = true)
public class UserEntity extends IdEntity<UserEntity> {
    @JoinField(textLength = 64, description = "登录用户名")
    private String username;

    public UserEntity() { }
    // getter/setter
}
```

`id` 已声明为主键和默认条件字段，子类不要再次定义同名字段。插入前的 `insertBefore()` 会保留业务已设置的 ID，仅在未设置时调用 `generateId()`。需要其他应用侧 ID 策略时可在子类重写 `generateId()`；如果主键由数据库自增、序列或触发器产生，应改用普通 POJO 并显式定义主键。

`nextIncrId()` 会用表中当前最大 ID 初始化进程内计数器，之后在本进程递增。它不是数据库自增 ID，也不保证多实例唯一；分布式业务保持默认 Snowflake 策略或接入统一 ID 服务。

计数类写入使用实体计数器：已有视频记录使用 `EntityCounter.update(VideoEntity.class, videoId).inc(VideoEntity::getViewCount).submit()`；统计明细使用 `EntityCounter.insert(stat).submit()`，非数字字段作为维度、数字字段分别累加，默认一分钟批量插入。不要提前填充统计实体的 ID/时间，以免它们意外成为不同维度。立即写入、类型范围、聚合规则、配置和数据丢失边界见[实体计数器](write-sync.md#ai-write-sync-counter-实体计数器)。

多字段增量也可以新建模型，仅设置主键和本次增量后调用 `EntityCounter.update("mysql", delta).submit()`，或 `EntityCounter.update(delta).execute()` 立即写入。数字正值增加、负值减少，非数字字段忽略，主键只作条件。不要传入查回的完整实体：它不是覆盖更新，已有的非零数字都会再次累加。模型更新不触发 `updateBefore`、自动更新时间或版本校验，完整用例见 [通过模型提交更新增量](write-sync.md#ai-write-sync-counter-通过模型提交更新增量)。

<a id="ai-practice-models-superentity"></a>
#### `SuperEntity`

```java
@JoinTable(value = "video_comment", autoSchema = true)
public class CommentEntity extends SuperEntity<CommentEntity> {
    @JoinField(description = "视频 ID")
    private String videoId;

    @JoinField(textType = TextTypeEnum.text, description = "评论内容")
    private String content;

    public CommentEntity() { }
    // getter/setter
}
```

`crtTime` 和 `uptTime` 的 Java 类型都是框架 `DateTime`，按驼峰转下划线规则对应 `crt_time` 和 `upt_time`。只有物理表确实具有这两列时才继承 `SuperEntity`；自动 Schema 也会把继承字段当作真实列处理，并在 MySQL、PostgreSQL、H2 中创建原生时间列，在 SQLite 中创建固定格式 TEXT 列。

当前 `updateBefore()` 只在 `uptTime == null` 时填入当前时间。如果业务要求每次更新都刷新时间，应在写入前显式 `setUptTime(DateTime.now())`，或在项目自定义父类中重写 `updateBefore()`，不要把“非空时保留原值”误解为无条件自动刷新。

<a id="ai-practice-models-treeentity"></a>
#### `TreeEntity`

```java
@JoinTable(value = "sys_menu", autoSchema = true)
public class MenuEntity extends TreeEntity<MenuEntity> {
    @JoinField(textLength = 64, description = "菜单名称")
    private String name;

    public MenuEntity() { }
    // getter/setter
}
```

`children` 已标记 `@JoinField(exist = false)`，只用于内存树结构，不会成为表列。`parentId` 和 `parentPath` 是真实列；新节点没有指定父节点时使用全局根值 `"0"`。如果项目需要其他根值，应在启动配置阶段统一设置，不要在请求中反复修改这个静态值。

`ModelSelectWrapper.selectTree()` 会将查到的 `ITreeNode` 列表在内存中组装为树；普通 `selectList()` 仍返回扁平列表。`findChildren()` 和 `findParent()` 是使用默认 group 的便捷方法；在多数据源项目中，优先在 Service/Repository 明确路由后查询，避免树节点自身隐式选库。

<a id="ai-practice-models-自定义项目基类"></a>
#### 自定义项目基类

只有多张表真正共享同一列语义时才增加项目基类，例如所有业务表都具有租户 ID：

```java
public abstract class TenantEntity<E extends TenantEntity<E>> extends SuperEntity<E> {
    @JoinField(textLength = 64, description = "租户 ID")
    private String tenantId;

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
}
```

实体的泛型参数始终传具体类，例如 `UserEntity extends IdEntity<UserEntity>`。不要在子类重复声明 `id`、`crtTime`、`uptTime`、`parentId` 或 `parentPath`；重名字段会让反射映射、Schema 比对和更新条件变得不确定。与表无关的计算属性仍必须显式使用 `@JoinField(exist = false)`。

---

下一步：返回[项目实践主题目录](../practice/README.md)按需选择相关专题。

---

<a id="ai-practice-service"></a>
<!-- source: doc/practice/service.md -->
<a id="ai-practice-service-通用-service-与树服务"></a>
## 通用 Service 与树服务

[文档首页](../README.md) / [项目实践](../practice/README.md)

复用 ISuperService/ITreeService，区分 Repository 职责。

<a id="ai-practice-service-本页导航"></a>
### 本页导航

- [通用 Service 接口](#ai-practice-service-通用-service-接口)
- [`ISuperService` 用法](#ai-practice-service-isuperservice-用法)
- [`ITreeService` 用法](#ai-practice-service-itreeservice-用法)
- [与 Repository 如何选择](#ai-practice-service-与-repository-如何选择)

<a id="ai-practice-service-通用-service-接口"></a>
### 通用 Service 接口

`common` 模块通过接口默认方法提供无状态 CRUD 和树服务能力。业务 Service 直接 `implements ISuperService<E>` 或 `implements ITreeService<E>`，不占用类继承位。

| 接口/实现 | 用途 | 关键能力 |
| --- | --- | --- |
| `ISuperService<E>` | 通用 CRUD 契约和默认实现 | 按 ID 查询、新增、更新、删除、保存、分页 |
| `ITreeService<E>` | 树业务契约和默认实现 | 维护父路径、移动子树、删除后代、内存组树 |

<a id="ai-practice-service-isuperservice-用法"></a>
#### `ISuperService` 用法

```java
package com.example.app.user.service;

import com.example.app.user.domain.UserEntity;
import com.yulinlin.data.common.service.ISuperService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserCrudService implements ISuperService<UserEntity> {

    @Transactional(readOnly = true)
    public UserEntity detail(String id) {
        return findById(id);
    }

    @Transactional
    public int create(UserEntity user) {
        return insertOne(user);
    }

    @Transactional
    public int change(UserEntity user) {
        return updateOne(user);
    }
}
```

Service 接口默认方法不会注册 Spring Bean，也不会自动开启事务。具体实现类仍必须使用 `@Service`，并由业务入口定义事务边界。实现这个接口不等于自动获得事务、缓存或数据源路由。

常用方法语义：

| 方法 | 行为 |
| --- | --- |
| `findById(id)` / `findByIdIn(ids)` | 按实体主键查询 |
| `all()` / `page(PagePo)` | 查询全部或动态分页 |
| `insertOne/list` | 明确新增，会执行实体 `insertBefore()` |
| `updateOne/list` | 明确按主键更新，会执行 `updateBefore()` |
| `deleteById/IdIn` | 明确按主键删除 |
| `save/saveList` | 先查询主键是否存在，再将对象分为 insert/update 两组 |
| `newInstance()` | 通过反射创建实体实例 |

`save()` 不是数据库原生 UPSERT：它会先查后写，有额外往返，且并发时仍要依赖唯一索引处理竞态。业务明确知道是新增还是更新时，直接调用 `insert*` 或 `update*` 性能更好，语义也更清楚。

`page(PagePo)`先通过 `ReflectionUtil.hasField` 校验 `and/or` 与 `orderList` 的 name，必须与实体 Java 实例字段名精确一致（包含继承字段）；非法字段在任何 SQL 执行前抛出 `IllegalArgumentException`。通过后解析业务子类上的 `@JoinWhere` 字段，再应用动态条件、分页和排序，值仍走参数绑定。完整页面写法见[公共业务模型](#ai-practice-models-页面查询对象pagepo--joinwhere)。属性存在校验不等于字段权限，Controller/Service 仍可根据业务进一步限制可筛选、可排序的属性。

<a id="ai-practice-service-itreeservice-用法"></a>
#### `ITreeService` 用法

```java
package com.example.app.menu.service;

import com.example.app.menu.domain.MenuEntity;
import com.yulinlin.data.common.service.ITreeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MenuService implements ITreeService<MenuEntity> {

    @Transactional(readOnly = true)
    public List<MenuEntity> tree(MenuQuery query) {
        return getTree(query);
    }

    @Transactional
    public int saveMenu(MenuEntity menu) {
        return save(menu);
    }

    @Transactional
    public int removeMenu(String id) {
        return deleteById(id);
    }
}
```

`ITreeService` 继承全部通用 CRUD，并增加以下约定：

1. `save()` 会根据 `parentPath` 最后一项推导 `parentId`，空路径表示根节点。
2. `updateOne()` 在父节点变化时重新计算后代节点的 `parentPath`。
3. `deleteByIdIn()` 会同时删除 `parentPath` 匹配的后代节点，这是级联删除，调用前必须确认业务意图。
4. `getTree(query)` 先查询扁平数据，再在内存中组树；实体实现 `ISortValue` 时按 `sortValue` 递归排序。

树移动和级联删除会修改多行，必须在事务中执行。接口会拒绝 `parentPath` 包含自身 ID 的移动，防止节点移入自己的后代形成环。大树的 `getTree()` 会一次性加载数据，后台菜单等小树可直接使用；数万节点的树应改用按层/按父 ID 分页查询。

<a id="ai-practice-service-与-repository-如何选择"></a>
#### 与 Repository 如何选择

- 简单后台 CRUD、树维护，且始终使用默认数据源时，可实现 `ISuperService` 或 `ITreeService`。
- 需要声明式查询、方法级 `@JoinCache`、`@JoinSession` 或希望数据访问边界更清晰时，优先 Repository + 业务 Service。
- 一个业务域选择一个主入口。不要在同一个 Service 中既实现通用接口、又为同一批 CRUD 注入 Repository，造成两套规则和缓存策略。
- 这两个接口默认方法创建的 Wrapper 没有显式 group，依赖全局默认数据源。多数据源业务优先使用可明确声明 group 的 Repository 或 Wrapper。

---

下一步：返回[项目实践主题目录](../practice/README.md)按需选择相关专题。

---

<a id="ai-practice-crud-example"></a>
<!-- source: doc/practice/crud-example.md -->
<a id="ai-practice-crud-example-完整-crud-分层案例"></a>
## 完整 CRUD 分层案例

[文档首页](../README.md) / [项目实践](../practice/README.md)

实体、Repository、DTO、Service 和 Controller 配套使用。

<a id="ai-practice-crud-example-本页导航"></a>
### 本页导航

- [完整业务案例](#ai-practice-crud-example-完整业务案例)
- [1. 完整实体](#ai-practice-crud-example-1-完整实体)
- [2. Repository](#ai-practice-crud-example-2-repository)
- [3. 响应 DTO](#ai-practice-crud-example-3-响应-dto)
- [4. Service](#ai-practice-crud-example-4-service)
- [5. Controller](#ai-practice-crud-example-5-controller)

<a id="ai-practice-crud-example-完整业务案例"></a>
### 完整业务案例

下面用“用户查询、创建、改名和删除”展示推荐分层。案例假设已引入 starter、mysql 和 repository；查询缓存模块仍是可选的。

<a id="ai-practice-crud-example-1-完整实体"></a>
#### 1. 完整实体

```java
package com.example.app.user.domain;

import com.yulinlin.data.common.domain.IdEntity;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinIndex;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinWhere;

@JoinTable(value = "sys_user", autoSchema = true)
@JoinIndex(fields = "username", unique = true)
public class UserEntity extends IdEntity<UserEntity> {
    @JoinField(name = "user_name", textLength = 64, description = "登录用户名")
    @JoinWhere
    private String username;

    @JoinField(description = "状态：1启用，0停用")
    @JoinWhere
    private Integer status;

    public UserEntity() { }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
```

Entity 保持非 final，提供无参构造和标准 getter/setter，以便编解码和代理。上例假设框架拥有该表全部列，因此明确设置 `autoSchema=true`；配套扫描配置如下：

这里的 `username` 并不能按驼峰规则转换成 `user_name`，所以示例中的 `@JoinField(name = "user_name")` 是必要的；如果 Java 属性本身命名为 `userName`，则应省略 `name`。

```yaml
yulinlin:
  repository:
    scan-packages:
      - "com.example.app.**.repository"
  mysql:
    schema-mode: CREATE
    schema-packages:
      - "com.example.app.**.domain"
```

如果生产表由 Flyway、Liquibase 或发布脚本管理，保留 `autoSchema=false` 默认值，不配置 `CREATE` 扫描，并在迁移脚本中创建同等的唯一索引。

<a id="ai-practice-crud-example-2-repository"></a>
#### 2. Repository

```java
package com.example.app.user.repository;

import com.example.app.user.domain.UserEntity;
import com.yulinlin.data.core.anno.JoinCache;
import com.yulinlin.data.core.anno.JoinRepository;
import com.yulinlin.data.repository.dao.BaseRepository;

@JoinRepository
public interface UserRepository extends BaseRepository<UserEntity> {

    @JoinCache
    UserEntity findByUsernameEq(String username);
}
```

`BaseRepository` 已提供按 ID 查询、全量查询、新增、更新和删除。方法级 `@JoinCache` 让缓存意图可见；如果希望接口中全部查询默认缓存，也可标在接口上，但方法级更容易评审。不要在 insert/update/delete 方法上使用 `@JoinCache`。

<a id="ai-practice-crud-example-3-响应-dto"></a>
#### 3. 响应 DTO

```java
package com.example.app.user.api;

import com.example.app.user.domain.UserEntity;

public record UserResponse(String id, String username, Integer status) {
    public static UserResponse from(UserEntity user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getStatus());
    }
}
```

在 Service 内完成 Entity 到 DTO 的转换，可以避免 Controller 触发懒加载，也不会把事务绑定代理暴露给 JSON 序列化层。

<a id="ai-practice-crud-example-4-service"></a>
#### 4. Service

```java
package com.example.app.user.service;

import com.example.app.user.api.UserResponse;
import com.example.app.user.domain.UserEntity;
import com.example.app.user.repository.UserRepository;
import com.yulinlin.data.core.anno.JoinSync;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository repository;

    public UserService(UserRepository repository) {
        this.repository = repository;
    }

    public UserResponse findByUsername(String username) {
        UserEntity user = repository.findByUsernameEq(requireText(username, "username"));
        if (user == null) throw new IllegalArgumentException("user not found");
        return UserResponse.from(user);
    }

    @Transactional
    public String create(String username) {
        UserEntity user = new UserEntity();
        user.setUsername(requireText(username, "username"));
        user.setStatus(1);
        int affected = repository.insert(user);
        if (affected != 1) throw new IllegalStateException("user insert failed");
        return user.getId();
    }

    @Transactional
    @JoinSync
    public void rename(String id, String username) {
        UserEntity user = repository.findByIdEq(requireText(id, "id"));
        if (user == null) throw new IllegalArgumentException("user not found");
        user.setUsername(requireText(username, "username"));
        // 无需手动 update；提交前按主键生成部分更新。
    }

    @Transactional
    public void delete(String id) {
        int affected = repository.deleteByIdEq(requireText(id, "id"));
        if (affected != 1) throw new IllegalArgumentException("user not found");
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
```

创建和删除是显式写入，只需事务。`rename` 依赖 setter 跟踪，因此同时使用 `@Transactional` 和 `@JoinSync`。查询、setter 与提交全部在同一个 Service 调用内完成。

<a id="ai-practice-crud-example-5-controller"></a>
#### 5. Controller

```java
package com.example.app.user.api;

import com.example.app.user.service.UserService;
import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.starter.domain.IdPo;
import com.yulinlin.data.starter.domain.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@ApiCrypto
public class UserController {
    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @PostMapping("/by-username")
    public R<UserResponse> findByUsername(@Valid @RequestBody FindUserRequest request) {
        return R.ok(service.findByUsername(request.username()));
    }

    @PostMapping("/create")
    public R<String> create(@Valid @RequestBody CreateUserRequest request) {
        return R.ok(service.create(request.username()), "创建成功");
    }

    @PostMapping("/rename")
    public R<Void> rename(@Valid @RequestBody RenameUserRequest request) {
        service.rename(request.id(), request.username());
        return R.ok();
    }

    @PostMapping("/delete")
    public R<Void> delete(@RequestBody IdPo request) {
        service.delete(request.getId());
        return R.ok();
    }

    public record FindUserRequest(@NotBlank String username) { }
    public record CreateUserRequest(@NotBlank @Size(max = 64) String username) { }
    public record RenameUserRequest(
            @NotBlank String id,
            @NotBlank @Size(max = 64) String username) { }
}
```

Controller 只处理 POST JSON 协议、校验和 DTO，不直接调用 Wrapper 或持有事务。查询和删除同样定义小型请求 DTO，不把参数拆到 URL。真实项目应将异常统一转换为约定的错误响应，不在每个 Controller 重复 try/catch。

---

下一步：返回[项目实践主题目录](../practice/README.md)按需选择相关专题。

---

<a id="ai-practice-rbac"></a>
<!-- source: doc/practice/rbac.md -->
<a id="ai-practice-rbac-admin-rbac-与-jwt-登录案例"></a>
## Admin RBAC 与 JWT 登录案例

[文档首页](../README.md) / [项目实践](../practice/README.md)

两表角色权限模型、统一 LoginAuthenticator 认证与无状态 JWT 语义。

<a id="ai-practice-rbac-本页导航"></a>
### 本页导航

- [Admin 两表 RBAC 与登录案例](#ai-practice-rbac-admin-两表-rbac-与登录案例)
- [启动方式与完整配置](#ai-practice-rbac-启动方式与完整配置)
- [两表模型与状态枚举](#ai-practice-rbac-两表模型与状态枚举)
- [登录、权限和会话生命周期](#ai-practice-rbac-登录权限和会话生命周期)
- [业务写法与 HTTP 调用](#ai-practice-rbac-业务写法与-http-调用)
- [Service 完整 CRUD 与对外边界](#ai-practice-rbac-service-完整-crud-与对外边界)

<a id="ai-practice-rbac-admin-两表-rbac-与登录案例"></a>
### Admin 两表 RBAC 与登录案例

源码位于 [admin/rbac](../../admin/src/main/java/com/yulinlin/admin/rbac)，请求示例位于 [admin/rbac.http](../../admin/rbac.http)。案例只有 `rbac_user`、`rbac_role` 两张业务表，使用 JDK 25、MySQL 和纯无状态 `security-jwt`，不保存登录记录，未引入 Spring Security。

认证入口是统一的 LoginAuthenticator：AdminAuthenticationService 同时实现 LoginAuthenticator<PasswordLogin> 和 UserStore，认证名为 password；登录响应和 JWT 携带 authType。完整扩展接入见[用户模型与认证器](security.md#ai-security-user)。

<a id="ai-practice-rbac-启动方式与完整配置"></a>
#### 启动方式与完整配置

在 IDEA 中运行 `AdminApplication`。RBAC 组件和 Repository 默认注册，不需要额外激活 `rbac` profile。案例设置位于 [application.yml](../../admin/src/main/resources/application.yml)，数据库连接继续由自己的 `dev` 或 `prod` 环境配置提供。MySQL 数据库本身应提前创建，框架启动扫描负责创建两张表及索引；如果环境配置覆盖了 `schema-packages` 或 Repository 的 `scan-packages`，应确保其扫描范围包含 RBAC 对应包。

启动环境设置 `ADMIN_RBAC_PASSWORD`，长度为 12–128 字符；可选设置 `ADMIN_RBAC_USERNAME`，默认 `admin`。不设置密码时跳过初始账号创建，接口不会变成免登录。初始账号已存在时，重启不会覆盖其密码、状态或角色。

另需设置 `ADMIN_JWT_SECRET`：至少 32 字节安全随机密钥的 Base64 字符串，不是登录密码或 AES 密钥，也不要使用 `${random.value}`。在可信环境生成后保存到环境变量或密钥管理器，不提交到仓库：

```java
byte[] key = new byte[32];
new java.security.SecureRandom().nextBytes(key);
String secret = java.util.Base64.getEncoder().encodeToString(key);
// 将 secret 安全配置为 ADMIN_JWT_SECRET；不要写入生产日志。
```

```yaml
admin:
  rbac:
    bootstrap-username: ${ADMIN_RBAC_USERNAME:admin}
    bootstrap-password: ${ADMIN_RBAC_PASSWORD:}

yulinlin:
  datasource:
    default-group: mysql
  data:
    auto-update: false
  repository:
    scan-packages:
      - com.yulinlin.admin.rbac.repository
  mysql:
    schema-mode: CREATE
    schema-packages:
      - com.yulinlin.admin.rbac.domain
    log-params: false
  security:
    jwt:
      secret: ${ADMIN_JWT_SECRET}
      issuer: yulinlin-admin
      ttl: 2h
    # 不提供 CryptoCodec，也不配置 crypto.devices，框架不接管接口加解密。
    limit:
      enabled: true
```

RBAC 不使用 `@Profile` 条件，登录接口、Service、Repository 和公共鉴权 AOP 随 admin 正常启动。案例默认的 Schema 扫描只包含 RBAC 实体，不会改动 admin 中其他实体的表；环境配置如果扩大扫描范围，以实际配置为准。案例使用全局默认 group；如果业务同时使用多个 group，应按[多数据源](datasources.md#ai-datasources-routing)和 [Schema](datasources.md#ai-datasources-schema) 专题添加明确的 `@JoinSession` 路由和对应扫描。

Admin 默认不提供 CryptoCodec，也不配置设备密钥，框架不接管报文加解密；案例 Controller 的 `@ApiCrypto(false)` 此时不会触发正文处理，可以直接发送普通 JSON。要接入框架加密，按[接口加密](security.md#ai-security-crypto)配置设备密钥（含 `unknown`）和 CBC IV，或提供[自定义 CryptoCodec](security.md#ai-security-crypto-codec)，保持 `crypto.advice-enabled=true`（默认）并启用 `crypto.enabled`，再移除对应 Controller 的 `@ApiCrypto(false)`（或改为 true），即可跟随全局严格加密。无注解接口也参与；保留 false 的接口兼容请求并返回明文。全局 `enabled=false` 仍兼容解密，不是完全关闭；`advice-enabled=false` 才会停用两个 MVC Advice，同时保留 Codec 供手动调用。文件、监控等接口配置排除路径；报文加密不替代 HTTPS。

登录接口每 IP 每分钟最多 10 次，使用现有 `@ApiLimit`。默认按连接地址计数；部署在 Nginx 或网关之后时，把代理地址加入 `yulinlin.security.limit.trusted-proxies`，才会从右往左解析 `X-Forwarded-For` 取得真实客户端 IP，见[自定义 IP 获取](security.md#ai-security-rate-limit-client-ip)。框架的[登录防爆破](security.md#ai-security-login-guard)默认开启：同一账号在同一 IP 失败 5 次、或同一 IP 失败 20 次后锁定 15 分钟，`RbacExceptionHandler` 返回 429 和 `Retry-After`。

<a id="ai-practice-rbac-两表模型与状态枚举"></a>
#### 两表模型与状态枚举

| 实体 | 表 | 存储字段 |
| --- | --- | --- |
| `UserEntity` | `rbac_user` | ID、用户名、密码哈希、昵称、状态、`List<String> roleCodes`、审计时间 |
| `RoleEntity` | `rbac_role` | ID、角色编码、名称、`List<String> permissions`、审计时间 |

两个集合都由 JDBC 集合编码器自动保存为 JSON 文本，业务直接调用 getter/setter，不手动 JSON 转换。用户名和角色编码有唯一索引。权限字典在 `Permission` 枚举中维护，没有权限表和两张关系表。内置 `admin` 角色持有字典中的全部权限，管理接口禁止修改或删除它；其他角色的编码创建后不可变。

`UserStatus implements SuperEnum<String>` 为状态的唯一业务定义：

| Java 枚举 | 数据库与接口编码 | 中文说明 | 可登录 |
| --- | --- | --- | --- |
| `ENABLED` | `enabled` | 正常 | 是 |
| `DISABLED` | `disabled` | 停用 | 否 |
| `LOCKED` | `locked` | 锁定 | 否 |

新建用户显式赋值 `ENABLED`。`@JsonValue`/`@JsonCreator` 与 ORM `IEnum` 编码器分别保证 HTTP 和数据库都使用稳定编码；`locked` 是管理员控制的长期状态；连续登录失败触发的是框架[登录防爆破](security.md#ai-security-login-guard)的临时锁定，不会修改这个字段。用户响应同时给出 `status` 和 `statusLabel`，`/rbac/users/statuses` 可用于前端下拉选项。

用户实体直接表达集合到角色编码的关联：

```java
@JoinField(textType = TextTypeEnum.text, description = "角色编码集合")
private List<String> roleCodes;

@JoinField(exist = false)
@JoinQuery(primary = "code", value = "roleCodes")
private List<RoleEntity> roles;
```

查询用户时，框架汇总 `roleCodes`，通过 `code IN (...)` 批量查角色并分配。`roles` 只负责关联结果，不重复保存到用户表。`AdminUserDetails.from(user)` 将角色编码、权限编码分别合并成不可变 `Set`，只采纳真实存在的角色。角色表中的权限集合示例为 `["user:query", "user:update"]`。

`UserRoleProjection` 是同一用户表的部分投影，仅选择主键、审计时间和角色集合，保持 `autoSchema=false`。删除普通角色时先按 JSON 文本 LIKE 缩小范围，再通过集合 `contains` 确认，使用 setter 移除对应编码，和删除角色在同一事务提交。这样不会因以后重新创建同名角色而自动恢复旧授权；JSON 集合查询没有关系表索引，这种模型适合角色数量较少的后台。

<a id="ai-practice-rbac-登录权限和会话生命周期"></a>
#### 登录、权限和会话生命周期

职责划分如下；只定制业务必须处理的部分，不重复实现 JWT：

| 组件 | 职责 |
| --- | --- |
| `AdminAuthenticationService.authenticate` | 实现 LoginAuthenticator<PasswordLogin>，name 返回 password，requestType 返回 PasswordLogin.class；按 username 校验密码和状态，返回安全用户 DTO |
| `AdminAuthenticationService.load` | 同一 Bean 实现 UserStore；按 userId 查询最新用户及权限，拒绝停用/锁定/已删除用户，不再次校验密码 |
| `AuthController` | 先处理验证码，然后调用 ISecurityManager.login(new PasswordLogin(username, password, deviceType)) |
| `security-jwt` / 公开扩展接口 `JwtTokenCodec` | 提供无状态 Token 登录；需要定制生成与解析时替换 JwtTokenCodec，注销不撤销旧凭证 |
| 框架登录拦截器 / 权限 AOP | Bearer Token 恢复当前用户，请求结束清理；检查登录、角色和权限 |

Controller 中的核心代码（PasswordLogin 从 com.yulinlin.data.security.auth 导入）：

```java
authentication.validateCode(request.code());
String deviceType = request.deviceType() == null ? "web" : request.deviceType();
return R.ok(security.login(new PasswordLogin(request.username(), request.password(), deviceType)), "登录成功");
```

也可调用 `SecurityUtil.login(new PasswordLogin(username, password, deviceType))`，它与注入管理器等价。业务完成外部认证后可用 `UserIdLogin(verifiedUserId, deviceType)`，但不能向客户端开放任意 ID 登录。登录 JSON 示例：

```json
{"username":"admin","password":"你的管理员密码","deviceType":"web"}
```

`deviceType` 可不传，admin 接口默认 `web`；显式传值只接受 1～32 位字母、数字、下划线或短横线。它是登录设备分类，不是凭证，也不自动读取加密的 Device-Type 请求头。

响应为 `R<LoginResult>`，`data` 包含 `token`、`expiresAt`、`user`、`authType`。authType 为成功认证器的 name。默认 JWT 使用 HS256，只承载用户 ID 和必要登录元数据，不保存密码或角色权限。`AdminAuthenticationService.load(userId)` 每次请求查最新用户及关联角色，生成不可变 `AdminUserDetails`，不是持久化完整用户快照。角色权限变化在下一次请求生效，同一请求期间读取同一线程快照。

本案例密码登录的 authType 固定为 `password`，其他服务端代码可通过 `SecurityUtil.getAuthType()` 读取。Admin 不开放 ID 登录接口，也不接受客户端自报 authType。JWT 必须包含有效 deviceType/authType，缺少时按未登录处理。

账号认证和用户加载共用一个业务 Bean，不需要额外注册第二个 UserStore。登录按用户名查询，后续请求始终按 Token 内的稳定用户 ID 查询；修改用户名不会把已签发的 Token 错当成另一个用户名。

前端后续请求携带 `Authorization: Bearer <token>`。JWT 按 `yulinlin.security.jwt.ttl` 到期，查询/刷新资料不续期；同一用户可以持有多个 JWT。注销和请求结束都只清理当前线程，客户端应自行删除 Token；再次提交旧 JWT 仍可通过验证，直到过期或用户不允许访问。签名密钥、issuer 等校验配置不变时，重启无需恢复登录记录，未过期 Token 仍可用。后台线程不继承身份。

admin 不声明 `ISecurityManager` Bean，框架自动提供唯一的 JWT 管理器；没有登录 Store 或按用户撤销 API。需要注销后强制失效、踢人或在线会话管理时，实现自己的 ISecurityManager 和 LoginSessionManager；不能给纯 JWT 加一个 Redis 配置就自动获得有状态能力。选型与扩展见[JWT 与有状态登录](security.md#ai-security-modules-jwt-与有状态登录)和[自定义实现](security.md#ai-security-extension-接入外部安全框架)。

密码使用 JDK `PBKDF2WithHmacSHA256`，每次生成独立 16 字节随机盐、600000 次迭代和 256 位校验值；通过 `MessageDigest.isEqual` 比较。参数参考 [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)。数据库只保存版本、迭代数、盐和哈希组成的字符串，用户 VO、`IUserDetails` 以及日志不包含密码哈希。登录查库不加 `@JoinCache`，SQL 参数日志也默认关闭。

用户名不存在和密码错误统一提示“用户名或密码错误”，抛出 `LoginException` 并由案例异常处理器返回 HTTP 401。业务请求可携带 code，但本例未接入验证码服务，非空 code 会明确拒绝；验证码不传给框架，业务先完成验证码检查，再调用 login(new PasswordLogin(...))。

案例复用 security 公共鉴权 AOP：三个 Controller 类使用 `@ApiLogin`，登录方法通过 `@ApiPublic` 放行，其他方法默认需要登录；管理方法使用 `@ApiPerm("user:update")` 等权限声明。案例不自建 ISecurityManager、随机 Token、用户权限快照缓存或登录拦截器。

Permission 枚举仍是业务权限字典，角色集合和用户详情按原有规则加载；公共注解使用字符串编码，也可使用业务定义的 public static final String 常量，不能在注解参数中调用枚举 getCode()。权限精确匹配，无角色名自动越权或通配符解释。未登录/Token 失效为 HTTP 401，缺少权限为 HTTP 403；完整规则和 AOP 边界见[接口安全专题](security.md#ai-security-authorization-鉴权声明注解)。Service 仍负责业务事务、内置管理员保护和提交后刷新，不把登录检查加到 ISecurityManager 自己的身份加载路径上。

| 操作 | 无状态 JWT 的行为 |
| --- | --- |
| 修改昵称、替换用户角色集合 | 下次请求由 UserStore 加载新资料；提交后 refresh 同一当前用户时也刷新本线程快照，Token 不变 |
| 修改角色权限、删除角色 | 不遍历在线会话，下次请求重新读取关联权限 |
| 停用、锁定或删除用户 | 后续请求被 UserStore 拒绝；JWT 本身没有撤销 |
| 重新启用用户 | 尚未过期、验签有效的旧 JWT 可以继续使用 |
| 重置密码 | 只改密码；已签发 JWT 仍有效，不会自动让所有设备退出 |
| 注销 | 清理当前线程，客户端删除 Token；服务端不记录黑名单 |
| 写事务回滚 | 不更改数据库状态，不执行提交后资料刷新 |

加载用户或权限失败时请求失败，不使用旧权限兜底。手工修改用户状态、角色或权限后，下一次请求会读到新值；经 Service 或直接改库重置密码都不会撤销 JWT。已经进入业务的请求不会被中途强制停止。删除用户后不要复用其 userId，否则旧 JWT 在有效期内可能被新身份接受。多实例使用一致的签名/校验配置和用户数据，不需要共享 Token 登录表；强制失效需求应选择有状态方案，不能将此案例宣称为在线会话管理。

<a id="ai-practice-rbac-业务写法与-http-调用"></a>
#### 业务写法与 HTTP 调用

Controller 全部使用 `@PostMapping`，参数对象集中在 `RbacRequests`，开启 `@Valid`，返回 `R<E>`；Entity、PO、VO 分开。`UserPage extends PagePo` 用 `@JoinWhere` 解析用户名 LIKE 与状态等值条件；`RolePage` 支持角色编码等值、名称 LIKE。页码、每页条数和排序字段在 Service 校验，每页最多 100 条；HTTP 查询不接受继承自 PagePo 的任意 `and/or` 字段条件，避免访问密码等内部字段。

<a id="ai-practice-rbac-service-完整-crud-与对外边界"></a>
#### Service 完整 CRUD 与对外边界

两个业务 Service 直接实现框架的 `ISuperService`：

```java
@Service("rbacRoleService")
@Transactional
@RequiredArgsConstructor
public class RoleService implements ISuperService<RoleEntity> {
    // 通用 CRUD + 角色校验；权限由下一次请求的 UserStore 加载
}

@Service("rbacUserService")
@Transactional
@RequiredArgsConstructor
public class UserService implements ISuperService<UserEntity> {
    // 通用 CRUD + 密码、状态、角色分配等业务增强
}
```

服务端可直接调用 `findById`、`findByIdIn`、`all`、`page(PagePo)`、`insertOne/insertList`、`updateOne/updateList`、`save/saveList`、`deleteById/deleteByIdIn`。必须通过注入的 Spring Service Bean 调用，才能建立事务。案例显式声明默认写方法的转发入口，并在批量写方法统一校验；单条和 save 分支也经过相同规则，不能绕过内置管理员角色保护、用户名/角色编码不可变和提交后资料刷新。服务端直接插入 UserEntity 时，passwordHash 必须先通过 `PasswordHash.encode` 生成，不能保存明文。

HTTP 同样提供完整的列表、详情、分页、单条/批量增删改，但保留请求 DTO 与响应 VO，不直接继承 `RESTfulController` 的实体 `put/puts` 接口。原因是用户密码、角色、状态各有独立权限，直接开放 Entity 更新会绕过这些边界。普通无敏感字段的业务仍可按[完整 CRUD 案例](#ai-practice-crud-example)继承通用 Controller；RBAC 案例通过安全的 DTO 接口展示业务扩展。

批量创建/修改使用 `{"items":[...]}`，批量删除使用 `{"ids":[...]}`，每次 1–100 条；删除 ID 去重，返回实际处理条数。在一个 Service 事务内执行，数据库写入阶段失败会整体回滚；资料刷新回调在提交后执行，不撤销 JWT。批量新增和修改调用 Repository 的批量写入；删除角色先合并全部待删编码，对每个用户的角色集合只修改一次，再批量删除角色，避免同一用户关联多个待删角色时修改互相覆盖。`/users/list` 接收 UserPage，按页返回脱敏列表、最多 100 条，不是无界全表导出。用户普通更新（含批量）只修改昵称，授权、状态和密码仍走对应专用接口。

例如批量创建角色：

```http
POST /rbac/roles/createBatch
Authorization: Bearer <管理员Token>
Content-Type: application/json

{"items":[{"code":"reader","name":"只读人员","permissions":["user:query"]},{"code":"auditor","name":"审核人员","permissions":["user:query","role:query"]}]}
```

成功返回 `R<List<String>>`，data 中的 ID 顺序与 items 一致；批量修改/删除返回 `R<Integer>`，表示处理条数。请求明细与返回处理可参考 [rbac.http](../../admin/rbac.http)。

修改业务由外部 Spring Bean 调用 Service，示例采用：

```java
@Transactional
@JoinSync
public void assignRoles(RbacRequests.AssignRoles request) {
    UserEntity user = requireUser(request.id());
    user.setRoleCodes(validRoles(request.roleCodes()));
    user.setUptTime(DateTime.now());
    TransactionUtil.afterCommit(() -> security.refresh(request.id()));
}
```

必须通过集合 setter 替换；`user.getRoleCodes().add(...)` 不会触发 setter 跟踪。传 `[]` 清空角色或权限集合，不能用 `null` 清空列。`TransactionUtil` 从 `com.yulinlin.data.core.transaction` 导入，只向当前框架事务注册；`@Transactional` 由默认事务适配器接入，最外层实际提交成功、旧框架上下文清理后执行回调，无框架事务直接报错。已替换案例原有的临时 `AfterCommit` 类。Repository 只声明普通查询和 CRUD，不放业务事务、不使用类级缓存覆盖认证查询。提交后的权限刷新通过 `findSnapshotById` 显式 `.autoUpdate(false)` 读取普通快照，不继续使用已经完成的原事务代理。

全部接口前缀为 `/rbac`：

| 路径（全部 POST） | 请求示例或用途 | 所需权限 |
| --- | --- | --- |
| `/auth/login` | `{"username":"admin","password":"你配置的密码","deviceType":"web"}`；deviceType 可省略，code 由业务验证 | 匿名 |
| `/auth/me`、`/auth/refresh`、`/auth/logout` | 当前用户、刷新资料、注销；无需请求体 | 已登录 |
| `/users/page` | `{"pageNumber":1,"pageSize":15,"username":"reader","status":"enabled"}` | `user:query` |
| `/users/list` | 与 `/users/page` 相同条件，只返回当前页的列表 | `user:query` |
| `/users/detail` | `{"id":"用户ID"}` | `user:query` |
| `/users/statuses` | 状态字典；无需请求体 | `user:query` |
| `/users/create` | `{"username":"reader01","password":"Example-Password-2026","nickname":"只读示例","roleCodes":["reader"]}` | `user:create` |
| `/users/createBatch` | items 数组内放置 `/users/create` 请求对象，返回用户 ID 列表 | `user:create` |
| `/users/update` | `{"id":"用户ID","nickname":"新昵称"}` | `user:update` |
| `/users/updateBatch` | `{"items":[{"id":"用户ID","nickname":"新昵称"}]}` | `user:update` |
| `/users/status` | `{"id":"用户ID","status":"disabled"}` | `user:update` |
| `/users/roles` | `{"id":"用户ID","roleCodes":["reader"]}` | `user:assign` |
| `/users/password` | `{"id":"用户ID","password":"Another-Password-2026"}` | `user:password` |
| `/users/delete` | `{"id":"用户ID"}` | `user:delete` |
| `/users/deleteBatch` | `{"ids":["用户ID1","用户ID2"]}`；不能删除当前登录账号 | `user:delete` |
| `/roles/list`、`/roles/permissions` | 角色列表、可分配权限字典；无需请求体 | `role:query` |
| `/roles/page` | `{"pageNumber":1,"pageSize":15,"name":"只读"}`，可选 code、orderList | `role:query` |
| `/roles/detail` | `{"id":"角色ID"}` | `role:query` |
| `/roles/create` | `{"code":"reader","name":"只读人员","permissions":["user:query"]}` | `role:create` |
| `/roles/createBatch` | items 数组内放置 `/roles/create` 请求对象，返回角色 ID 列表 | `role:create` |
| `/roles/update` | `{"id":"角色ID","name":"新名称","permissions":["user:query","role:query"]}` | `role:update` |
| `/roles/updateBatch` | items 数组内放置 `/roles/update` 请求对象 | `role:update` |
| `/roles/delete` | `{"id":"角色ID"}` | `role:delete` |
| `/roles/deleteBatch` | `{"ids":["角色ID1","角色ID2"]}`；同样禁止删除 admin | `role:delete` |

推荐按 [rbac.http](../../admin/rbac.http) 顺序执行：管理员登录 → 创建只读角色 → 创建用户 → 用户登录 → 验证 403 → 修改角色权限 → 用原 Token 验证新增权限 → 停用账号 → 验证原 Token 返回 401。请求文件有演示密码和占位管理员密码，使用前替换；重复创建同名用户或角色会被唯一约束拒绝。

---

下一步：返回[项目实践主题目录](../practice/README.md)按需选择相关专题。
