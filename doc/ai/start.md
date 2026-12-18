# yulinlin-data AI 指南：快速开始

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「快速开始」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [技术选型与开发成本对比](#ai-start-comparison)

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

<a id="ai-start-comparison"></a>
<!-- source: doc/start/comparison.md -->
<a id="ai-start-comparison-技术选型与开发成本对比"></a>
## 技术选型与开发成本对比

[文档首页](../README.md) / [快速开始](../start/README.md)

以下为已有项目能力对比，评分不是运行性能或通用排名；并非本次重新验证外部产品。

<a id="ai-start-comparison-开发一个完整系统的成本对比"></a>
### 开发一个完整系统的成本对比

本节比较的不是“最终能不能写出来”，而是交付同一项能力时，业务开发者还需要引入什么、学习什么、编写什么，以及以后维护什么。能够手写 SQL 或再接入一个框架，不等于当前框架已经低成本支持该能力。

能力按以下口径分类：

| 类型 | 判断标准 | 开发成本 |
| --- | --- | --- |
| 内置能力 | 不增加依赖，直接使用现有实体和 API | 最低 |
| 简单扩展 | 按需增加模块和配置，继续使用原实体、Wrapper、Repository 和 Session 模型 | 低 |
| 复杂扩展 | 增加依赖后还要学习新的注解、查询 API、DSL 和生命周期 | 中高 |
| 自行实现 | 手写 SQL、适配器、缓存规则、队列或其他基础设施 | 高 |

下面以一个需要 MySQL、PostgreSQL/Elasticsearch 全文检索、H2/SQLite 本地数据、查询缓存、高频延迟写入和播放热度聚合的视频网站为例。视频文件和播放流量应走对象存储/CDN，不属于 ORM 对比范围。

<a id="ai-start-comparison-功能交付成本"></a>
#### 功能交付成本

| 需要交付的能力 | MyBatis-Plus | Spring Data JPA / Hibernate | yulinlin-data |
| --- | --- | --- | --- |
| 用户、会员、订单 CRUD | 低：实体、Mapper、Service | 低：实体、Repository | 低：实体可直接使用 Model/Service，Repository 可选 |
| 页面动态查询与分页 | 中：查询对象转 Wrapper；分页插件处理 Count | 中：派生方法、Specification/Criteria 与 Pageable | 低：`PagePo + @JoinWhere`，统一分页与 Count |
| 参数化自定义 SQL | 低：Mapper/XML | 中：JPQL/Native Query | 低：`QueryRequest`、`ExecuteRequest` |
| 一对一、一对多关联 | 中高：ResultMap、Join SQL 或业务组装 | 低：实体关系是核心能力 | 低：`@JoinQuery` |
| 懒加载 | 中高：MyBatis 底层可配置，但需 ResultMap、嵌套 Select 和 Session 行为 | 低：内置 Lazy 代理，但要理解持久化上下文和 N+1 | 低：`@JoinQuery + @JoinLazy`，在路由事务内首次访问 getter 时加载 |
| 列表关联批量预加载 | 高：自行收集 ID、查询并分配 | 中：EntityGraph、Batch Fetch、Join Fetch | 低：主键关联可自动按 IN 分批预加载；复杂条件仍可能 N+1 |
| 实体修改自动写回 | 高：显式调用 UPDATE | 低：托管实体默认 dirty checking/flush | 低：默认普通对象，按需使用 `.autoUpdate()` 或 `@JoinSync` 跟踪 setter |
| MySQL、PostgreSQL、H2 访问 | 低：都可通过 JDBC 使用 | 低：使用对应 Dialect | 低：按模块接入，业务 API 不变 |
| SQLite 本地数据库 | 中高：需处理 DDL、WAL 与单写限制 | 中高：需额外 Dialect 与并发约束 | 低：模块处理文件、WAL、Schema 与单写退化 |
| 运行时切换数据源 | 中高：动态数据源扩展或多个 SqlSessionFactory | 高：多个 persistence unit/EntityManagerFactory | 低：group、默认组和 `@JoinSession` |
| PostgreSQL 全文索引、中文匹配和高亮 | 高：学习 `tsvector`、GIN、`ts_headline` 并编写 DDL/Mapper SQL | 高：Native Query；JPA 本身不提供全文 API | 低：配置 pg_jieba，字段声明 `fullText`，继续使用 `match()`/`highlight()` |
| Elasticsearch 查询、Mapping 和高亮 | 高：另接 ES Client/框架，维护 Document、DSL 和结果解析 | 中高：需引入 Hibernate Search 或 Spring Data ES，并学习新注解与 Search DSL | 低：引入 ES 模块，继续使用相同实体、Wrapper、`match()` 和 `highlight()` |
| 高级 ES 同义词、建议、向量与语义搜索 | 高：ES 专项开发 | 中：Hibernate Search/ES 专项配置 | 中高：当前公共 Wrapper 未完整覆盖，必要时使用原生 ES 能力 |
| 查询缓存接入 | 中：配置 MyBatis 二级缓存或 Spring Cache/Provider | 中：配置二级/查询缓存 Provider | 低：按需引入 Caffeine、Ehcache 或 Redis 模块，业务 API 不变 |
| 多种缓存同时使用 | 中：配置 CacheManager 及选择规则 | 中：ORM Provider 与业务 CacheManager 分别配置 | 低：缓存模块共存，配置 default；ORM 统一默认，客户端可按名称选择 |
| 更新后的缓存失效 | 低但粗：默认让当前 Mapper namespace 缓存空间全部失效 | 中：实体缓存和查询缓存规则不同 | 低：单字段等值结构按条件值失效；出现多种或复杂结构后升级为表 namespace 整体失效 |
| 多数据源、列表与 Count 缓存隔离 | 中高：业务缓存需自行设计 Key 和失效关系 | 中高：需区分 persistence unit、Region 与查询缓存 | 低：数据源、实体、SQL、参数和请求类型统一进入缓存元数据 |
| 跨请求延迟批量写入 | 高：需自行开发队列、定时任务、分组、满量刷新和失败处理 | 高：事务 Flush 不是跨请求队列，仍需自行开发 | 低：`.queue()` 固化 INode，按 Session/类型/实体分组，按时间或 `flush-size` 刷新 |
| 自动计数聚合（例如多次 `+1` 合成 `+N`） | 高：业务自行维护计数器、调度、失败恢复和批量 SQL | 高：事务 Flush 不跨请求，仍需业务实现聚合任务 | 低：`EntityCounter` 支持按主键聚合更新、按非数字维度聚合插入，按时间或阈值刷新 |
| 自动建表、索引与结构校验 | 高：通常维护 DDL 或接入迁移工具 | 低到中：Hibernate Schema 能力 | 低：Schema 扫描、`@JoinIndex` 和 CREATE/VALIDATE 安全子集 |
| 慢操作聚合和查看页面 | 中高：另接监控组件 | 中高：另接 Statistics/Micrometer 与页面 | 低：引入 `monitor`，使用内置只读页面 |
| 框架内跨数据源轻量增量同步 | 高：需自行监听变化、适配目标写入和异步队列，或接入同步工具 | 中高：关系库到 ES 可接 Hibernate Search；通用跨库同步仍需另做 | 低：引入 `data-sync`，配置 source/target/entities，提交后重放框架写请求；有界内存队列、失败暂停 |
| MySQL/PostgreSQL 人工全量补同步与续传 | 高：自行分页、目标写入、保存进度和恢复 | 高：通用关系库间补同步仍需自行实现；索引重建不等于跨库迁移 | 低：`sync(source,target,class)` 自动读取主键进度，`restart(...)` 从头覆盖；业务停写，内部暂停相关增量消费 |
| 崩溃可恢复的可靠同步（含关系库到 ES） | 高：另接 CDC，或实现事务 Outbox、消费与重试 | 中高：ORM 实体到 ES 可接 Hibernate Search outbox-polling，仍需额外依赖、配置和运维 | 高：当前轻量队列不保证可靠交付，仍需 CDC 或事务 Outbox 等额外机制；不是已经内置的能力 |
| 多节点共享缓存 | 需 Redis/广播等外部能力 | 需 Redis/广播等外部能力 | 内置 `cache-redis`；关闭其 Caffeine L1 后所有节点直接读取 Redis |

JPA 的关联、懒加载和脏检查是内置能力，应当获得明显加分；但 Hibernate Search 不是 JPA 查询语法的延续。接入后仍需学习 `@Indexed`、`@FullTextField`、`SearchSession`、Predicate/Projection/Highlight DSL、Analyzer 和索引生命周期，因此属于复杂扩展，而不是“引入即用”的简单扩展。yulinlin-data 的数据库、搜索和缓存也是按需模块，但模块继续复用原实体和查询 API，所以按简单扩展计算。

同步成本要区分“已有功能”和“可靠性保障”：`data-sync` 已提供跨 group 的轻量增量入口，目标使用自身解析器，因此不应再把所有同步都写成必须自行实现 Outbox/MQ。ES 作为增量目标时仍受其节点解析、字段映射和写入语义限制，不能据此宣称所有 SQL 条件均已兼容；当前人工全量只支持 MySQL/PostgreSQL，不包含 ES。以上同步实现尚未完成真实服务端组合验证。若要求源提交与事件持久化原子完成、崩溃恢复、可靠重试，则属于另外一档成本；Hibernate Search 的 [outbox-polling](https://docs.jboss.org/hibernate/stable/search/reference/en-US/html_single/#coordination-outbox-polling) 是这类 ORM 索引同步扩展，不能与普通提交后异步通知混为一谈。

<a id="ai-start-comparison-开发效率参考分"></a>
#### 开发效率参考分

分数只表示完成上述系统所需的业务开发与集成工作量；不表示运行性能、社区规模或任何框架“做不到”。分数越高，代表新增能力时需要学习的新模型、胶水代码和长期维护规则越少。

| 开发效率维度 | 权重 | MyBatis-Plus + 自行扩展 | JPA/Hibernate + Hibernate Search | yulinlin-data |
| --- | ---: | ---: | ---: | ---: |
| 多数据源统一访问 | 25 | 8 | 11 | 25 |
| 全文索引、搜索和高亮 | 18 | 4 | 8 | 16 |
| 查询缓存与失效管理 | 17 | 6 | 8 | 16 |
| 关联、懒加载和自动更新 | 15 | 5 | 14 | 13 |
| CRUD、动态查询和分页 | 10 | 9 | 9 | 10 |
| 跨请求延迟写入与计数聚合 | 8 | 2 | 2 | 8 |
| 建表、索引和 Mapping | 4 | 1 | 4 | 4 |
| 日志和慢操作监控 | 3 | 1 | 1 | 3 |
| **开发效率总分** | **100** | **36** | **57** | **95** |

这个分数针对“多数据库 + 搜索 + 缓存 + 延迟写入”的复杂新系统。若只是单 MySQL CRUD，MyBatis-Plus 和 JPA 的开发效率会明显提高；若项目以复杂领域对象图为核心，JPA 的关系与实体生命周期模型更完整；若项目要逐条控制历史 SQL，MyBatis-Plus 更直接。

从快速交付上述视频网站的角度，推荐先用 MySQL 承载用户、会员、订单和支付，用 PostgreSQL + pg_jieba 承载视频内容与常用全文检索，用 Caffeine 做单机查询加速；确实需要模糊纠错、搜索建议、复杂评分、水平扩展、向量或语义检索时，再引入 Elasticsearch。yulinlin-data 能保持 `match()`、`highlight()` 等业务调用不变，并已提供 `data-sync` 轻量增量同步和 MySQL/PostgreSQL 人工全量续传；只有要求崩溃可恢复等可靠交付保障时，才需要进一步接入 CDC 或事务 Outbox 等机制。不要把“有轻量同步”表述成“已有可靠数据库复制”。

能力边界必须明确：yulinlin-data 的跨库提交是本地事务协调，不是 XA/2PC；自动 Schema 默认不改列类型，MySQL/PostgreSQL/H2 可在人工确认并备份后显式开启 `alter-column-type`，不负责字段改名、删列和跨列数据搬迁；自动更新要求有效路由事务，回滚不会恢复 Java 对象的内存值；原始 SQL 不会自动翻译为其他方言；本地缓存不自动解决多应用节点一致性。

对比参考了 [MyBatis-Plus 官方文档](https://baomidou.com/)、[Spring Data JPA 文档](https://docs.spring.io/spring-data/jpa/reference/)、[Hibernate ORM User Guide](https://docs.jboss.org/hibernate/orm/current/userguide/html_single/Hibernate_User_Guide.html)、[Hibernate Search Reference](https://docs.jboss.org/hibernate/stable/search/reference/en-US/html_single/)、[PostgreSQL 全文检索文档](https://www.postgresql.org/docs/current/textsearch.html)和 [Elasticsearch Query DSL](https://www.elastic.co/guide/en/elasticsearch/reference/current/query-dsl.html)；yulinlin-data 一列以本仓库当前实现和后续专题为准。
