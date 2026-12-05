# yulinlin-data AI 使用指南

---

> 自动生成；正文来源为 topics.json 中 ai=true 的小专题。不要手工编辑本文件。

---

适用 JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上，暂不支持 Boot 4）、制品 3.0。用于无法读取仓库时的单附件接入；有仓库访问能力时先读 llms.txt，按任务读取小专题即可。内部架构、监控与完整性能报告按需另提供。

---

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

---

## 主题导航

- **快速开始**：[模块选择与版本](#ai-start-modules) · [技术选型与开发成本对比](#ai-start-comparison)
- **数据源**：[MySQL 接入](#ai-datasources-mysql) · [SQLite 接入](#ai-datasources-sqlite) · [自动建表、列类型与索引](#ai-datasources-schema) · [H2 接入](#ai-datasources-h2) · [本地数据库选型](#ai-datasources-local-choice) · [PostgreSQL 接入](#ai-datasources-postgresql) · [Elasticsearch 接入](#ai-datasources-elasticsearch) · [多数据源与默认组](#ai-datasources-routing) · [数据源配置速查](#ai-datasources-config)
- **ORM 开发**：[实体映射与最小模型](#ai-orm-entity) · [插入、更新与删除](#ai-orm-crud) · [查询条件、分页与结果](#ai-orm-query) · [全文检索与高亮](#ai-orm-search) · [SQL JOIN](#ai-orm-join) · [自定义 SQL](#ai-orm-raw-sql) · [统计分析](#ai-orm-analytics) · [请求与结果过滤器](#ai-orm-filters) · [Repository 接口](#ai-orm-repository)
- **关联与事务**：[事务与提交后回调](#ai-relations-transactions) · [关联查询](#ai-relations-query) · [懒加载与批量预加载](#ai-relations-lazy) · [代理自动更新](#ai-relations-auto-update)
- **批量与同步**：[增量同步](#ai-write-sync-incremental) · [人工全量同步与续传](#ai-write-sync-full) · [批量与多连接写入](#ai-write-sync-batch) · [EntityCounter 聚合插入与更新](#ai-write-sync-counter) · [延迟写队列](#ai-write-sync-queue)
- **缓存**：[缓存选择与公共配置](#ai-cache-config) · [Caffeine 内存缓存](#ai-cache-caffeine) · [Ehcache 持久化缓存](#ai-cache-ehcache) · [Redis 与可选本地缓存](#ai-cache-redis) · [缓存序列化](#ai-cache-serialization) · [ORM 查询缓存](#ai-cache-query) · [CacheClient 业务缓存](#ai-cache-client) · [缓存 Key、失效与一致性](#ai-cache-invalidation)
- **接口安全**：[安全模块选型](#ai-security-modules) · [原生配置与统一策略](#ai-security-native-config) · [接口加密与前端对接](#ai-security-crypto) · [自定义接口加解密](#ai-security-crypto-codec) · [限流与 IP 黑名单](#ai-security-rate-limit) · [行为风控与异步存储](#ai-security-risk) · [用户模型与安全管理器](#ai-security-user) · [登录防爆破](#ai-security-login-guard) · [无状态 JWT 登录](#ai-security-jwt) · [自定义 Token 生成与解析](#ai-security-token-codec) · [自定义安全实现与拦截器](#ai-security-extension) · [有状态 Sa-Token 登录](#ai-security-sa-token) · [登录上下文生命周期](#ai-security-context) · [登录、角色与权限注解](#ai-security-authorization)
- **MCP 接入**：[MCP 快速接入](#ai-mcp-integration) · [MCP 业务工具](#ai-mcp-tools) · [MCP 令牌管理](#ai-mcp-tokens) · [MCP AI 运维](#ai-mcp-ops) · [MCP 数据工具](#ai-mcp-data) · [MCP 配置与系统工具](#ai-mcp-configuration) · [MCP 扩展点](#ai-mcp-extension)
- **常用工具**：[lang 定位与类型目录](#ai-tools-catalog) · [HTTP 请求、上传与下载](#ai-tools-http) · [HTTP 执行器规范与替换](#ai-tools-http-executor) · [反射复制与深克隆](#ai-tools-reflection) · [JSON 转换](#ai-tools-json) · [日期、数字与字符串工具](#ai-tools-value) · [轻量缓存与资源池](#ai-tools-local-cache) · [线程、调度与事件](#ai-tools-concurrency) · [Lambda、泛型与包扫描](#ai-tools-types) · [序列化、元组与扩展 SPI](#ai-tools-serialization)
- **项目实践**：[项目开发规范](#ai-practice-conventions) · [公共实体与页面参数](#ai-practice-models) · [通用 Service 与树服务](#ai-practice-service) · [完整 CRUD 分层案例](#ai-practice-crud-example) · [Admin RBAC 与 JWT 登录案例](#ai-practice-rbac)

---

<a id="ai-start-modules"></a>
<!-- source: doc/start/modules.md -->
<a id="ai-start-modules-模块选择与版本"></a>
## 模块选择与版本

[文档首页](README.md) / [快速开始](start/README.md)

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
| Elasticsearch 检索 | starter + elasticsearch；没有事务，在 ORM 事务内直接执行，见 [Elasticsearch](#ai-datasources-elasticsearch) |
| HTTP 工具 | core，starter 已传递引入 |
| 反射、深克隆、JSON | lang |
| JSON 接口请求/响应加密、限流、权限协议 | security；Web 能力需要 Spring MVC，独立于 ORM 数据库模块 |
| 用户登录与请求身份恢复 | security-jwt（无状态）或 security-sa-token（有状态）二选一，自动依赖 security；业务提供 UserStore，见[安全选型与扩展](#ai-security-modules-jwt-与-sa-token-如何选择) |
| 慢数据库操作与内置管理页面 | monitor；依赖公共 JDBC 执行入口和 Spring MVC |
| 外部 AI 调用业务工具（`@McpTool`）、令牌管理 | mcp；复用 security 和 starter，默认关闭，本身不带工具，见 [MCP 接入](#ai-mcp-integration) |
| 外部 AI 运维服务器（命令、sh 脚本、进程、服务器信息） | mcp + mcp-ops；引入后仍需打开 `yulinlin.mcp.command.enabled` 等开关，见 [AI 运维](#ai-mcp-ops) |
| 外部 AI 读取项目数据（JDBC / ES）、修改数据 | mcp + mcp-data；配置 `yulinlin.mcp.data.read`，见 [数据工具](#ai-mcp-data) |
| 外部 AI 在服务端做 JavaScript 数据分析 | 再加 mcp-script（依赖 mcp-data，带 GraalJS），见 [数据工具](#ai-mcp-data-dataanalyzemcp-script) |
| 增量同步 / MySQL、PostgreSQL 全量续传 | data-sync + 源/目标数据库模块；默认关闭，依赖公共 jdbc，不自带数据库驱动和 Web 页面 |
| 缓存公共协议与 `CacheClient` | cache-core；由 core 和具体缓存 Provider 传递引入，业务通常不需要单独声明 |
| 可选查询缓存 | cache-caffeine、cache-ehcache、cache-redis 可共存；单实现自动选择，多个实现用 yulinlin.cache.default 指定 ORM 默认缓存，客户端可指定名称 |
| 实体基类、Model Wrapper、树和 ID | common |
| 示例或基准 | admin，不作为业务依赖 |

框架不提供 MongoDB 模块（已移除）；文档型数据建议使用 PostgreSQL 的 jsonb 整字段存储，见 [PostgreSQL JSON 整字段存储](#ai-datasources-postgresql-json-整字段存储)。

依赖应来自团队制品仓库或同一份源码的发布产物，不假设已发布 Maven Central。同组模块保持相同版本和构建来源。Lombok 示例需要业务项目提供 Lombok 与注解处理；不使用它时手写 getter/setter。

core 同时包含 ORM 自动配置，不是独立的纯 HTTP starter。只使用公共 JDBC Session 时，数据库模块不强制依赖 common/starter。

---

下一步：返回[快速开始主题目录](start/README.md)按需选择相关专题。

---

<a id="ai-start-comparison"></a>
<!-- source: doc/start/comparison.md -->
<a id="ai-start-comparison-技术选型与开发成本对比"></a>
## 技术选型与开发成本对比

[文档首页](README.md) / [快速开始](start/README.md)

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

---

<a id="ai-datasources-mysql"></a>
<!-- source: doc/datasources/mysql.md -->
<a id="ai-datasources-mysql-mysql-接入"></a>
## MySQL 接入

[文档首页](README.md) / [数据源](datasources/README.md)

配置 MySQL 数据源和默认会话。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](operations/sql-log.md)。

<a id="ai-datasources-mysql-本页导航"></a>
### 本页导航

- [MySQL 接入](#ai-datasources-mysql-mysql-接入-1)
- [日期时间编码](#ai-datasources-mysql-日期时间编码)
- [索引选择与 useIndex](#ai-datasources-mysql-索引选择与-useindex)

<a id="ai-datasources-mysql-mysql-接入-1"></a>
### MySQL 接入

加入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>starter</artifactId>
    <version>3.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>mysql</artifactId>
    <version>3.0</version>
</dependency>
```

配置自己的数据库账号。下面的地址和环境变量是示例，不应直接用于生产：

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/demo?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    driver-class-name: com.mysql.cj.jdbc.Driver

yulinlin:
  mysql:
    log: true
    log-params: false
    log-sql-pretty: true # 默认开启日志 SQL 美化，实际执行 SQL 不变
    max-param-length: 256
    slow-sql-threshold: 1s
    map-underscore-to-camel-case: true
    parallel-connections: 4
    execute-batch-size: 256
    schema-mode: CREATE
    schema-lock-wait-timeout: 10 # 秒，启动 DDL 等待表元数据锁的上限，默认 10
    schema-packages:
      - demo.domain
```

正常 Boot 自动配置链下无需框架启用注解。mysql 模块创建 `mysqlSessionFactory` 和 `mysqlSession`，默认 group 为 `mysql`。为兼容已有生产项目，`schema-mode` 默认 `NONE`；不需要框架管理结构时删除整个 `yulinlin.mysql` 段并由迁移脚本准备表。设为 `CREATE` 后，启动时递归扫描 `schema-packages`，创建缺失的表、普通列和声明索引，并校验已有结构；`VALIDATE` 只校验，缺失直接阻止启动。完整实体与 CRUD 见 [ORM 开发](orm/README.md)。

同一张表缺失的多列合并为一条 `ALTER TABLE ... ADD COLUMN a, ADD COLUMN b`，不能 INSTANT 加列时也只重建一次表。DDL 需要该表的独占元数据锁；其他会话有未结束事务、长查询或旧实例仍在使用该表时，启动最多等待 `schema-lock-wait-timeout` 秒（默认 10），超时则以“等待表元数据锁超时”中止启动，不再按 MySQL 默认值长时间挂起并阻塞后续访问该表的查询。用 `SHOW PROCESSLIST` 找到持有该表的会话并结束后重启。该设置只作用于结构初始化连接，结束后恢复原值。

<a id="ai-datasources-mysql-日期时间编码"></a>
### 日期时间编码

MySQL 模块将 `java.util.Date`、框架 `com.yulinlin.data.lang.util.DateTime` 和 `java.time.LocalDateTime` 统一编码为 **LocalDateTime**，由 JDBC `setObject` 绑定，使用 DATETIME 的本地日期时间语义。实体字段和查询条件参数使用相同规则，无需新增配置。

| Java 类型 | 编码规则 |
| --- | --- |
| `Date` | 按 JVM 默认时区提取年月日时分秒，保留毫秒 |
| 框架 `DateTime` | 直接取内部 LocalDateTime，保留小数秒 |
| `LocalDateTime` | 原值传递 |
| `LocalDate` | 原值传递，直接绑定 DATE |
| `LocalTime` | 原值传递，直接绑定 TIME；编码器保留小数秒 |

例如应用 JVM 使用 `Asia/Shanghai`，同一个本地时间的两种表示：

```java
import com.yulinlin.data.lang.util.DateTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

LocalDateTime local = LocalDateTime.of(2026, 10, 23, 21, 12, 38, 123_000_000);
Date payTime = Date.from(local.atZone(ZoneId.systemDefault()).toInstant());
DateTime crtTime = DateTime.date(local);
// 将 payTime / crtTime 赋给实体字段，或作为 Wrapper 条件值。
// 两者都会编码为 LocalDateTime：2026-10-23T21:12:38.123。
```

即使 JDBC URL 使用 `serverTimezone=GMT`，这两种值也按相同的本地日期时间数字传入驱动。编码器输出的是有类型的时间值，不格式化为字符串；日志中的 `T` 是 LocalDateTime 的显示形式。DATETIME 列的小数秒精度决定最终存储精度，例如保留上述毫秒需使用 `DATETIME(3)` 或更高精度，见 [MySQL 小数秒精度](https://dev.mysql.com/doc/refman/8.4/en/fractional-seconds.html)。

读取 DATETIME 到 Date 时，仍按 JVM 默认时区将本地数字还原为时间点；应用各实例应使用一致的 JVM 时区。这里“保持数字不变”针对 DATETIME，手工建立的 TIMESTAMP 列仍受数据库会话时区规则影响，见 [MySQL 时间语义](https://dev.mysql.com/doc/connector-j/en/connector-j-time-instants.html)。历史已写入的偏移数据不会自动修正。

回归测试见 [MysqlDateCoderTest](../mysql/src/test/java/com/yulinlin/jdbc/mysql/coder/MysqlDateCoderTest.java)：覆盖不同 JVM 时区、Date/DateTime 一致性、字段与条件参数，以及 GMT/UTC/东京连接时区下驱动的文本和二进制编码。测试使用真实 Connector/J 编码器，无需连接业务数据库；完整注册和解码规则见 [JDBC 编解码](internal/jdbc.md#编解码)。

纯日期和纯时间与 H2、PG 统一采用 JDBC 4.2 的 `LocalDate` / `LocalTime`，字段和查询条件都不会先转成 `java.sql.Date` / `java.sql.Time`。例如 `LocalTime.parse("13:14:15.123456")` 可向 `TIME(6)` 列传递完整微秒；普通 `TIME` 默认不保留小数秒。编码器保留 Java 值中的纳秒，MySQL 驱动和列最多处理六位小数秒，最终舍入由驱动配置和列精度决定；若显式设置 `sendFractionalSeconds=false`，驱动仍会去掉小数秒。框架不覆盖这些原生选项，不自动修改列精度或修复历史丢失的数据。

`LocalTime` 表示一天中的时间，不用于映射 MySQL TIME 的负数或超过 24 小时的时长。原有整秒值、NULL 和旧 `java.sql.Date` / `Time` 解码继续兼容；自定义扩展若强制将编码值转成这两个旧 JDBC 类型，需要改为接受 `LocalDate` / `LocalTime`。[纯日期与时间测试](../mysql/src/test/java/com/yulinlin/jdbc/mysql/coder/MysqlLocalTemporalCoderTest.java) 覆盖字段、条件、旧值读取、闰日及驱动文本/二进制编码。

<a id="ai-datasources-mysql-索引选择与-useindex"></a>
### 索引选择与 useIndex

查看自动选择的执行计划可调用 `query.explain()`；查看分页总数的计划使用 `query.explainCount()`。两者返回数据库原生计划行，只执行普通 EXPLAIN，不启用 ANALYZE，详见[查看执行计划](#ai-orm-query-查看执行计划)。

MySQL 模块由数据库优化器自动选择索引。统一查询 API 的 `.useIndex("idx_name")` **只对 H2 生效**；MySQL 接受合法提示并忽略，不生成 `USE INDEX` 或 `FORCE INDEX`，不因调用此方法或提示中的索引不存在而报错。这是框架的兼容策略。

普通查询、分组、分页及派生 count 均遵循这一规则，生成的 SQL 和绑定参数与未指定提示时一致。业务仍需建立合适的索引；`@JoinIndex` 的声明、创建与校验规则不变。非法参数和真实数据库错误仍按原规则处理；完整用法、请求复制及缓存行为见 [H2 索引提示](#ai-datasources-h2-单次查询索引提示)。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-sqlite"></a>
<!-- source: doc/datasources/sqlite.md -->
<a id="ai-datasources-sqlite-sqlite-接入"></a>
## SQLite 接入

[文档首页](README.md) / [数据源](datasources/README.md)

单文件本地数据库、WAL 和单写约束。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](operations/sql-log.md)。

<a id="ai-datasources-sqlite-本页导航"></a>
### 本页导航

- [SQLite 接入](#ai-datasources-sqlite-sqlite-接入-1)

<a id="ai-datasources-sqlite-sqlite-接入-1"></a>
### SQLite 接入

仅加入 starter + sqlite，无需数据库服务器、账号或密码：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>starter</artifactId>
    <version>3.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>sqlite</artifactId>
    <version>3.0</version>
</dependency>
```

引入模块即启用，不提供额外的模块级开关。未配置时使用进程工作目录下的 `data/local.db`，默认 group 为 `sqlite`。可按需覆盖：

```yaml
yulinlin:
  sqlite:
    file: data/app.db
    group: sqlite
    log: true
    map-underscore-to-camel-case: true
    execute-batch-size: 256
    busy-timeout: 5000
    synchronous: NORMAL
    schema-mode: CREATE
    schema-packages:
      - demo.domain
```

启动时创建父目录与文件，启用 WAL、外键约束和单连接池。SQLite 的 `schema-mode` 默认 `CREATE`：递归扫描 `schema-packages` 并创建缺失结构；`VALIDATE` 只校验；`NONE` 完全跳过扫描。file 仅接受本地路径，不接受 JDBC URL、内存数据库或 file URI；空路径会报错。文件应放在可写的本地持久化目录，而不是 classpath 或网络共享盘。

日期时间沿用 SQLite 的固定 TEXT 适配：Date / DateTime / LocalDateTime 编码为 `yyyy-MM-dd HH:mm:ss`，LocalDate 为 `yyyy-MM-dd`，LocalTime 为 `HH:mm:ss`。Date 按 JVM 默认时区提取本地数字；原生参数绑定的兜底也使用相同格式。该模块保留秒级精度与历史存储格式，不随 MySQL/H2/PG 的原生 Java 时间参数统一而改变；类型契约见 [JDBC 编解码](internal/jdbc.md#编解码)。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-schema"></a>
<!-- source: doc/datasources/schema.md -->
<a id="ai-datasources-schema-自动建表列类型与索引"></a>
## 自动建表、列类型与索引

[文档首页](README.md) / [数据源](datasources/README.md)

显式声明结构拥有者，再配置扫描；CRUD 不触发建表。

<a id="ai-datasources-schema-本页导航"></a>
### 本页导航

- [启动扫描与表结构拥有者](#ai-datasources-schema-启动扫描与表结构拥有者)
- [文本列、长度与说明](#ai-datasources-schema-文本列长度与说明)
- [显式允许修改列类型](#ai-datasources-schema-显式允许修改列类型)
- [表结构错误排查](#ai-datasources-schema-表结构错误排查)
- [预览建表 SQL](#ai-datasources-schema-预览建表-sql)
- [Schema 边界](#ai-datasources-schema-schema-边界)
- [MySQL/PostgreSQL/H2/SQLite 自动索引](#ai-datasources-schema-mysqlpostgresqlh2sqlite-自动索引)

<a id="ai-datasources-schema-启动扫描与表结构拥有者"></a>
### 启动扫描与表结构拥有者

MySQL、PostgreSQL、SQLite、H2 和 Elasticsearch 共用 core 中相同的扫描规则。每个配置包都会递归扫描子包，但只处理显式声明 `@JoinTable(..., autoSchema = true)` 的具体普通结构类。`autoSchema` 默认 `false`；普通查询实体、DTO、接口、抽象类、JOIN 模型和统计模型不参与。未配置扫描包时也不扫描任何类。

包配置支持通配符：`*` 只匹配一级包，`**` 匹配零到任意多级包；匹配到的包仍会递归扫描子包。建议在 YAML 中加引号。例如 `"com.example.*.*.local"` 会匹配 `com.example` 与 `local` 之间恰好两级的目录，而 `"com.example.**.local"` 允许中间为任意层级。只允许完整包段使用通配符，`jdbc*`、`***` 和空包段会在启动时报配置错误。多个配置项命中的同一个类会自动去重。

```yaml
yulinlin:
  mysql:
    schema-mode: CREATE
    schema-packages:
      - "com.example.*.*.local"
      - "com.example.shared.entity"
```

同一个物理表只允许一个完整实体明确负责结构。轻量 DTO、不同字段视图和统计模型保持默认值即可：

```java
@JoinTable(value = "ai_demo_user", autoSchema = true)
public class DemoUser { /* 完整持久化字段 */ }

@JoinTable("ai_demo_user") // autoSchema 默认 false，只做 ORM 映射
public class DemoUserSummary { /* 查询投影 */ }
```

扫描结果若发现两个 `autoSchema=true` 的类映射同一表，应用启动失败并列出冲突类，避免“小实体先创建残缺表”。建表沿用字段别名、下划线映射、继承字段、单主键和 `JoinIndex` 元信息；static、transient、非持久化和关联查询字段不生成列。

启动初始化结束时，MySQL、PostgreSQL、SQLite、H2 各打印一行 INFO 汇总，例如 `[mysql][表结构] 初始化完成：扫描实体 120 个，管理表 118 张，执行 DDL 2 条，元数据预读 85 ms，总耗时 412 ms；最慢：sys_user=230ms, ...`，用于判断启动慢是否来自表结构检查；失败时打印 WARN 和已耗时间。MySQL 先用 3 条 `information_schema` 查询预读整个库的表、列和索引，再逐个实体在内存中比对，只有执行过 DDL 的表才单独重读，往返次数与表数量无关；其他数据库仍逐表读取元数据。

<a id="ai-datasources-schema-文本列长度与说明"></a>
### 文本列、长度与说明

完整结构实体可以通过 `JoinField` 明确普通文本长度、大文本类型和列用途：

```java
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.TextTypeEnum;

@JoinField(textLength = 120, description = "视频标题")
private String title;

@JoinField(textType = TextTypeEnum.text, description = "视频正文")
private String content;
```

`textType` 默认是 `auto`。正数 `textLength` 会将文本列解析为定长上限的 VARCHAR；`textType=text` 表示大文本，不能再同时设置 `textLength`。自动 Schema 的映射如下：

| 声明 | MySQL | PostgreSQL | H2 | SQLite |
| --- | --- | --- | --- | --- |
| 默认普通文本 | `VARCHAR(255)` | `VARCHAR(255)` | `CHARACTER VARYING` | `TEXT` |
| `textLength = n` | `VARCHAR(n)` | `VARCHAR(n)` | `CHARACTER VARYING(n)` | 声明为 `VARCHAR(n)`，仍采用 TEXT affinity |
| `textType = text` | `LONGTEXT` | `TEXT` | `CHARACTER LARGE OBJECT`/CLOB | `TEXT` |

自动 Schema 会识别框架支持的时间类型：

| Java 类型 | MySQL | PostgreSQL | H2 | SQLite |
| --- | --- | --- | --- | --- |
| `java.util.Date`、框架 `DateTime`、`LocalDateTime` | `DATETIME` | `TIMESTAMP WITHOUT TIME ZONE` | `TIMESTAMP` | `TEXT` |
| `LocalDate` | `DATE` | `DATE` | `DATE` | `TEXT` |
| `LocalTime` | `TIME` | `TIME WITHOUT TIME ZONE` | `TIME` | `TEXT` |

各数据库模块自己的 `coder` 包提供 `MysqlCoderManager`、`PostgresqlCoderManager`、`H2CoderManager`、`SqliteCoderManager`，均继承 `JdbcCoderManager`，内部注册本模块五种时间类型的编码器。具体时间规则仍分别定义在本模块的 `*TemporalCoders` 中；公共转换复用 `TemporalConversions`，空值/接口适配复用基类。工厂直接使用对应管理器，不传编码器列表，也不注入全局管理器；普通业务无需新增配置。不同数据库的管理器与编码规则独立，修改 H2 编码器不会修改其他模块。

- MySQL、PostgreSQL、H2 各自的编码器使用原生本地时间参数：`java.util.Date` 按 JVM 默认时区提取日期时间数字后编码为 `LocalDateTime`，框架 `DateTime` 编码为其内部 `LocalDateTime`，`LocalDateTime` 原样传给驱动。三者都不向驱动传入 `java.sql.Timestamp`，避免驱动按时间点再转换时区。分别对应 `DATETIME`、`TIMESTAMP WITHOUT TIME ZONE` 和不带时区的 `TIMESTAMP`，不依赖 VARCHAR 的隐式转换；规则目前相同，但实现分别维护。
- `Date` 读取无时区日期时间时按 JVM 默认时区还原；写入、查询条件、读取使用对称规则。例如 JVM 本地 `2026-10-23 21:12:38` 写入 MySQL `DATETIME` 后仍为 `2026-10-23 21:12:38`，不会因连接使用 UTC 而变成 `13:12:38`。`LocalDate` 仍编码为 `java.sql.Date`。MySQL / H2 的 `LocalTime` 编码为秒级 `java.sql.Time`；PostgreSQL 则直接绑定 `LocalTime`，保留目标 `time(p)` 列允许的小数秒。
- SQLite 自己的编码器直接输出 TEXT：`DateTime` / `LocalDateTime` / `Date` 为 `yyyy-MM-dd HH:mm:ss`，`LocalDate` 为 `yyyy-MM-dd`，`LocalTime` 为 `HH:mm:ss`。格式器也定义在 SQLite 模块，保留旧数据的空格分隔、秒级精度；写入和查询条件使用相同规则，日期范围比较不混用带 `T` 的格式。原始参数绑定中的时间对象也调用 SQLite 自己的编码器。
- JDBC 解码支持 `LocalDateTime`、旧驱动返回的 `Timestamp`，以及空格或 `T` 分隔、可带 1～9 位小数秒的日期时间文本。`DateTime` / `LocalDateTime` 的文本直接解析为本地时间，不经 `Timestamp` 中转；还原为 `Date` 时再按 JVM 本地时区转换。MySQL/PostgreSQL/H2 实际保存的小数秒精度仍由列定义与驱动决定，SQLite 保持秒级存储。
- core 的 `DateTimeCoder`、JSON 展示，以及 Elasticsearch 的原有时间规则不变。扩展数据库时定义自己的 `CoderManager` 并在内部注册编码器，自行声明工厂时例如传入 `new H2CoderManager()`，参见 [编解码扩展](internal/jdbc.md#编解码)。`SqlParseManager` 仍只负责 SQL 解析，字段编解码沿用 `ICoderManager`。

上述规则优先保证“日期时间数字不变”，不修改 JVM 或数据库时区，也不硬编码加减 8 小时。`DateTime.now()` 仍取 JVM 本地时间。`java.util.Date` 本身只有时间点，没有独立时区，因此这里以 JVM 默认时区解释它；多实例应统一 JVM 时区，且不要在运行中切换，否则同一数据库日期时间还原的 epoch 毫秒数可能不同。无时区列也无法保留夏令时回拨时重复时刻的原始偏移；需要跨时区保留绝对时间点的字段应另行定义存储和编码规则。

手工建成 MySQL `TIMESTAMP`、PostgreSQL/H2 带时区列的字段仍有数据库自身的时区语义，不能据此认为所有列都不再换算；需要数字不变时应使用上表的不带时区列。这里不会自动改列类型。历史上已经写偏的值不会自动修复，不要直接对整表统一加减 8 小时。升级时同步更新 core、jdbc 及项目使用的 mysql/postgresql/h2/sqlite 模块，避免新旧注册方法、工厂和编码器混用。

时间字段不接受 `textType` 或 `textLength`；这两个选项只用于真正按文本编解码的字段。

字符串主键未指定长度（`textLength=0`）时统一创建为 `VARCHAR(32)`；显式指定正整数 `textLength` 时按注解生成，不再限制为最多 128。长度单位是字符，不是 bit；例如下面表示最多 64 个字符的字符串主键。数据库自身的列长度、主键索引字节数等限制仍然适用，大文本仍禁止作为主键或框架自动索引。

```java
@JoinField(textLength = 64)
@JoinMeta(primaryKey = true)
private String id;
```

MySQL/PostgreSQL/H2 会约束 VARCHAR 长度，SQLite 只保留 `VARCHAR(n)` 声明，不强制字符长度。默认值变更仅影响新建列，不自动缩短已有主键；未显式指定长度时，不校验已有列长度。显式指定长度时按容量兼容：已有列长度大于等于要求即可通过，例如实体要求 32、旧列为 128，无需改表；实体要求 64、旧列只有 32，默认报错，可手动扩容或显式开启下文的 `alter-column-type`。此规则同时适用于字符串主键和普通 VARCHAR 字段；主键约束缺失仍报错，默认不自动修改已有类型。

`description` 最多 1024 个字符。新建表或补充新列时，MySQL 写入列 `COMMENT`，PostgreSQL/H2 执行 `COMMENT ON COLUMN`；SQLite 没有原生列注释，因此只接受该元数据但不落库。已有列不会因为 description 变化而执行 ALTER，注释也不参与兼容性校验。

这些选项只服务于启动 Schema 描述，不改变运行期 SQL 编解码器，也不会在 Java 端截断或校验字符串。MySQL/PostgreSQL/H2 对显式 VARCHAR 长度只检查已有列容量是否足够，实际可写长度由数据库列决定；SQLite 不执行或校验 VARCHAR 长度限制，确需强制长度应使用业务校验或自行添加 CHECK 约束。

SQLite 的整数/布尔值对应 INTEGER，浮点数对应 REAL，其余默认 TEXT。日期、枚举、BigDecimal、JSON 对象等使用 TEXT；字符串与数字仍由 JDBC 编解码器恢复 Java 字段。日期范围依赖统一、可按字典序排序的固定格式与时区；TEXT BigDecimal 的字符串比较不等于数值比较，数值范围或统计需要适当列类型或显式 SQL CAST。

自动 Schema 默认不会修改已有列类型。升级后，如果时间字段原来由自动建表创建成 VARCHAR/TEXT，会报告类型不兼容；可以先通过数据库迁移脚本转换，或在人工确认格式与数据可转换后按下文显式启用改列。SQLite 的时间仍使用 TEXT，不需要该类型迁移。

启动完成后，CRUD 和自定义 SQL 均不再检查或修改 Schema。`BaseRequest.fromClass` 为 null、Object.class 或任意类型都不会触发 DDL；它原有的映射与路由语义不变。自定义 SQL 涉及的表若不在扫描实体中，应由迁移脚本或其他初始化流程创建。

<a id="ai-datasources-schema-显式允许修改列类型"></a>
### 显式允许修改列类型

仅在用户已人工确认现有数据可转换、且已备份时启用。开关默认 `false`，各数据源独立配置，不改变其他数据源：

```yaml
yulinlin:
  mysql:
    schema-mode: CREATE
    schema-packages:
      - "com.example.domain"
    alter-column-type: true
  postgresql:
    alter-column-type: false
  h2:
    alter-column-type: false
```

只处理扫描中 `@JoinTable(autoSchema=true)` 的结构拥有者，启动阶段执行；`schema-mode=NONE` 不操作，`VALIDATE` 即使开启此开关也只校验。不扫描业务数据提前判断转换是否安全，失败由数据库报告；该开关不是忽略校验。

| 现有结构与实体目标 | 开关开启后的 CREATE 行为 |
| --- | --- |
| 列存储类型不同 | 按实体当前 Schema 映射生成改类型 DDL，执行后重新读取结构校验 |
| 同为字符串，显式要求 64，已有 32 | 扩容至 64 |
| 同为字符串，要求 32，已有 128 | 保留 128，不缩短 |
| 未显式指定长度 | 不因默认长度变化而修改旧列长度 |
| 主键缺失或主键标记不一致 | 仍报错，不自动增删主键 |
| SQLite 类型 affinity 不一致 | 明确提示不支持自动改类型，需手动重建表并迁移数据 |

数据库边界：

- MySQL 使用 `MODIFY COLUMN`，读取并保留已有非空、普通字面量默认值、注释，以及仍为文本时的字符集/排序规则；不以注解中的新 description 覆盖已有注释。要求连接启用严格 SQL 模式。含表达式默认值、ON UPDATE、不可见、UNSIGNED/ZEROFILL、ENUM/SET 等复杂属性的待修改列，保守拒绝自动修改。
- PostgreSQL 使用 `ALTER COLUMN TYPE ... USING CAST(...)`；H2 使用 `ALTER COLUMN ... SET DATA TYPE ...`。不主动删除默认值、注释、主键或索引来促成转换；默认值、约束、视图或依赖对象不能适配新类型时停止启动，请手动迁移。
- 三个支持的数据库均拒绝自动修改自增/标识列、生成列、引用外键或被外键引用的列。其他索引与约束交给数据库原生改列语句保留，数据库拒绝时不会自动删约束重试。
- 目标类型沿用现有实体映射，不新增 `columnDefinition` 或任意 `USING` 表达式配置；例如 String 改为 Long 才对应字符串转 BIGINT，BigDecimal 仍遵循各模块既有文本存储规则。

转换可能改变数据含义，例如 `"001"` 变成 `1`、小数转整数、时间解析、类型转换后唯一键冲突。需人工确认值域、格式、精度和唯一性，框架不保证无损。不执行同类字符串的长度缩短，但其他类型转换仍可能有精度/值域变化。

所有执行的 DDL 由 Session 先打印完整 SQL；改列失败的异常包含中文说明及对应 SQL，启动中止。大表可能锁表或重写数据，多列/多表修改不保证整体回滚，已经完成的 DDL 可能保留；修复后重新启动会读取实际结构，不做自动补偿。建议在维护窗口执行，完成迁移后关闭此开关。

<a id="ai-datasources-schema-表结构错误排查"></a>
### 表结构错误排查

MySQL、PostgreSQL、H2、SQLite 的结构冲突使用中文提示，列出数据库类型、表/列、原因、实体要求、数据库现有结构及处理方式，不再直接输出内部 `Column[...]` 对象。例如：

```text
数据库表结构检查失败
数据库类型：mysql
对象：orders.amount
原因：字段存储类型不同
实体要求：BIGINT，非主键
数据库现有：VARCHAR(255)，非主键
处理方式：自动改列未开启。请手动迁移；或确认数据可转换并备份后，
设置 yulinlin.mysql.alter-column-type: true，并确保
yulinlin.mysql.schema-mode: CREATE。修改类型可能锁表或改变数据精度
```

| 提示原因 | 处理方式 |
| --- | --- |
| 类型不同，或显式字符串容量不足 | 先核对实体是否正确。确需迁移时，备份并人工确认数据可转换，再手动改列或使用支持数据库的 `CREATE + alter-column-type=true` |
| 当前为 `VALIDATE` | 只检查，不执行 DDL；开启改列开关也不会修改。手动迁移，或明确切换 `CREATE` |
| 主键标记/字段集合不一致，缺失主键列 | 核对 `@JoinMeta(primaryKey=true)`；检查空值、重复值和外键后手动迁移。改列开关不负责增删主键 |
| 索引定义冲突 | 核对字段顺序、唯一性及索引形式；手动迁移，不会自动删除或替换已有索引 |
| SQLite 列类型不兼容 | 备份后手动重建表并迁移数据；改列开关不能解除 SQLite 的实现限制 |
| 自增、生成列、外键或特殊列属性 | 提示具体受限原因；使用迁移脚本处理，不会为了转换而删除约束 |
| 缺失表、普通列或索引 | `VALIDATE` 下手动补齐或切换 `CREATE`；`CREATE` 下仍缺失时检查实际数据库、权限及前面的 DDL 日志 |
| 同一张表存在多个自动建表实体 | 同一表只保留一个完整实体的 `autoSchema=true`；DTO 不开启；测试实体放在测试源码且位于业务扫描包之外 |
| DDL 执行失败 | 查看失败 SQL 与数据库原始错误，核对值域、格式、唯一性、默认值、约束和权限；检查此前 DDL 是否已生效再恢复 |

较长的已有 VARCHAR 不视为冲突：要求 32、已有 128 时继续使用，不缩短、不报错。提示中的类型是框架归一化后的存储类型；精确原始定义以数据库元数据/建表语句为准。`数据库类型` 不是自定义数据源 group，定位连接请结合 Session 的 `[group][schema]` 日志。

框架说明使用中文，数据库驱动原始错误原样保留，异常链及 SQLState/错误码也保留。结构 SQL 失败会中止初始化，但多条 DDL **不保证整体回滚**；不能将“重启失败”理解为“数据库完全没改动”。

<a id="ai-datasources-schema-预览建表-sql"></a>
### 预览建表 SQL

`EntitySession` 统一提供 `createTableSql(Class<?>)`。它只根据当前 Session 的数据库方言和字段命名设置生成 SQL，不获取连接、不执行 DDL；返回列表依次包含建表、列注释和声明索引。只有显式 `autoSchema=true` 的完整简单表实体会生成 DDL，投影、统计模型、null 和 Object.class 返回空列表：

```java
@Resource(name = "mysqlSession")
private EntitySession mysqlSession;

List<String> ddl = mysqlSession.createTableSql(DemoUser.class);
ddl.forEach(System.out::println);
```

`initializeSchema(Collection<Class<?>>)` 才执行初始化。MySQL、PostgreSQL、H2、SQLite 和 Elasticsearch 的启动扫描调用该 Session 接口；JDBC Session 自己管理连接和 Statement，并在执行每条语句前以 INFO 输出 `[group][schema]` 和完整 DDL。预览和实际初始化共用相同的结构描述函数。`schema-mode=NONE` 会跳过自动初始化，但不妨碍手动调用 `createTableSql` 预览。

<a id="ai-datasources-schema-schema-边界"></a>
### Schema 边界

这不是完整的版本迁移工具：`CREATE` 会创建缺失表、缺失普通列和缺失的声明索引；新增列通过 `ALTER TABLE ... ADD COLUMN` 执行。MySQL/PostgreSQL/H2 只有显式开启 `alter-column-type` 才允许上述受限的类型修改和扩容。它不会自动增加或修改主键，也不删除旧列/旧索引或添加外键、复合主键。框架无法识别字段改名：改名会被视为“增加新列”，旧列和旧数据仍保留，但数据不会自动搬到新列，因此改名必须使用业务迁移脚本。所有实际执行的 DDL 都会先以 INFO 日志打印，并且发生在会话 Bean 初始化阶段，不进入后续业务事务。`createTableSql` 只预览新建结构，不读取现有元数据，因此不是改列迁移计划。

SQLite 使用继承 JdbcSession 的 SqliteSession，复用公共 CRUD；不需要 DataSource Bean 或 sqliteTransactionManager。SqliteDatabase 持有并关闭内部连接池。`supportsParallelWrites()` 返回 false，多连接批处理不会拆组；WAL 也不能让同一文件同时拥有多个写事务。

SQLite 不支持框架生成的 FOR UPDATE、日期分组和数值间隔分组，当前解析器明确拒绝；需用自定义 SQL 实现数据库专用功能。运行中不要单独删除 -wal/-shm 文件，也不要仅复制主文件作为可靠备份。NORMAL 偏向性能，FULL 更重视持久性；这不是业务吞吐量承诺。

<a id="ai-datasources-schema-mysqlpostgresqlh2sqlite-自动索引"></a>
### MySQL/PostgreSQL/H2/SQLite 自动索引

在具体表实体上重复使用 `@JoinIndex`，fields 填 Java 属性名，顺序就是联合索引的列顺序。字段先经过 JoinField 和下划线映射，再生成数据库索引：

```java
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinIndex;
import com.yulinlin.data.core.anno.JoinTable;
import java.util.Date;

@JoinTable(value = "video_comment", autoSchema = true)
@JoinIndex(fields = {"videoId", "crtTime"})
@JoinIndex(fields = {"videoId", "userId"}, unique = true)
public class VideoComment {
    @JoinField(name = "video_id") private String videoId;
    @JoinField(name = "user_id") private String userId;
    @JoinField(name = "crt_time") private Date crtTime;
}
```

上例自动生成普通索引 `idx_video_comment_video_id_crt_time` 和唯一索引 `uk_video_comment_video_id_user_id`。用户不填写索引名；名称由类型前缀、表名和映射后的列名组成，统一小写，超过 63 个字符时截断并追加稳定的 8 位哈希。

同一有序字段组合不能重复声明；如果同时声明普通和唯一索引，只保留唯一索引。字段为空、重复、不存在、exist=false、关联字段或函数映射字段会在启动初始化时报错。索引注解只读取结构拥有者具体类上的声明，不继承父类索引；fields 仍可引用父类持久化字段。

已有同名索引会校验字段顺序、唯一性以及是否为普通升序列索引；不兼容时要求手动迁移。删除或修改注解不会自动删除旧索引，修改字段组合会创建新名称。MySQL/PostgreSQL/H2 使用独立启动连接；SQLite 在内部数据库会话初始化时执行。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-h2"></a>
<!-- source: doc/datasources/h2.md -->
<a id="ai-datasources-h2-h2-接入"></a>
## H2 接入

[文档首页](README.md) / [数据源](datasources/README.md)

配置本地 H2 和连接并发。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](operations/sql-log.md)。

<a id="ai-datasources-h2-本页导航"></a>
### 本页导航

- [H2 接入](#ai-datasources-h2-h2-接入-1)
- [文件损坏与版本迁移](#ai-datasources-h2-文件损坏与版本迁移)
- [单次查询索引提示](#ai-datasources-h2-单次查询索引提示)

<a id="ai-datasources-h2-h2-接入-1"></a>
### H2 接入

H2 适合纯 Java 的本地文件存储，不需要数据库服务器或本机原生库。加入 starter + h2：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>starter</artifactId>
    <version>3.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>h2</artifactId>
    <version>3.0</version>
</dependency>
```

引入即启用，默认数据库基路径为 `data/local`，H2 实际生成 `data/local.mv.db`；默认 group 是 `h2`。最小配置只需覆盖文件名：

```yaml
yulinlin:
  h2:
    file: data/app
```

完整配置及默认值：

```yaml
yulinlin:
  h2:
    file: data/local
    group: h2
    username: sa
    password: ""
    mode: MYSQL
    log: true
    map-underscore-to-camel-case: true
    parallel-connections: 4
    connection-timeout: 10s
    lock-timeout: 5s
    execute-batch-size: 256
    schema-mode: CREATE
    schema-packages:
      - demo.domain
    auto-server: false
```

file 是本地数据库基路径，不写 `.mv.db` 后缀，也不接受 JDBC URL 或内存 URL。mode 当前只接受 MYSQL，以复用框架普通 CRUD/分页语法；原始 SQL 仍应按 H2 实际能力编写。auto-server 仅用于确实需要多个 JVM 同时打开一个文件的场景，单进程保持 false。

模块创建 `h2SessionFactory`、`h2Session` 和 group `h2`。`H2Database` 持有连接池，但 DataSource 不注册成 Spring Bean，也不创建独立 TransactionManager。RouteSession、框架事务注解和显式 group 的用法与其他 JdbcSession 相同：

```java
var users = ModelSelectWrapper.newInstance("h2", DemoUser.class).selectList();
ModelInsertWrapper.newInstance("h2", user).execute();
```

H2 在 Session Bean 初始化时扫描配置包。schema-mode 的含义是：CREATE 创建缺失表、普通列和声明的索引并校验，VALIDATE 只校验且缺失时报错，NONE 完全跳过。自动增量只执行安全的 `ADD COLUMN`：不会自动增加或变更主键，不改已有列类型，也不删除旧列或旧索引。字段改名会被视为新增列，旧数据不会自动搬迁，必须使用版本迁移脚本。

普通字段默认映射为 BOOLEAN、INTEGER、BIGINT、DOUBLE PRECISION 或 CHARACTER VARYING；日期时间字段使用上文列出的 DATE、TIME、TIMESTAMP，`Date` / `DateTime` / `LocalDateTime` 按无时区时间绑定，其中 `Date` 按 JVM 默认时区提取日期时间数字。枚举、BigDecimal/BigInteger、byte[] 与 JSON 对象继续经过公共编码器存为文本；文本数字范围和统计需要显式 CAST。所有 JDBC 模块均已移除自动 JSON 路径查询及局部更新，保留整字段编解码；确需路径操作时使用可信的 H2 自定义 SQL，见 [JSON 能力边界](#ai-orm-raw-sql-json-字段与原生-sql)。

H2 的 DDL 会自动提交，因此启动创建表或索引使用独立直连连接，不会提交业务事务连接；相应地，这些结构变更也不随业务回滚。普通 CRUD、SELECT FOR UPDATE、日期/区间统计使用 H2 专用解析器。

H2 的事务外 batch 默认最多拆成 4 个独立自动提交任务，每 256 行发送一次 executeBatch，部分失败会保留已成功写入。显式事务始终使用单连接，batch 不并行，无需通过 parallel-connections: 1 取得原子性。connection-timeout 是取连接等待时间，lock-timeout 是数据库锁等待时间，都不是 SQL 查询超时。

`Date` 和框架 `DateTime` 的字段值、条件参数都统一编码为 `LocalDateTime`，通过 JDBC `setObject` 绑定无时区 `TIMESTAMP`。读取后，Date 按 JVM 默认时区还原，DateTime 直接保留本地日期时间。不同应用实例仍需统一 JVM 时区；手工创建的 `TIMESTAMP WITH TIME ZONE` 列不适用这套数字保留规则。Date 保留毫秒，DateTime 的小数秒由列精度决定；历史偏移数据不会自动修改。

[H2 日期回归测试](../h2/src/test/java/com/yulinlin/jdbc/h2/coder/H2DateCoderTest.java) 在三个 JVM 时区与三个数据库时区的组合下，执行批量写入、切换数据库时区后按 Date/DateTime 条件查询并解码，同时验证 `TIMESTAMP(6)` 小数秒。测试使用独立 H2 内存库。

纯日期 `LocalDate` 和纯时间 `LocalTime` 也直接通过 JDBC 4.2 绑定 DATE / TIME，与 MySQL、PG 采用相同 Java 参数类型。LocalTime 在编码阶段保留小数秒，最终精度由列定义决定：`TIME(6)` 可保留微秒，`TIME(9)` 可保留纳秒，默认 TIME 的精度为秒，详见 [H2 TIME 类型](https://h2database.github.io/html/datatypes.html#time_type)。已有整秒值、NULL 和旧 `java.sql.Date` / `Time` 解码继续兼容，不自动修改列精度；自定义扩展应接受新的原生参数类型。[纯日期与时间回归](../h2/src/test/java/com/yulinlin/jdbc/h2/coder/H2LocalTemporalCoderTest.java) 覆盖默认/MYSQL 模式下的写入、更新、条件查询、闰日、小数秒、舍入和 NULL。

<a id="ai-datasources-h2-文件损坏与版本迁移"></a>
### 文件损坏与版本迁移

框架默认使用 H2 `2.4.240`，包含旧版文件压缩过程中丢失数据块的修复。`2.5.252` 仍存在异常退出恢复后再次崩溃可能丢失已提交数据的问题，修复尚未正式发布。若业务应用用自己的 Spring Boot BOM 管理 H2，检查 `mvn dependency:tree -Dincludes=com.h2database:h2` 和部署包中的驱动版本。继承 Spring Boot 父 POM 的应用可用 `h2.version` 切换版本，仅导入 BOM 的应用可在自身 `dependencyManagement` 显式指定 `com.h2database:h2` 版本。[2.4.240 发布说明](https://github.com/h2database/h2database/releases/tag/version-2.4.240) · [异常重启问题 #4446](https://github.com/h2database/h2database/issues/4446)

如果连接池报空，同时 H2 报 `MVStoreException: File corrupted in chunk`，说明 H2 在打开数据库文件时读到了异常的存储页。库文件已经损坏时，优先从最近一次可用备份恢复。停掉访问该文件的进程，保留原始 `.mv.db`，然后在副本上操作：

1. 副本还能用原版本打开时，用该版本导出 `SCRIPT TO`。打不开时可在副本上尝试 H2 的 `org.h2.tools.Recover`，尽量抢救成 SQL 脚本。
2. 用目标版本创建一个全新的文件库，执行 `RUNSCRIPT FROM`。核对关键表行数、关键记录和最新写入时间，再切换 `yulinlin.h2.file`。

日常把库文件放在本机持久磁盘，单实例保持 `auto-server: false`，正常停止应用并定期用 SQL `BACKUP TO` 或 `SCRIPT TO` 备份。需要复制 `.mv.db` 文件时，先确保库已关闭。严重依赖数据持久性且需要多个应用实例同时写入的场景，可使用 PostgreSQL 或 MySQL。[H2 备份与升级](https://h2database.com/html/tutorial.html#upgrade_backup_restore) · [Recover 工具](https://h2database.com/javadoc/org/h2/tools/Recover.html)

<a id="ai-datasources-h2-单次查询索引提示"></a>
### 单次查询索引提示

`ModelSelectWrapper`、`ModelGroupWrapper` 和 `QueryRequest` 支持 `.useIndex(String... indexNames)`。框架采用 **仅 H2 生效，其他后端兼容忽略** 的策略：

| 后端 | 合法 useIndex 提示的行为 |
| --- | --- |
| H2 | 在目标表后生成 `USE INDEX`，供优化器选择候选索引 |
| MySQL | 忽略提示，不生成 `USE INDEX` / `FORCE INDEX`，由数据库自动选择索引 |
| PostgreSQL | 忽略提示，由数据库自动选择索引，不接入 `pg_hint_plan` |
| SQLite、Oracle、ES 等其他内置后端 | 忽略提示，保留原有查询行为 |

这项策略统一适用于普通查询、分组、分页及派生 count。MySQL、PG 等后端不会因合法提示报“不支持”错误；忽略提示后，生成的 SQL / 请求和绑定参数与未指定提示时一致。非法名称、空参数或请求目标改变仍按统一规则校验，真实数据库错误仍正常传播。提示属于可选优化，不保证跨数据库生效。没调用此方法时生成 SQL、参数绑定、查询缓存规则与原有行为不变。

`@JoinIndex` 仍只负责索引结构声明与维护，`useIndex` 不创建索引、不改变统计信息或全局配置。传入数据库中的**实际索引名**，不是 Java 属性或列名；框架生成的超长索引名带哈希后缀，不要自行拼接猜测。H2 实际应用提示时，索引不存在仍保留数据库错误，不静默回退，也不在每次查询前额外查询索引元数据；忽略提示的后端不校验索引是否存在。

<a id="ai-datasources-h2-普通查询"></a>
#### 普通查询

假设已通过 Schema 或迁移创建 `idx_demo_user_status` 索引，以下为业务方法体片段：

```java
var query = ModelSelectWrapper.newInstance("h2", DemoUser.class)
        .useIndex("idx_demo_user_status")
        .eq("status", 1)
        .orderByAsc("id");
var users = query.selectList();
var first = query.selectOne();
int total = query.count();
var page = query.selectPage(2, 20);
```

各行展示不同查询入口，实际按需调用。分页的列表 SQL 和 count SQL 都保留提示；count 不受当前页码和每页条数限制。普通 count 直接生成 `SELECT COUNT(1) AS total FROM 表 USE INDEX (...) WHERE ...`；分组 count 保留子查询，提示仍跟随子查询内的物理表。`explainCount()` 使用同一 SQL，详见[计数与分页总数](#ai-orm-query-计数与分页总数)。

<a id="ai-datasources-h2-多指标分钟聚合"></a>
#### 多指标分钟聚合

模型使用真实时间字段过滤，用另一个属性接收分钟分组键。以下只读投影不声明 `autoSchema=true`，不用于建表或写入；字段需提供 getter/setter（示例使用 Lombok）。

```java
import com.yulinlin.data.core.anno.*;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@JoinTable("metric_minute_v2")
public class MetricMinuteSum {
    private String projectCode;
    @JoinAggregations private String metricCode;
    private String collectionKind;
    @JoinField(name = "minute_at") private LocalDateTime sourceTime;
    @JoinAggregations(AggregationsEnum.minute)
    @JoinField(name = "minute_at") private String bucket;
    @JoinMetrics(MetricsEnum.max) private Integer incomplete;
    @JoinMetrics(MetricsEnum.sum) private Double amount;
}
```

```java
import com.yulinlin.common.model.ModelGroupWrapper;
import java.time.LocalDateTime;
import java.util.List;

var query = ModelGroupWrapper.newInstance("h2", MetricMinuteSum.class)
        .useIndex("idx_metric_minute_v2_project_code_minute_at")
        .eq("projectCode", "123")
        .gte("sourceTime", LocalDateTime.of(2026, 10, 24, 11, 0))
        .lt("sourceTime", LocalDateTime.of(2026, 10, 24, 12, 0))
        .in("metricCode", List.of("m1", "m2", "m3", "m4", "m5", "m6", "m7", "m8"))
        .eq("collectionKind", "API")
        .cache(false);
query.getRequest().autoUpdate(false);
var rows = query.selectList();
long groups = query.count(); // 分组数，不是匹配的原始行数；保留 HAVING
var page = query.page(1, 20).selectPage();
```

提示生成在对应物理表引用之后（有别名则在别名之后），例如：

```sql
FROM "metric_minute_v2" USE INDEX ("idx_metric_minute_v2_project_code_minute_at")
WHERE "project_code" = ? AND "minute_at" >= ? AND "minute_at" < ?
```

单指标分支可以不调用 `useIndex`，继续让数据库选路。框架不会根据 IN 数量、注解或报表类型自动强制某个索引。

<a id="ai-datasources-h2-边界复制和缓存"></a>
#### 边界、复制和缓存

需要比较提示前后的计划时，在同一个查询上分别调用 `query.explain()`、`query.useIndex("idx_name").explain()`；分页总数计划使用 `query.explainCount()`。这些入口只执行普通 EXPLAIN，返回原生计划行并绕过查询缓存，详见[查看执行计划](#ai-orm-query-查看执行计划)。

- 第一阶段只支持内置单表 SelectWrapper / GroupWrapper 及其 count，允许明确的表别名和 schema 限定表名；JOIN、原生 SQL、自定义 Wrapper、缺失表名和动态模板表名均不支持提示。原生 SQL 内容不会被自动重写。INSERT / UPDATE / DELETE 不提供此入口。
- 索引名只接受单个标识符：字母或下划线开头，后续可含字母、数字、下划线和 `$`；不接受点号、空白、引号、注释或 SQL 片段。不应直接传入前端提供的索引名。空参数、null、空名称直接报参数错误；重复名称去重，多次调用以最后一次为准。
- 底层入口是 `QueryRequest.newInstance(Model.class, wrapper).useIndex("idx_name")`。提示是请求的不可变选项，不修改共享 Wrapper；两个请求复用同一 Wrapper，不会互相改变索引提示。
- `QueryRequest.copy(newWrapper)` 和过滤器的 `inheritExecutionOptions` 保留提示及其目标表。新请求必须仍指向相同表名及别名，否则明确报错；过滤器原地改表或加 JOIN 也会在执行前被拒绝。过滤器同表替换时继承调用方提示，不能偷偷覆盖调用者的选择。
- 无提示、不同提示使用不同查询/计数缓存键（包括忽略提示的后端）；相同提示和 WHERE 条件的普通 count 仍跨分页复用缓存。事务内继续绕过查询缓存。缓存命中不执行数据库查询，也不会再验证索引存在或产生后端执行事件；验证索引计划时使用 `.cache(false)`。
- H2 的 SQL 日志、执行监听和慢 SQL 监控可看到提示；忽略提示的后端仍展示原有查询。`log-sql-pretty` 只改变日志展示，不删除 JDBC 实际执行 SQL 中的引号或提示。条件仍参数绑定，结果编解码、NULL、SUM/MAX、时间边界和事务资源管理不变。

H2 的 `USE INDEX` 限制候选索引，**不是保证一定使用索引，也不是 MySQL 的 FORCE INDEX**；优化器仍可能选择全表扫描，见 [H2 官方说明](https://h2database.com/html/performance.html)。应在代表性数据上比较参数化 `EXPLAIN ANALYZE` 的实际索引、扫描量和结果一致性，而非承诺固定耗时或提速倍数。该命令会实际执行查询，不应对业务库运行造数或改统计信息的测试脚本。

回归测试：[不可变提示、复制与缓存键](../core/src/test/java/com/yulinlin/data/core/request/QueryIndexHintTest.java)、[H2 实际查询、分组、分页、count、过滤器与日志](../h2/src/test/java/com/yulinlin/jdbc/h2/H2UseIndexTest.java)。测试使用独立内存数据库，不读取或修改业务数据库；模拟数据不能保证重现业务库的坏执行计划。

计数结果还统一处理 H2 默认大写标识符模式下的 `TOTAL` 标签；它与小写模式都返回框架的 `total` 协议，不改其他查询列名或生成 SQL。2026-10-25 在 H2 2.3.232 的独立内存库运行业务方提供的 518,400 行模拟脚本：默认计划扫描 518,401 次，指定项目＋时间索引后扫描 2,929 次，实际匹配 2,880 行；空时间窗分别扫描 518,401 / 1 次。这是该模拟数据的独立观测，不是对业务库的复测或固定性能承诺。自动化回归另外使用 38,400 行模拟数据，核对模型生成 SQL 的指定索引计划、扫描范围及聚合结果一致性，不要求默认优化器一定选错索引。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-local-choice"></a>
<!-- source: doc/datasources/local-choice.md -->
<a id="ai-datasources-local-choice-本地数据库选型"></a>
## 本地数据库选型

[文档首页](README.md) / [数据源](datasources/README.md)

先看简要取舍，完整数据与环境见性能报告。

<a id="ai-datasources-local-choice-本页导航"></a>
### 本页导航

- [SQLite/H2 选型](#ai-datasources-local-choice-sqliteh2-选型)

<a id="ai-datasources-local-choice-sqliteh2-选型"></a>
### SQLite/H2 选型

4 个业务线程、每次最多 128 行、总计 10 万行的 JMH 实测中，H2 为 89,401 行/秒，SQLite 为 45,456 行/秒；SQLite 的累计内存分配更低。多线程小批量且吞吐优先选 H2，单文件和写入可排队选 SQLite。测试口径、完整指标、限制和复现命令见[本地数据库性能报告](operations/local-benchmark.md)。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-postgresql"></a>
<!-- source: doc/datasources/postgresql.md -->
<a id="ai-datasources-postgresql-postgresql-接入"></a>
## PostgreSQL 接入

[文档首页](README.md) / [数据源](datasources/README.md)

接入 PostgreSQL、JSON 整字段存储、聚合与真实数据库回归，以及中文全文检索前置配置。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](operations/sql-log.md)。

<a id="ai-datasources-postgresql-本页导航"></a>
### 本页导航

- [PostgreSQL 接入](#ai-datasources-postgresql-postgresql-接入-1)
- [索引选择与 useIndex](#ai-datasources-postgresql-索引选择与-useindex)
- [JSON 整字段存储](#ai-datasources-postgresql-json-整字段存储)
- [日期与聚合](#ai-datasources-postgresql-日期与聚合)
- [运行 PostgreSQL 回归测试](#ai-datasources-postgresql-运行-postgresql-回归测试)
- [PostgreSQL 中文全文检索](#ai-datasources-postgresql-postgresql-中文全文检索)

<a id="ai-datasources-postgresql-postgresql-接入-1"></a>
### PostgreSQL 接入

最小依赖只需 postgresql，公共 jdbc/core/lang 会传递引入；不依赖 mysql 模块或 MySQL 驱动：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>postgresql</artifactId>
    <version>3.0</version>
</dependency>
```

需要 Model Wrapper 时再加入 common 或 starter。示例配置：

```yaml
spring:
  datasource:
    url: jdbc:postgresql://127.0.0.1:5432/demo?stringtype=unspecified
    username: ${PG_USERNAME}
    password: ${PG_PASSWORD}
    driver-class-name: org.postgresql.Driver

yulinlin:
  postgresql:
    log: true
    map-underscore-to-camel-case: true
    parallel-connections: 4
    execute-batch-size: 256
    schema-mode: CREATE
    schema-packages:
      - demo.domain
    full-text:
      index-config: jiebacfg
      query-config: jiebaqry
      max-words: 40
      min-words: 15
    highlight:
      start-tag: __HL_START__
      end-tag: __HL_END__
      max-fragments: 2
      fragment-delimiter: "..."
```

模块创建 `postgresqlSessionFactory` 和 `postgresqlSession`，默认 group 为 `postgresql`，实际会话类型为 PostgresqlSession。`schema-mode` 默认 `NONE`；设为 `CREATE` 后会扫描实体并自动创建缺失表、普通列和声明索引，`VALIDATE` 只校验。`@JoinTable` 可使用普通表名，也可使用 `schema.table`，两段都会独立引用。

现有编码器可能把枚举、BigDecimal 或对象编码为字符串；已支持的日期时间类型由 JDBC 编码器以对应类型绑定，`DateTime` / `LocalDateTime` 不依赖 `stringtype=unspecified`。该参数让驱动按目标列或 SQL 上下文推断字符串类型；它不是框架自动添加的参数，也不解决所有类型问题。无明确类型上下文时可在可信 SQL 中显式 CAST，例如 `CAST(#{payload} AS jsonb)`。不要推定原生 enum、UUID、数组、空间类型已有完整专用编解码支持。

漏配该参数时，Map/对象字段写入 json、jsonb 列会报 `column ... is of type jsonb but expression is of type character varying`（SQLState 42804）。框架不会改连接参数，但会在两处提示：`schema-mode` 不为 `NONE` 时，启动建表会检查连接并打印 WARN；执行时遇到这类 42804 错误，ORM 异常信息末尾会附上加 `stringtype=unspecified` 的说明。

标识符采用双引号，schema 限定名按段引用；实际列名应与模型映射一致。普通 CRUD 和实体可复用，原始 MySQL SQL、反引号、函数与 DDL 不会被自动翻译。自动 Schema 不负责序列、自增键、外键、分区表或数据迁移。

JSON 只保留整字段编解码、读取和替换；JDBC Wrapper 不再解析 `payload->profile->name`，也不自动生成 JSON 查询、类型推断或 `jsonb_set`。路径操作请显式编写参数化原生 SQL，具体迁移规则见[JSON 字段与原生 SQL](#ai-orm-raw-sql-json-字段与原生-sql)。

JDBC 参数统一使用 `setObject`，业务参数不应直接携带 InputStream、bytea/oid 等二进制对象；需要保存时应先由明确的编解码策略转成文本，或把文件放到对象存储后只保存地址。原生布尔列保留 false/NULL；除布尔列外结果大多沿用字符串解码，不能推定 timestamptz 等扩展类型完整往返已验证。

<a id="ai-datasources-postgresql-索引选择与-useindex"></a>
#### 索引选择与 useIndex

查看自动选择的执行计划可调用 `query.explain()`；查看分页总数的计划使用 `query.explainCount()`。两者返回数据库原生计划行，只执行普通 EXPLAIN，不启用 ANALYZE，不依赖 PG 扩展，详见[查看执行计划](#ai-orm-query-查看执行计划)。

PostgreSQL 模块由数据库优化器自动选择索引。统一查询 API 的 `.useIndex("idx_name")` **只对 H2 生效**；PG 接受合法提示并忽略，不因调用此方法或提示中的索引不存在而报错。框架不为此接入 `pg_hint_plan`，也不修改数据库的优化器设置。

普通查询、分组、分页及派生 count 均遵循这一规则，生成的 SQL 和绑定参数与未指定提示时一致。业务仍需建立合适的索引；`@JoinIndex` 的声明、创建与校验规则不变。非法参数和真实数据库错误仍按原规则处理；完整用法、请求复制及缓存行为见 [H2 索引提示](#ai-datasources-h2-单次查询索引提示)。

<a id="ai-datasources-postgresql-json-整字段存储"></a>
#### JSON 整字段存储

JSON 数据仍可存储在已有的 `jsonb`、`json` 或文本列中。Map、List、对象继续使用现有 JSON 编解码器，查询读取整个字段，更新替换整个字段；本次不迁移列类型或已有数据。自动 Schema 仍按原有策略处理，**不自动推断为 jsonb**。

下面是使用手工建表的示例实体，保持 `autoSchema=false`（默认）：

```java
package demo.domain;

import com.yulinlin.common.domain.IdEntity;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinTable;
import java.util.Map;

@JoinTable("pg_document_demo")
public class PgDocument extends IdEntity<PgDocument> {
    @JoinField(name = "document_data")
    private Map<String, Object> payloadData;

    public Map<String, Object> getPayloadData() { return payloadData; }
    public void setPayloadData(Map<String, Object> value) { payloadData = value; }
}
```

仅在自己的示例数据库准备表和数据：

```sql
CREATE TABLE pg_document_demo (
    id VARCHAR(32) PRIMARY KEY,
    document_data JSONB
);
INSERT INTO pg_document_demo VALUES
    ('demo-1', '{"profile":{"name":"旧名字"},"enabled":false}');
```

整字段替换和读取：

```java
import com.yulinlin.common.model.ModelUpdateWrapper;
import com.yulinlin.common.model.ModelSelectWrapper;
import demo.domain.PgDocument;
import java.util.Map;

int affected = ModelUpdateWrapper.newInstance("postgresql", PgDocument.class)
        .field("payloadData", Map.of(
                "profile", Map.of("name", "张三"),
                "enabled", true))
        .eq("id", "demo-1")
        .execute();

PgDocument document = ModelSelectWrapper.newInstance("postgresql", PgDocument.class)
        .eq("id", "demo-1")
        .selectOne();
```

`payloadData` 仍按实体映射转换为 `document_data`，Map 按原来的编码器序列化。普通整字段参数沿用上文 `stringtype=unspecified` 配置，让 PG 根据目标列推断字符串类型；不自动补 JSON CAST。

整字段更新是**替换**，不是 JSON 合并；读取后修改再写回还需处理并发覆盖，不能把它当成路径原子更新。需要数据库端 JSON 查询、局部更新或特定转换时，使用[参数化原生 SQL 示例](#ai-orm-raw-sql-json-字段与原生-sql)。PG 本身的 JSON 能力没有被禁用，仅取消 ORM 的自动翻译层。

<a id="ai-datasources-postgresql-日期与聚合"></a>
#### 日期与聚合

`Date` 按 JVM 默认时区转换为当地 `LocalDateTime`；框架 `DateTime` 直接取内部 `LocalDateTime`，`LocalDateTime` 本身原值传递。实体字段和条件参数统一编码为 `LocalDateTime`，经 JDBC `setObject` 绑定。搭配 `timestamp without time zone` 列时保持年月日时分秒及列精度允许的小数秒，不因数据库会话时区改变而额外转换。读取为 Date 时仍按 JVM 默认时区还原，读取为 DateTime 时直接保留本地数字。JVM 时区应保持明确且一致；这不是 `timestamptz` / 跨时区瞬时时间的统一策略，也不会修正历史偏移数据。

[日期编码器测试](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/coder/PostgresqlDateCoderTest.java) 检查字段与条件参数类型、解码及小数秒；[真实 JDBC 测试](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/PostgresqlJdbcIntegrationTest.java) 覆盖三个 JVM 时区与三个数据库会话时区的组合，写入后再次切换数据库时区，验证条件查询和读回数字一致，并验证 DateTime 在 `timestamp(6)` 列的微秒更新与查询。

`LocalDate` / `LocalTime` 与 MySQL、H2 统一，直接作为 JDBC 4.2 原生参数传给驱动，分别绑定 DATE / TIME，不再先转成 `java.sql.Date` / `java.sql.Time`；例如闰日 `2000-02-29` 保持日期数字，`13:14:15.123456` 可在 `time(6)` 列往返。最终舍入由驱动和目标列精度决定，不承诺纳秒全部入库；原来已经丢失的小数秒无法恢复。自定义扩展若曾假定编码结果是旧 JDBC 日期/时间类型，应改为接受 `LocalDate` / `LocalTime`。读取仍兼容旧 `java.sql.Date`、`Time`、字符串和 NULL。[纯日期测试](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/coder/PostgresqlLocalDateCoderTest.java) 验证原生字段和条件值、旧值解码；上面的真实 JDBC 用例同时覆盖纯日期/时间条件查询。驱动类型映射见 [pgJDBC 日期时间支持](https://jdbc.postgresql.org/documentation/query/#using-java-8-date-and-time-classes)。

数字区间使用 `numeric` 精确取余计算上界，避免 `FLOOR(x / step)` 在高精度边界前先舍入。例如步长为 3，`2.99999999999999999999 → 3`、`3 → 6`、`-3.00000000000000000001 → -3`。步长必须为正整数，NULL 保留；浮点数据自身已有的精度损失不会被修复。日期维度、季度格式、HAVING 和完整边界说明见[统计分析](#ai-orm-analytics)。旧版舍入错误影响的持久化统计结果需要业务重新计算。

<a id="ai-datasources-postgresql-运行-postgresql-回归测试"></a>
#### 运行 PostgreSQL 回归测试

默认测试包含不需要数据库的解析/日期编码器用例。真实数据库测试须显式提供测试库 URL，否则跳过，不自动连接生产库或安装数据库。本轮在 PostgreSQL 18 执行，不能据此宣称验证了所有 PG 版本或 pg_jieba 插件。

从仓库根目录运行（需 JDK 25、Maven 及可访问的专用测试库）：

```text
mvn -pl postgresql -am test "-Dtest=Postgresql*Test" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dpg.test.url=jdbc:postgresql://127.0.0.1:5432/orm_test?stringtype=unspecified" "-Dpg.test.user=orm_test"
```

密码由环境变量 `PG_TEST_PASSWORD` 提供，不写入测试代码或命令参数。账号需有连接和创建临时表权限；用例仅创建连接级临时表，读写使用 `pg_temp` 限定名，连接关闭后清理，不创建或删除业务表。完整 CRUD 沿用上文 URL 的字符串类型推断配置。

覆盖入口：[JDBC API 边界](../jdbc/src/test/java/com/yulinlin/jdbc/sql/JdbcJsonBoundaryTest.java)、[整字段编解码](../jdbc/src/test/java/com/yulinlin/jdbc/coder/JdbcJsonColumnCoderTest.java)、[真实 JSON 整字段/原生 SQL](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/PostgresqlJsonStorageIntegrationTest.java)、[真实聚合与高精度边界](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/PostgresqlAggregationIntegrationTest.java)、[日期、布尔值与 JDBC CRUD/回滚](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/PostgresqlJdbcIntegrationTest.java)。最后一项通过 JDBC 连接验证事务回滚，不代替 Spring 事务传播/多数据源事务专项测试。

<a id="ai-datasources-postgresql-postgresql-中文全文检索"></a>
#### PostgreSQL 中文全文检索

全文检索是 PostgreSQL 模块的可选能力，中文分词依赖数据库服务器已安装 `pg_jieba`。框架不会下载或安装 PostgreSQL 扩展二进制；运维先按服务器版本安装插件，再由有权限的账号执行：

```sql
CREATE EXTENSION IF NOT EXISTS pg_jieba;
```

默认索引配置是 `jiebacfg`，查询配置是 `jiebaqry`。只有结构拥有者实体上显式声明 `@JoinField(fullText = true)` 的文本列才生成 GIN 表达式索引。`schema-mode=CREATE` 会创建缺失索引，`VALIDATE` 只校验；初始化遇到配置不存在时会直接说明需要安装/启用 pg_jieba。修改 index-config 会使用新的索引名称创建新索引，旧索引不会自动删除。

`index-config` 同时用于 `to_tsvector`、GIN 索引和 `ts_headline`，不能随意设置为不同分词配置；`query-config` 用于 `websearch_to_tsquery`。`max-words/min-words` 是 PostgreSQL 专属摘要长度；高亮标签、片段数和分隔符来自所有 EntitySession 共用的 `highlight` 配置，并作为 JDBC 参数绑定，不拼接用户输入。默认标记不是 HTML，前端可安全地按 `__HL_START__` / `__HL_END__` 转义后渲染；若改成 `<mark>`，仍须遵循项目的 XSS 输出策略。查询用法见[全文匹配与高亮](#ai-orm-search-全文匹配与高亮)。

MySQL、SQLite、H2 当前不会创建全文索引：`fullText=true` 被忽略，`match()` 退化为包含式 LIKE，`highlight()` 返回原字段。这保证同一业务调用可以运行，但不代表大表查询具有全文检索性能。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-elasticsearch"></a>
<!-- source: doc/datasources/elasticsearch.md -->
<a id="ai-datasources-elasticsearch-elasticsearch-接入"></a>
## Elasticsearch 接入

[文档首页](README.md) / [数据源](datasources/README.md)

索引与 Mapping 初始化、配置和能力边界。

<a id="ai-datasources-elasticsearch-本页导航"></a>
### 本页导航

- [Elasticsearch 结构初始化](#ai-datasources-elasticsearch-elasticsearch-结构初始化)
- [普通查询计数与分页](#ai-datasources-elasticsearch-普通查询计数与分页)
- [查询能力边界](#ai-datasources-elasticsearch-查询能力边界)
- [原生查询命令](#ai-datasources-elasticsearch-原生查询命令)

<a id="ai-datasources-elasticsearch-elasticsearch-结构初始化"></a>
### Elasticsearch 结构初始化

Elasticsearch 与 JDBC 模块复用 core 的实体扫描和 Schema 配置。默认 `schema-mode=NONE`，不会访问或修改索引；启用时配置：

```yaml
yulinlin:
  elasticsearch:
    url: http://localhost:9200
    log: true
    map-underscore-to-camel-case: true
    schema-mode: CREATE
    schema-packages:
      - com.example.search.entity
    highlight:
      start-tag: "<mark>"
      end-tag: "</mark>"
      max-fragments: 2
      fragment-delimiter: "..."
```

模块使用 Elasticsearch Java Client `9.5.4` 和其默认 `Rest5Client`。`CREATE` 会创建缺失索引和基础 Mapping，并给已有索引补充缺失字段；`VALIDATE` 只检查索引、字段和字段类型，不修改结构。普通字符串映射为 `keyword`，`@JoinField(fullText = true)` 或 `textType = text` 映射为 `text`；复杂 JSON 对象保留 Elasticsearch 动态映射。已存在字段类型不一致时不会强制修改，而是要求手工迁移索引。查询调用 `.highlight(field)` 后使用公共标签与片段数，并按 `fragment-delimiter` 合并返回的多个片段到原字段。

<a id="ai-datasources-elasticsearch-普通查询计数与分页"></a>
### 普通查询计数与分页

普通 `SelectWrapper`、`ModelSelectWrapper.count()` 和 `QueryRequest.count()` 已接通 ES Count API：`CountWrapper` 解析为独立的 `CountRequest`，会话调用原生 `/{index}/_count`，再通过公共 `total` 结果协议返回。不会读取一页 hits 后取数量，也不会使用搜索返回的估算总数。Count API 的文档语义见 [Elasticsearch 官方说明](https://www.elastic.co/docs/api/doc/elasticsearch/operation/operation-count)。

计数复用索引、WHERE 条件、字段映射与显式 ES 字段元数据；忽略页码、每页条数、排序、投影、高亮和行锁标记，不修改原 Wrapper。没有 WHERE 时统计指定索引中的全部文档；必须明确指定索引，不允许缺失或空索引意外变成全库统计。显式索引通配符仍可使用。

在已配置会话和准备好 `people` 索引的项目中：

```java
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.wrapper.impl.SelectWrapper;
import java.util.Map;

var select = new SelectWrapper<>().table("people").page(2, 20);
select.fields().field("status");
select.where().eq("status", "active");
var request = QueryRequest.newInstance(Map.class, select);
request.setSession("elasticsearch");

int total = request.count();       // 所有符合条件的文档数量，不是第二页的条数
var page = request.selectPage();   // 内部自行调用 count，再按原查询执行 search
```

通常只需调用 `count()` 或 `selectPage()` 中的一个；示例连续调用是展示两种入口。未命中缓存时，`selectPage()` 的计数与列表是两次独立请求，不保证并发写入下属于同一快照。计数仍参与已有的查询缓存、执行监听与错误处理；相同条件不同分页共享逻辑计数缓存，已有缓存一致性规则不变。

统一接口仍返回 `Integer`，有效范围是 `0` 至 `2147483647`；超过范围明确抛错，不截断为负数。ES 请求异常原样传播，失败分片或无效负数结果会报错，不把错误当成 0 或缓存不完整总数。框架不会设置提前终止计数的 `terminate_after`。

**分组计数不在本次支持范围。** `GroupWrapper` 的 count（包括依赖该计数的分组分页入口）明确抛出不支持异常：文档总数、当前返回的桶数都不能代替完整分组数，尤其不能忽略 HAVING。原有分组列表查询、普通 select、投影、排序和高亮实现不变。复杂分组总数请使用原生聚合并由业务明确精度和分页语义。

[ES 计数回归测试](../elasticsearch/src/test/java/com/yulinlin/elasticsearch/EsCountTest.java)使用真实 Java Client 和内存模拟传输层，覆盖请求解析、公开 Session count/page、计数边界、分片失败、异常传播、缓存、监听和原查询保持；不连接外部 ES，不能替代真实集群与权限配置的集成验证。

<a id="ai-datasources-elasticsearch-查询能力边界"></a>
### 查询能力边界

框架保留普通字段条件与 `and/or/not` 分组，不提供统一或 ES 专属的 nested 查询入口。`NestedNode`、对应 `NestedParse` 和注册已删除，无兼容开关；使用过这些类的项目需要移除调用并重新编译，各模块使用同一版本。

点路径字段仍作为普通字段解析，例如 `.eq("profile.name", "Alice")` 生成普通 term 条件，不会自动包装为 nested 查询，也不能作为旧 `NestedNode` 的等价替代。条件分组只表示布尔组合，不表示数组元素的关联匹配。

确需 nested 查询时，可以使用下文的[原生查询命令](#ai-datasources-elasticsearch-原生查询命令)（经过 ORM 路由和结果编解码），或直接使用 Elasticsearch 原生客户端并自行维护相应 Mapping 和查询语义；自动配置提供的 `ElasticsearchClient` 仍保留。这类调用直接访问 ES，不经过 ORM 的路由、结果编解码或查询缓存，不能假定享有 Wrapper 的执行行为。本次删除不修改已有索引、Mapping 或文档数据。

<a id="ai-datasources-elasticsearch-原生查询命令"></a>
### 原生查询命令

需要 Wrapper 表达不了的查询（nested、复杂 bool、原生聚合等）时，可以把 ES 请求体写成 JSON，通过 `CommandNode` 交给 ES 会话执行。和 JDBC 的原生 SQL 一样走 `QueryRequest`，经过 ORM 路由、执行日志和结果编解码：

```java
import com.yulinlin.data.core.node.CommandNode;
import com.yulinlin.data.core.parse.ParseType;
import com.yulinlin.data.core.request.QueryRequest;
import java.util.List;
import java.util.Map;

var request = QueryRequest.newInstance(Map.class, CommandNode.of("""
        {"search": "orders-*", "size": 20, "_source": ["id", "status", "amount"],
         "query": {"bool": {"filter": [{"term": {"status": "#{status}"}}, {"terms": {"id": "#{ids}"}}]}},
         "sort": [{"created_at": "desc"}]}""",
        Map.of("status", "paid", "ids", List.of("a1", "a2")), ParseType.select));
request.setSession("elasticsearch");
List<Map> rows = request.selectList();
```

命令是一个 JSON 对象，**必须且只能有一个**操作键，它的值是索引；其余内容原样作为 ES 请求体：

| 操作键 | 请求 | 返回 |
| --- | --- | --- |
| `search` | `/{index}/_search` | 每条命中一行：`_source` 字段，加上 `_id`、`_index`、`_score`，以及 `fields`、高亮（如果请求了） |
| `aggregate` | `/{index}/_search`（一般写 `"size": 0` 和 `aggs`） | 一行：`total`（命中总数）、`aggregations`（ES 原样返回的聚合结果，按聚合名称组织） |
| `count` | `/{index}/_count` | 一行：`count` |
| `mapping` | `/{index}/_mapping` | 每个索引一行：`index`、`mappings`（字段映射）。只读元数据，允许用 `*` 列出全部索引，命令里不能有其他键 |

规则：

- **索引必须写明**，可以是逗号分隔的多个索引或带前缀的通配符（如 `orders-*`）。除 `mapping` 外，不允许 `*`、`_all` 或以 `-` 开头的排除写法。
- **参数**：值恰好是 `"#{名称}"` 的字符串会被替换成参数值。替换发生在 JSON 节点上，而不是文本拼接，所以参数里的引号、括号不会改变查询结构。参数可以是字符串、数字、布尔、null、数组或对象。缺少参数，或传入了命令中没有用到的参数，都会报错。
- **表达式**可以是 JSON 字符串、`Map` 或 Jackson `JsonNode`。
- **只支持查询**。以 `insert`、`update`、`delete` 类型执行会直接拒绝，写入请使用 Wrapper。
- 请求体通过 `elasticsearch-java` 的 `withJson` 解析成类型化请求。字段写错、查询类型不存在时，在发送前报 `ParseException`。
- `QueryRequest.count()` 不支持原生命令，需要计数请使用 `count` 操作键。原生命令不会自动补分页，需要时在请求体里写 `from`、`size`。

[ES 原生命令测试](../elasticsearch/src/test/java/com/yulinlin/elasticsearch/EsCommandTest.java)同样使用内存模拟传输层，覆盖解析、参数替换、注入防护、三种操作和错误输入。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-routing"></a>
<!-- source: doc/datasources/routing.md -->
<a id="ai-datasources-routing-多数据源与默认组"></a>
## 多数据源与默认组

[文档首页](README.md) / [数据源](datasources/README.md)

注册多个数据源，使用 group 或 JoinSession 选择路由。

<a id="ai-datasources-routing-本页导航"></a>
### 本页导航

- [多数据源注册](#ai-datasources-routing-多数据源注册)
- [两个 MySQL 数据源](#ai-datasources-routing-两个-mysql-数据源)
- [MySQL 与 PostgreSQL 共存](#ai-datasources-routing-mysql-与-postgresql-共存)
- [默认会话组](#ai-datasources-routing-默认会话组)

<a id="ai-datasources-routing-多数据源注册"></a>
### 多数据源注册

三个名字不要混用：

| 名称 | 作用 |
| --- | --- |
| DataSource Bean 名 | Spring 注入具体连接池 |
| Session Bean 名 | 容器管理会话对象 |
| group | 框架运行请求时选库 |

工厂 `create(dataSource, group)` 返回已配置的 Session，并继承该工厂所属模块的配置，但不注册路由。把它声明为 EntitySession Bean，core 就会收集到 RouteSession；无需在 Bean 创建方法中反向注入 RouteSession。某个同类 Session 需要独立参数时，可调用 `create(dataSource, group, properties)` 显式覆盖。

<a id="ai-datasources-routing-两个-mysql-数据源"></a>
#### 两个 MySQL 数据源

下面是完整配置类。应用提供 spring.datasource 和 oss.datasource 两套 DataSourceProperties 配置；main 数据源标记 @Primary，使模块默认 mysqlSession 使用它：

```java
package demo.config;

import com.yulinlin.jdbc.session.JdbcSession;
import com.yulinlin.jdbc.session.JdbcSessionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
public class MultiDataSourceConfig {
    @Bean("mainProperties")
    @Primary
    @ConfigurationProperties("spring.datasource")
    public DataSourceProperties mainProperties() { return new DataSourceProperties(); }

    @Bean("dataSource")
    @Primary
    public DataSource mainDataSource(@Qualifier("mainProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean("ossProperties")
    @ConfigurationProperties("oss.datasource")
    public DataSourceProperties ossProperties() { return new DataSourceProperties(); }

    @Bean("ossDataSource")
    public DataSource ossDataSource(@Qualifier("ossProperties") DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().build();
    }

    @Bean("ossSession")
    public JdbcSession ossSession(@Qualifier("mysqlSessionFactory") JdbcSessionFactory factory,
            @Qualifier("ossDataSource") DataSource dataSource) {
        return factory.create(dataSource, "oss");
    }
}
```

Boot 可能因为额外的 DataSource Bean 不再创建原默认源，因此例子明确声明两个池，而不是只声明第二个源。

<a id="ai-datasources-routing-mysql-与-postgresql-共存"></a>
#### MySQL 与 PostgreSQL 共存

模块不检查 JDBC URL。两边自动配置可能注入同一个 @Primary DataSource；默认 group 不同不代表已绑定不同物理库。

以下完整配置类假设 MySQL 的 dataSource 与 PostgreSQL 的 pgDataSource 已正确创建。主会话增加兼容名 jdbcSession，让双方默认会话创建退让；别名 mysqlSession 指向同一个对象：

```java
package demo.config;

import com.yulinlin.jdbc.session.JdbcSession;
import com.yulinlin.jdbc.session.JdbcSessionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
public class MixedSessionConfig {
    @Bean(name = {"jdbcSession", "mysqlSession"})
    public JdbcSession mysqlSession(@Qualifier("mysqlSessionFactory") JdbcSessionFactory factory,
            @Qualifier("dataSource") DataSource dataSource) {
        return factory.create(dataSource, "mysql");
    }

    @Bean("postgresqlSession")
    public JdbcSession postgresqlSession(@Qualifier("postgresqlSessionFactory") JdbcSessionFactory factory,
            @Qualifier("pgDataSource") DataSource dataSource) {
        return factory.create(dataSource, "postgresql");
    }
}
```

MySQL 与 SQLite 共存时，保留原主库配置即可，SQLite 使用内部池和独立 sqlite 组。多个主 DataSource 没有唯一候选时，全部会话显式创建，不任意猜测。

使用容器管理的 JdbcSessionFactory：`create(...)` 返回前已初始化编码器、解析器、代理服务、日志、配置、group 和缓存；未引入缓存实现时使用空缓存，不影响启动。RouteSession 注册时只登记节点，不再补充或覆盖 Session 配置；过滤器只由 RouteSession 执行。不要把手动 `new JdbcSessionFactory(...)` 当成已完成容器注入的工厂。`create(DataSourceProperties, group)` 会新建池，资源所有者仍须负责关闭，不自动等价于独立 DataSource Bean。

<a id="ai-datasources-routing-默认会话组"></a>
### 默认会话组

只注册一个 group 时，无组参数请求自动使用它；有多个 group 时设置应用共享 LoadBalance 的默认组：

```yaml
yulinlin:
  datasource:
    default-group: mysql
```

代码设置的业务方法体片段，loadBalance 为注入的 `com.yulinlin.data.core.loadbalan.LoadBalance`：

```java
loadBalance.setDefaultGroup("mysql");
String configured = loadBalance.getDefaultGroup();
String effective = loadBalance.defaultGroup();
```

getDefaultGroup 返回配置值，defaultGroup 返回实际默认组；单组时配置并非必需。多组未配置或默认组不存在会报错。primary 是普通组名，不自动优先。

路由优先级为：请求显式 group → 方法 `@JoinSession` → Bean 类或 Repository 接口 `@JoinSession` → 模型 `@JoinSession` → 当前普通会话上下文 → 负载均衡默认组。选择方式举例，DemoUser 定义见[最小实体](#ai-orm-entity)：

```java
ModelSelectWrapper.newInstance("oss", DemoUser.class).selectList();
```

也可在 Spring Service、Repository 接口或其方法上使用 `com.yulinlin.data.core.anno.JoinSession("oss")`，必须通过 Spring Bean 调用。方法注解覆盖类或接口注解，内层调用结束后恢复外层路由；框架默认 LoadBalance Bean 会绑定 YAML，自定义 Bean 应自行配置。

单个可用节点直接返回，但仍检查 cluster、正权重和健康状态；同组多节点继续按权重选择。健康缓存不会把离线默认库悄悄切到另一个组。运行时修改默认组或移除资源应协调在途事务。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-config"></a>
<!-- source: doc/datasources/config.md -->
<a id="ai-datasources-config-数据源配置速查"></a>
## 数据源配置速查

[文档首页](README.md) / [数据源](datasources/README.md)

查询配置入口与接入限制，完整示例见各数据库页面。

<a id="ai-datasources-config-本页导航"></a>
### 本页导航

- [配置速查](#ai-datasources-config-配置速查)
- [接入边界与排障](#ai-datasources-config-接入边界与排障)

<a id="ai-datasources-config-配置速查"></a>
### 配置速查

| 配置 | 默认 | 说明 |
| --- | --- | --- |
| yulinlin.datasource.default-group | 未设置 | 单组自动；多组指定默认 |
| yulinlin.data.transaction-log | false | 全局事务诊断；记录嵌套、数据源连接提交/回滚以及 Spring 最终结果，独立于 SQL 日志 |
| yulinlin.monitor.enabled | true | 是否启用数据库操作采集及内置监控接口和页面；关闭后不注册相关 Bean |
| yulinlin.monitor.threshold | 1s | 慢操作明细保留阈值，同时作为 P1–P4 优先级的计算基准；异常始终保留 |
| yulinlin.monitor.max-records | 1000 | 慢操作明细和 SQL 聚合组各自的内存上限；超出后淘汰最早或最久未访问的数据 |
| yulinlin.monitor.username | admin | 内置监控对话框账号 |
| yulinlin.monitor.password | 空 | 内置监控对话框密码；必须显式配置，推荐使用环境变量 |
| yulinlin.`<module>`.log | false | 当前模块 SQL 成功日志；module 为 mysql、postgresql、sqlite 或 h2 |
| yulinlin.`<module>`.map-underscore-to-camel-case | true | 当前模块下划线与驼峰映射 |
| yulinlin.`<module>`.parallel-connections | 4 | 事务外 batch 单次请求的并发连接上限；事务内始终单连接，SQLite 不拆组 |
| yulinlin.`<module>`.execute-batch-size | 256 | 当前模块一次 executeBatch 的行数，不是 commit |
| yulinlin.mysql.schema-mode | NONE | CREATE、VALIDATE 或 NONE；默认不改生产结构 |
| yulinlin.mysql.schema-packages | 空 | MySQL 启动递归扫描包列表 |
| yulinlin.postgresql.schema-mode | NONE | CREATE、VALIDATE 或 NONE；默认不改生产结构 |
| yulinlin.postgresql.schema-packages | 空 | PostgreSQL 启动递归扫描包列表 |
| yulinlin.postgresql.full-text.index-config | jiebacfg | PostgreSQL 建索引、匹配和高亮使用的分词配置 |
| yulinlin.postgresql.full-text.query-config | jiebaqry | PostgreSQL 查询分词配置 |
| yulinlin.postgresql.full-text.max-words/min-words | 40 / 15 | PostgreSQL ts_headline 摘要长度 |
| yulinlin.`<module>`.highlight.start-tag/end-tag | `__HL_START__` / `__HL_END__` | PostgreSQL/Elasticsearch 返回到原字段中的高亮边界 |
| yulinlin.`<module>`.highlight.max-fragments | 2 | 最大高亮片段数，必须大于 0 |
| yulinlin.`<module>`.highlight.fragment-delimiter | `...` | 返回多个片段时的合并文本 |
| yulinlin.sqlite.file | data/local.db | 进程工作目录下的路径 |
| yulinlin.sqlite.group | sqlite | 本地会话组 |
| yulinlin.sqlite.busy-timeout | 5000 ms | 等锁，不是查询超时 |
| yulinlin.sqlite.synchronous | NORMAL | 可选 FULL |
| yulinlin.sqlite.schema-mode | CREATE | CREATE、VALIDATE 或 NONE |
| yulinlin.sqlite.schema-packages | 空 | SQLite 启动递归扫描包列表 |
| yulinlin.h2.file | data/local | 数据库基路径，实际文件追加 .mv.db |
| yulinlin.h2.group | h2 | H2 会话组 |
| yulinlin.h2.username/password | sa / 空 | 内部文件库凭据 |
| yulinlin.h2.mode | MYSQL | 当前唯一支持的兼容模式 |
| yulinlin.h2.connection-timeout | 10s | 连接池取连接等待时间 |
| yulinlin.h2.lock-timeout | 5s | H2 锁等待时间 |
| yulinlin.h2.schema-mode | CREATE | CREATE、VALIDATE 或 NONE |
| yulinlin.h2.schema-packages | 空 | H2 启动递归扫描包列表 |
| yulinlin.h2.auto-server | false | 是否允许多 JVM 打开同一文件 |
| yulinlin.elasticsearch.log | false | Elasticsearch 成功请求日志 |
| yulinlin.elasticsearch.url | http://localhost:9200 | Elasticsearch 服务地址 |
| yulinlin.elasticsearch.map-underscore-to-camel-case | true | Elasticsearch 实体字段命名转换 |
| yulinlin.elasticsearch.schema-mode | NONE | CREATE、VALIDATE 或 NONE |
| yulinlin.elasticsearch.schema-packages | 空 | Elasticsearch 启动递归扫描实体包 |

<a id="ai-datasources-config-接入边界与排障"></a>
### 接入边界与排障

- 单数据源也必须等待容器初始化，不在静态初始化块里查询。所有模块只有配置扫描包并启用相应模式时才处理结构；SQLite/H2 默认模式为 CREATE，MySQL/PostgreSQL/Elasticsearch 默认为 NONE。未扫描的结构由业务迁移工具准备。
- 不把独立库无意注册为同组节点；同组是负载均衡，不是覆盖注册。
- 一次 ORM 事务可以访问多个 JDBC 数据源组，每组固定一个 master 节点、一条连接，提交逐个进行（不是两阶段提交）；ES 在事务内直接执行。详细规则见[多数据源事务](#ai-relations-transactions-多数据源)。
- 未发现会话：检查数据库模块、自动配置 imports、DataSource 候选、Session Bean 和 group。
- 表或字段不存在：核对实际建表、JoinField 映射和实体基类继承字段。
- PostgreSQL 报 MySQL 函数错误：检查是否使用了 mysqlSessionFactory 或原始 MySQL SQL。
- SQLite 原生库在 JDK 25 下可能提示 native-access 警告；部署时按实际环境配置 JVM 原生访问权限，不把警告当成数据库初始化成功的证明。
- H2 表已存在但字段报不兼容：框架不会迁移旧结构，手动迁移后重启或重建 Session；不要直接删除正在使用的 .mv.db 文件。

内部 Session 创建与扩展规则见 [内部维护](internal/README.md)。

---

下一步：返回[数据源主题目录](datasources/README.md)按需选择相关专题。

---

<a id="ai-orm-entity"></a>
<!-- source: doc/orm/entity.md -->
<a id="ai-orm-entity-实体映射与最小模型"></a>
## 实体映射与最小模型

[文档首页](README.md) / [ORM 开发](orm/README.md)

定义 DemoUser，后续 CRUD 示例沿用这个模型。

<a id="ai-orm-entity-本页导航"></a>
### 本页导航

- [最小实体和配套表](#ai-orm-entity-最小实体和配套表)

<a id="ai-orm-entity-最小实体和配套表"></a>
### 最小实体和配套表

以下完整类放在 `demo/domain/DemoUser.java`，提供无参构造和 getter/setter。IdEntity 提供 String 主键及插入前的应用侧 ID 生成。

```java
package demo.domain;

import com.yulinlin.common.domain.IdEntity;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinWhere;

@JoinTable(value = "ai_demo_user", autoSchema = true)
public class DemoUser extends IdEntity<DemoUser> {
    @JoinField(name = "user_name")
    @JoinWhere
    private String username;

    @JoinField
    @JoinWhere
    private Integer status;

    public DemoUser() { }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
```

MySQL/PostgreSQL/SQLite/H2 若已按[Schema 专题](#ai-datasources-schema)配置启动扫描，DemoUser 由应用启动阶段创建/校验；否则必须提前准备。下列 DDL 只在自己的示例数据库执行，不把它当作生产迁移脚本：

```sql
CREATE TABLE ai_demo_user (
    id VARCHAR(32) NOT NULL PRIMARY KEY,
    user_name VARCHAR(100),
    status INT
);
```

SuperEntity 在 IdEntity 上增加 crtTime、uptTime 和填充逻辑，使用它时表必须有对应列。非持久化属性显式用 `@JoinField(exist = false)`，不能依赖“没有注解就一定忽略”。

| 注解 | 用途 |
| --- | --- |
| JoinTable | 表或 SQL JOIN 映射；autoSchema 默认 false，只有完整结构实体明确设为 true 才参与启动 Schema |
| JoinField(name = "...") | Java 属性与列名映射 |
| JoinField(textLength = 120) | 自动 Schema 的 VARCHAR 字符上限；字符串主键默认 32，显式长度按注解，仍受数据库限制 |
| JoinField(textType = TextTypeEnum.text) | 自动 Schema 使用大文本；不能作为主键或框架声明索引 |
| JoinField(description = "...") | 列用途说明；MySQL/PostgreSQL/H2 新表或新列写入注释，SQLite 不落库 |
| JoinField(fullText = true) | PostgreSQL 为该文本列维护 pg_jieba GIN 全文索引；其他数据库忽略 |
| JoinField(exist = false) | 排除非数据库列 |
| JoinField(update = false) | 排除更新字段 |
| JoinMeta(primaryKey = true) | 主键元信息；不是 JoinPrimary |
| JoinIndex(fields = {...}) | MySQL/PostgreSQL/H2/SQLite 启动维护普通或唯一联合索引；字段写 Java 属性名 |
| JoinWhere | 对象属性有值时参与条件 |
| JoinField(version = true) | 版本字段；具体支持路径按代理与实际更新实现核对 |

自定义主键建议同时声明 JoinField、JoinMeta、JoinWhere。重命名主键列时要检查删除、部分更新等实际映射，不仅查看 SELECT SQL。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-crud"></a>
<!-- source: doc/orm/crud.md -->
<a id="ai-orm-crud-插入更新与删除"></a>
## 插入、更新与删除

[文档首页](README.md) / [ORM 开发](orm/README.md)

完整 CRUD Service，以及写入和查询缓存的交互。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-crud-本页导航"></a>
### 本页导航

- [CRUD 完整服务](#ai-orm-crud-crud-完整服务)
- [新增用法](#ai-orm-crud-新增用法)
- [更新用法](#ai-orm-crud-更新用法)
- [删除用法](#ai-orm-crud-删除用法)
- [写操作与查询缓存](#ai-orm-crud-写操作与查询缓存)

<a id="ai-orm-crud-crud-完整服务"></a>
### CRUD 完整服务

下面完整 Service 使用 mysql 组。对应表已存在、容器已初始化；通过 Spring 代理调用带事务的方法：

```java
package demo.service;

import demo.domain.DemoUser;
import com.yulinlin.common.model.ModelSelectWrapper;
import com.yulinlin.common.model.ModelInsertWrapper;
import com.yulinlin.common.model.ModelUpdateWrapper;
import com.yulinlin.common.model.ModelDeleteWrapper;
import com.yulinlin.data.lang.util.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DemoUserService {
    public DemoUser findById(String id) {
        requireId(id);
        return ModelSelectWrapper.newInstance("mysql", DemoUser.class)
                .eq("id", id).selectOne();
    }

    public Page<DemoUser> page(int page, int size) {
        if (page < 1 || size < 1 || size > 200) throw new IllegalArgumentException("Invalid page");
        return ModelSelectWrapper.newInstance("mysql", DemoUser.class)
                .eq("status", 1).orderByDesc("id").selectPage(page, size);
    }

    @Transactional
    public String create(String username) {
        if (username == null || username.isBlank()) throw new IllegalArgumentException("username is required");
        DemoUser user = new DemoUser();
        user.setUsername(username);
        user.setStatus(1);
        ModelInsertWrapper.newInstance("mysql", user).execute();
        return user.getId();
    }

    @Transactional
    public int changeStatus(String id, int status) {
        requireId(id);
        DemoUser patch = new DemoUser();
        patch.setId(id);
        patch.setStatus(status);
        return ModelUpdateWrapper.newInstance("mysql", patch).execute();
    }

    @Transactional
    public int delete(String id) {
        requireId(id);
        return ModelDeleteWrapper.newInstance("mysql", DemoUser.class).eq("id", id).execute();
    }

    private static void requireId(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
    }
}
```

实体也提供 `createSelectWrapper()`、`createInsertWrapper()`、`createUpdateWrapper()`、`createDeleteWrapper()`。不指定组的入口遵循全局默认组选取；多组时不要靠注册顺序。

<a id="ai-orm-crud-新增用法"></a>
#### 新增用法

以下新增、更新和删除代码均为业务方法体片段，`List` 使用 `java.util.List`，实体沿用上文 DemoUser。

单条新增直接传实体；IdEntity 会在插入前生成 ID，execute 返回数据库报告的影响行数：

```java
DemoUser user = new DemoUser();
user.setUsername("alice");
user.setStatus(1);

int affected = ModelInsertWrapper.newInstance("mysql", user).execute();
String generatedId = user.getId();
```

同一批数据传集合，默认复用 JDBC batch；是否使用多连接由调用方显式决定：

```java
List<DemoUser> users = List.of(firstUser, secondUser);
int affected = ModelInsertWrapper.newInstance("mysql", users).execute();
```

大批量才考虑 `.batch()`；连接数量、提交大小和原子性限制见[批量与多连接写入](#ai-write-sync-batch-批量与多连接写入)。

<a id="ai-orm-crud-更新用法"></a>
#### 更新用法

对象更新适合“按主键修改非 null 字段”。主键生成 WHERE，其他非 null、可更新字段生成 SET：

```java
DemoUser patch = new DemoUser();
patch.setId(id);
patch.setStatus(2);

int affected = ModelUpdateWrapper.newInstance("mysql", patch).execute();
if (affected != 1) throw new IllegalStateException("User does not exist: " + id);
```

需要明确控制 SET 和 WHERE 时，以实体类型创建 Wrapper：

```java
int affected = ModelUpdateWrapper.newInstance("mysql", DemoUser.class)
        .field("status", 2)
        .eq("id", id)
        .execute();
```

数值字段支持原子增减；下面只是语法示例，status 必须确实适合做数值累加：

```java
int affected = ModelUpdateWrapper.newInstance("mysql", DemoUser.class)
        .inc("status", 1)
        .eq("id", id)
        .execute();

int restored = ModelUpdateWrapper.newInstance("mysql", DemoUser.class)
        .dec("status", 1)
        .eq("id", id)
        .execute();
```

`inc/dec` 的 `Money`、`Coin` 参数会经过 ORM 编码器转换为存储单位：例如 `Money.of(12.5)` 对数据库加减 `1250`，`Coin.of(12.5)` 对数据库加减 `125`，无需业务先调用 `encode()`。普通数字按数据库存储单位处理，例如传入 `1L` 就只加减 `1`，不会根据字段类型自动放大。

普通数字和 `BigDecimal` 保留数字参数，`BigInteger` 精确转换为 `BigDecimal`；`AtomicInteger/AtomicLong/LongAdder/DoubleAdder` 在 SQL 参数生成时取值。其他自定义 `Number` 使用已注册的编码器，编码结果必须是 JDBC 支持的数字，否则在执行 SQL 前报错。此规则针对普通更新 Wrapper，不改变 [EntityCounter](#ai-write-sync-counter) 的独立类型限制，也不会自动迁移现有数据库列类型。

集合更新会为每个对象建立更新节点。每个对象都应携带完整非空主键，只设置真正需要修改的字段：

```java
DemoUser first = new DemoUser();
first.setId("user-1");
first.setStatus(1);

DemoUser second = new DemoUser();
second.setId("user-2");
second.setStatus(2);

int affected = ModelUpdateWrapper.newInstance("mysql", List.of(first, second)).execute();
```

普通对象更新、自动更新代理和显式 `.field(name, null)` 都跳过 null；它们不能把数据库列清成 NULL。需要清空字段时使用参数化的[自定义写入](#ai-orm-raw-sql-自定义写入)。`@JoinField(update = false)` 字段不参与对象更新；version 字段按当前值加入条件并递增，仍应检查影响行数判断并发冲突。

<a id="ai-orm-crud-删除用法"></a>
#### 删除用法

按实体主键删除时，只设置主键即可：

```java
DemoUser key = new DemoUser();
key.setId(id);
int affected = ModelDeleteWrapper.newInstance("mysql", key).execute();
```

按条件删除可以直接使用属性名或 Lambda 条件：

```java
int affected = ModelDeleteWrapper.newInstance("mysql", DemoUser.class)
        .eq("id", id)
        .execute();
```

按主键集合删除前必须处理空集合：

```java
public int deleteByIds(List<String> ids) {
    if (ids == null || ids.isEmpty()) return 0;
    return ModelDeleteWrapper.newInstance("mysql", DemoUser.class)
            .in("id", ids)
            .execute();
}
```

也可以传入只包含主键的实体集合，生成多条删除节点：

```java
DemoUser first = new DemoUser();
first.setId("user-1");
DemoUser second = new DemoUser();
second.setId("user-2");

int affected = ModelDeleteWrapper.newInstance("mysql", List.of(first, second)).execute();
```

框架不默认拦截全表写入。`ModelDeleteWrapper.newInstance("mysql", DemoUser.class).execute()` 没有 WHERE，带 SET 但没有 WHERE 的更新也可能影响整表；业务入口必须先校验主键、集合和条件。execute 返回影响行数，单条更新/删除通常应检查是否为 1。

<a id="ai-orm-crud-写操作与查询缓存"></a>
#### 写操作与查询缓存

新增、更新和删除在数据库提交成功后，默认清理本次写入涉及的查询缓存 namespace。全局默认值如下：

```yaml
yulinlin:
  cache:
    clear-on-write: true
```

单次写操作可以覆盖全局配置；`clearCache`只控制 ORM 查询缓存，不会删除通过 `CacheClient` 保存的业务缓存：

```java
int affected = ModelUpdateWrapper.newInstance("mysql", patch)
        .clearCache(false) // 本次写入不清理查询缓存；未调用时继承全局配置
        .execute();
```

写 Wrapper 只提供 `clearCache(boolean)`，不再提供写操作版 `cache(...)`、`invalidate(...)` 或 `invalidateAll()`。一般业务保留默认 `true`；只有明确接受数据在 TTL 内短暂陈旧时才关闭。回滚或执行失败不清理缓存。`clear-on-write` 属于可选缓存 Provider；未引入 `cache-caffeine`、`cache-ehcache` 或 `cache-redis` 时不会启用该配置，写路径也不会解析失效 namespace。详细规则见[查询缓存专题](#ai-cache-invalidation-失效和一致性)。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-query"></a>
<!-- source: doc/orm/query.md -->
<a id="ai-orm-query-查询条件分页与结果"></a>
## 查询条件、分页与结果

[文档首页](README.md) / [ORM 开发](orm/README.md)

使用 Wrapper 与查询条件对象构建页面查询。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-query-本页导航"></a>
### 本页导航

- [查询条件与结果组织](#ai-orm-query-查询条件与结果组织)
- [条件接口与回调类型](#ai-orm-query-条件接口与回调类型)
- [底层 Wrapper 与工厂](#ai-orm-query-底层-wrapper-与工厂)
- [大结果集逐条消费](#ai-orm-query-大结果集逐条消费)
- [计数与分页总数](#ai-orm-query-计数与分页总数)
- [查看执行计划](#ai-orm-query-查看执行计划)
- [查询条件对象](#ai-orm-query-查询条件对象)

<a id="ai-orm-query-查询条件与结果组织"></a>
### 查询条件与结果组织

以下为业务方法体片段，所用 DemoUser 已在上文定义：

```java
var query = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
        .eq(DemoUser::getStatus, 1)
        .like(DemoUser::getUsername, "alice")
        .in("id", java.util.List.of("1", "2"))
        .orderByAsc("username");
var users = query.selectList();
```

| 入口 | 行为 |
| --- | --- |
| eq / ne / gt / gte / lt / lte | 比较条件，可用属性字符串或 Lambda |
| like / likeRight | 模糊条件 |
| match | 全文匹配；PostgreSQL 的 fullText 字段使用分词索引，其他 SQL 数据源退化为包含式 LIKE |
| in | 集合条件 |
| between | 范围；字符串字段与列类型的排序规则需要一致 |
| isNull | SQL NULL 条件 |
| and / not / where | 条件组合；按实际 Wrapper 接口使用 |
| selectOne | 无结果返回 null；取第一条，不自动保证唯一 |
| selectList / count | 列表 / 计数 |
| selectEach(consumer) | H2、MySQL、PG 的普通查询逐条消费；返回 long 类型的成功消费条数，不查询总数 |
| selectPage(page, size) | 数据库分页，调用前校验页码和大小 |
| useIndex("idx_name", ...) | 仅 H2 生效，支持普通/分组查询、分页及派生 count；MySQL、PostgreSQL 等其他后端忽略合法提示、不报不支持错误，继续由数据库自动选择索引，详见 [H2 索引提示](#ai-datasources-h2-单次查询索引提示) |
| explain() / explainCount() | H2、MySQL、PG 的普通 EXPLAIN：分别查看当前查询和派生 count 的原生计划，详见[查看执行计划](#ai-orm-query-查看执行计划) |
| selectByMap("id") | Java 端索引，重复键由后项覆盖 |
| selectByGroup("status") | Java 端组织结果，不是 SQL GROUP BY |

<a id="ai-orm-query-条件接口与回调类型"></a>
### 条件接口与回调类型

条件接口现在只保留实体类型：`IConditionWrapper<E>`。比较条件、布尔组合及 `meta(...)` 都返回条件接口，可以继续链式调用；无需再传自身类型 `R`。内置实现为 `ConditionManager<E>`，扩展基类为 `AbstractConditionWrapper<E>`。

```java
import com.yulinlin.data.core.wrapper.IConditionWrapper;
import com.yulinlin.data.core.wrapper.impl.ConditionManager;
import java.util.function.Consumer;

IConditionWrapper<DemoUser> active = new ConditionManager<DemoUser>()
        .eq(DemoUser::getStatus, 1);
Consumer<IConditionWrapper<DemoUser>> names = c -> c.or(or -> or
        .eq(DemoUser::getUsername, "alice")
        .eq(DemoUser::getUsername, "bob"));

var users = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
        .and(active)
        .where(names)
        .orderByAsc("username")
        .selectList();
```

Model 层也只保留实体泛型 `E`：`ModelConditionWrapper<E>`、各 `BaseModel...Wrapper<E>` 和各 `Model...Wrapper<E>` 都不再暴露条件实现类型 `W` 或自身类型 `R`。通过普通方法覆写返回具体 Wrapper，查询条件后仍可调用 `selectList()`／`selectPage()`／`exist()`，更新和删除条件后仍可调用 `execute()`；条件构建和执行逻辑仍复用基类。

```java
ModelSelectWrapper<DemoUser> query = ModelSelectWrapper.newInstance(DemoUser.class)
        .eq(DemoUser::getStatus, 1)
        .orderBy(order -> order.orderByAsc("username"))
        .page(1, 15);
boolean exists = query.exist();
```

`where`、`and`、`or`、`not` 和分组 `having` 的 Model 回调统一接收 `IConditionWrapper<E>`；底层 Wrapper 的 `where`／`having` 也支持复用这个接口类型的消费者。Model 查询的排序回调接收 `BaseModelSelectWrapper<E>`；`apply` 回调接收 `ISelectWrapper<E>` 或 `IGroupWrapper<E>`，查询 `fieldMeta` 接收 `IAsFieldListWrapper<E>`，不要求调用方指定具体实现类型。

布尔条件语义保持原样：条件接口的无参 `and()`／`or()`／`not()` 返回新建子组；消费者重载返回父条件，便于继续追加同级条件。`and(已有条件)` 合并已有条件树，可以接收 `IConditionWrapper<?>`；Lambda 属性方法仍按实体 `E` 检查类型。`struct()` 和 `meta(...)` 的作用不变。

这是源码 API 调整，显式声明 `IConditionWrapper<E, R>` 的代码需改为 `IConditionWrapper<E>`，`AbstractConditionWrapper<E, R>` 改为 `AbstractConditionWrapper<E>`；回调中的具体实现类型改为条件接口。不要将 `new ConditionManager<E>().eq(...)` 的结果赋给 `ConditionManager<E>`，应使用 `IConditionWrapper<E>` 接收。自定义实现和依赖框架的模块需要重新编译，不提供旧泛型形式的兼容入口。

Model 调用方的迁移：`ModelSelectWrapper<E, W>`（以及 Group／Update／Delete）改为 `ModelSelectWrapper<E>`；`BaseModel...Wrapper<E, W, R>` 改为 `BaseModel...Wrapper<E>`，插入基类的 `<E, R>` 同样改为 `<E>`。显式工厂调用 `ModelSelectWrapper.<E, W>newInstance(...)` 改为 `ModelSelectWrapper.<E>newInstance(...)`，通常直接省略显式类型参数即可。自定义子类若新增专有链式方法，可自行覆写所需方法并返回子类类型。

<a id="ai-orm-query-底层-wrapper-与工厂"></a>
### 底层 Wrapper 与工厂

底层查询、分组、插入、更新、删除接口统一为 `ISelectWrapper<E>`、`IGroupWrapper<E>`、`IInsertWrapper<E>`、`IUpdateWrapper<E>`、`IDeleteWrapper<E>`。字段、更新字段、投影、指标和聚合组件同样只保留实体类型 `E`，不再让调用方传入 `R / W / C / U / M / A` 等实现类型。对应抽象实现和内置具体实现也只保留 `E`。

```java
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.ISelectWrapper;
import com.yulinlin.data.core.wrapper.IUpdateWrapper;

var factory = SessionUtil.route().getWrapperFactory();
ISelectWrapper<DemoUser> select = factory.<DemoUser>createSelectWrapper()
        .table("ai_demo_user")
        .fields(fields -> fields.field("id").field(DemoUser::getUsername, "username"))
        .where(where -> where.eq(DemoUser::getStatus, 1))
        .orderByAsc("id")
        .page(1, 15);

IUpdateWrapper<DemoUser> update = factory.<DemoUser>createUpdateWrapper()
        .table("ai_demo_user")
        .fields(fields -> fields.field(DemoUser::getUsername, "alice")
                .inc("status", 1))
        .where(where -> where.eq("id", "1"));
```

这些操作只构建请求，执行仍使用 `QueryRequest`／`ExecuteRequest`／`RouteSession`；业务 CRUD 优先使用 Model Wrapper。无参工厂不能从模型推断 `E`，连续调用 Lambda 属性方法时请像上例显式写 `<DemoUser>`。

| 回调或子组件 | 类型与链式行为 |
| --- | --- |
| `where`、`having`、`left`／`right`／`inner` 的条件 | `IConditionWrapper<E>`；无参访问和关联入口返回条件，消费者重载返回所属查询 |
| 查询 `join` / 分组 `join` | `Consumer<ISelectWrapper<E>>` / `Consumer<IGroupWrapper<E>>`；执行后返回所属查询 |
| 查询 `fields`、Model `fieldMeta` | `IAsFieldListWrapper<E>`，支持字段、别名、高亮和元数据 |
| 插入 `fields` | `IInsertFieldsWrapper<E>`，支持 `.meta(...).field(...)` |
| 更新 `fields` | `IUpdateFieldsWrapper<E>`，支持 `.field(...).inc(...).dec(...)`，不会退回普通字段接口 |
| 分组 `metrics()`、`aggregations()` | `IMetricsWrapper<E>`、`IAggregationsWrapper<E>`，返回对应子组件，继续链式配置 |

共用能力接口保留简单返回类型参数，例如 `ITableWrapper<R>`、`IPageWrapper<R>`、`ISortWrapper<E, R>`、`IWhereWrapper<E, R>`、`IHavingWrapper<E, R>`、`IJoinWrapper<E, R>` 和 `IMetaNode<R>`。这里的 `R` 只表示所属 Wrapper 的返回类型，不再要求递归泛型约束。内置具体类用协变返回保留 `SelectWrapper<E>` 等具体类型；元数据、字段构建和请求复制仍复用原逻辑，此次不改变复制的深浅或支持范围。

迁移时将旧的 `ISelectWrapper<E, R, W, C>` 等操作接口改为仅 `<E>`，字段和指标接口的 `<E, R>` 同样改为 `<E>`。工厂显式类型参数只传实体；回调中的具体实现声明改为上表的接口类型。公共接口不再承诺返回某个指定的条件／字段实现，但仍支持注册自定义 Wrapper 工厂、继承抽象实现及覆写组件创建方法。依赖实现专有方法的代码需通过业务自定义入口调用；自定义子类需要自己的链式返回类型时覆写相应方法。升级后需重新编译调用方和自定义实现。

传入已有条件的查询重载 `select.where(condition)` 会把条件加入查询，保留原条件树；已修复旧实现把传入条件加入自身、形成循环引用的问题。分组、更新、删除的既有条件组合／替换语义保持原样。

<a id="ai-orm-query-大结果集逐条消费"></a>
### 大结果集逐条消费

`ModelSelectWrapper`、`QueryRequest` 和 `RouteSession` 提供 `selectEach`。底层 `EntitySession` 是数据源实现协议，业务仍通过 Wrapper／RouteSession 调用。当前支持 H2、MySQL、PostgreSQL 的普通查询及原生查询 SQL；分组 Wrapper 和其他数据源明确报不支持，不退回全量 List。

```java
long consumed = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
        .eq("status", 1)
        .orderByAsc("id")
        .selectEach(user -> {
            // 当前线程中逐条处理，例如计算统计值、写入导出文件。
            System.out.println(user.getUsername());
        });
```

也可使用原生 SQL；参数仍走现有绑定和编解码，不拼接值：

```java
var request = QueryRequest.newInstance(
        "select id, username from ai_demo_user where status = #{status} order by id",
        java.util.Map.of("status", 1), DemoUser.class);
request.setSession("mysql");
long consumed = request.selectEach(user -> System.out.println(user.getUsername()));
```

- 边读取、边解码为新的普通实体／DTO、边调用消费者，不先构造完整 List。同步执行，消费者返回后才处理下一行；方法在全部消费结束后返回成功条数，空结果为 0，不额外执行 COUNT。
- 条件、字段投影、排序、显式分页和 useIndex 保持原语义；没有分页时读取整个结果集。需要稳定顺序时显式排序，框架不改写为多次分页查询，也不自动重试已经交付过的行。
- 不读取或写入查询缓存。显式 `.cache()`（含 CACHE_ONLY／REFRESH）报错，改用 `.cache(false)`；没有缓存也不需要额外配置。
- 不调用关联增强，不创建懒加载／自动更新代理。仅映射查询返回的字段，关联字段保留模型默认值；对普通对象的修改不会自动写库。忽略全局／注解作用域的自动更新默认值，显式 `.autoUpdate(true)` 报错，使用 `.autoUpdate(false)`。不会修改请求选项，后续 `selectList` 仍按原配置执行。
- RouteSession 保留 `IQueryFilter.beforeQuery` 与最终数据源路由；逐条解码后执行和列表共用的 `afterRow`，再交给消费者。默认 `InitFilter` 会对每个实现 `IInitEvent` 的实体调用一次 `init()`；内置 `TableLogicFilter` 继续在 SQL 中添加逻辑删除条件。查询过滤器默认支持，依赖关联或额外 SQL 时可通过 supportsSelectEach 返回 false，读取前即拒绝执行。纯写入过滤器不参与查询；见[流式查询与过滤器](#ai-orm-filters-流式查询与过滤器)。
- 消费者、`afterRow` 和 `init()` 中都不能重入当前 RouteSession 的 ORM 查询、写入或事务操作；直接重入当前 JDBC Session 也会被拒绝。主结果集尚未关闭，不能在回调里查询关联、提交事务或开启嵌套事务。需要写库时在消费结束后另行处理，或显式设计独立的分批业务流程。
- 已开启 ORM 事务时复用事务连接，不自行提交／回滚外层事务；消费者异常会原样向外传播，关闭结果集和语句并归还连接借用权，由现有事务边界决定业务回滚。已执行的消费者副作用不会自动撤销。事务外关闭本次取得的连接。
- 复用原有 SQL 日志、慢查询阈值和执行监听器；成功或失败各记录一次执行。此入口的耗时包含读取、解码和消费者处理时间，不能直接当成纯数据库耗时。

三种 JDBC 适配的资源处理：

| 数据源 | selectEach 读取方式 |
| --- | --- |
| H2 | 前向、只读 ResultSet，fetchSize 提示 1000；ORM 不保留完整结果，H2 内部是否物化由执行计划决定 |
| MySQL | Connector/J 前向、只读 ResultSet，fetchSize 使用驱动逐行读取标记，不要求修改 JDBC URL |
| PostgreSQL | 前向、只读 ResultSet，fetchSize 为 1000；事务外临时关闭自动提交，读取结束后回滚只读查询事务并恢复原自动提交状态，再归还连接；已有 ORM 事务不做这段提交／回滚 |

这些设置仅作用于 `selectEach` 的语句／连接生命周期，`selectList` 的语句设置、整结果缓存、关联和代理保持原样；对象后置增强统一使用 `afterRow`。驱动前提参见 [MySQL 流式读取](https://dev.mysql.com/doc/connector-j/en/connector-j-reference-implementation-notes.html)、[PG 游标读取](https://jdbc.postgresql.org/documentation/query/)。

消费者保存所有对象仍会占用大量内存。数据库排序、聚合及驱动缓冲也可能占用资源，流式消费不保证总耗时更短或立即取得第一行。普通原生 SQL 的可执行内容仍由业务负责；不要传多条语句或把写入命令当成查询。

测试覆盖逐行交付顺序、共享读取与解码、空结果、日期／NULL、参数绑定、分页／索引、异常资源释放、过滤器、事务复用、关联与列表行为回归。MySQL／PG 驱动调用协议有无外部库测试，另有可选真实服务器验证：

```text
mvn -pl h2,mysql,postgresql -am test -Dtest=JdbcSelectEachTest,H2SelectEachTest,MysqlSelectEachTest,PostgresqlSelectEachTest -Dsurefire.failIfNoSpecifiedTests=false
```

真实 MySQL 测试使用 `-Dmysql.test.url=... -Dmysql.test.user=...` 和环境变量 `MYSQL_TEST_PASSWORD`；真实 PG 使用 `-Dpg.test.url=... -Dpg.test.user=...` 和 `PG_TEST_PASSWORD`。未提供 URL 时跳过对应真实服务器用例；这些 selectEach 用例只运行查询，不建表或修改数据。

<a id="ai-orm-query-计数与分页总数"></a>
#### 计数与分页总数

JDBC 普通查询的 `count()` 和 `selectPage()` 总数直接使用 `COUNT(1)`，保留原来的 FROM、JOIN/ON 和 WHERE，不再额外包装一层 `SELECT 1` 子查询。例如对 DemoUser 按状态计数，SQL 结构如下（省略方言的标识符引号）：

```sql
SELECT COUNT(1) AS total FROM ai_demo_user WHERE status = ?
```

统计的是满足条件的结果行数：投影字段为 NULL 的行也计入；JOIN 产生的重复行照常计入，不自动按实体主键去重。没有匹配行返回 0。列表的投影、ORDER BY、分页和行锁不带入 count；调用 count 不修改原查询，随后仍可正常查询列表。参数仍按原顺序绑定，原有请求复制、计数缓存和 SQL 日志规则保持不变。

分组查询的 `count()` 统计通过 HAVING 的分组数，继续保留子查询、分组表达式与聚合指标。例如按状态分组并筛选人数的结构为：

```sql
SELECT COUNT(1) AS total FROM (
    SELECT status, COUNT(1) AS users
    FROM ai_demo_user
    GROUP BY status
    HAVING COUNT(1) > ?
) temp
```

分组 count 同样不带列表的排序和分页。`explainCount()` 复用同一计数解析：普通查询解释直接 COUNT，分组查询解释保留子查询的 COUNT；执行计划与实际计数 SQL 保持一致。这是 SQL 生成的局部简化，实际性能取决于数据库的执行计划。

<a id="ai-orm-query-查看执行计划"></a>
#### 查看执行计划

`ModelSelectWrapper`、`ModelGroupWrapper` 和 `QueryRequest` 提供 `explain()`、`explainCount()`，返回 `List<Map<String, Object>>`。**H2、MySQL、PostgreSQL 支持这两个入口，均只发送普通 `EXPLAIN`，不启用 `ANALYZE`。** 其他内置后端明确报不支持，不会回退执行原查询。

下面沿用 [DemoUser 模型](#ai-orm-entity)；把组名改为 `h2` 或 `postgresql` 即可查看对应数据源的计划：

```java
import com.yulinlin.common.model.ModelSelectWrapper;
import demo.domain.DemoUser;
import java.util.List;
import java.util.Map;

var query = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
        .eq("status", 1)
        .orderByAsc("id")
        .page(2, 20);

List<Map<String, Object>> listPlan = query.explain();
List<Map<String, Object>> countPlan = query.explainCount();
```

两个调用分别发送一条诊断命令，可以独立使用：

| 方法 | 查看哪条 SQL | 保留的查询内容 |
| --- | --- | --- |
| `explain()` | 当前列表或分组查询 | 字段映射、WHERE、JOIN、GROUP BY、HAVING、排序和已设置的分页 |
| `explainCount()` | 与 `count()` / `selectPage()` 相同的计数 SQL | 普通查询直接 COUNT，保留 FROM、JOIN/ON、WHERE；分组查询保留子查询及 GROUP BY/HAVING、统计分组数；不带原列表的排序和分页 |

`count()` 返回总数，`explainCount()` 返回计算该总数的计划。`explain()` 不自动执行分页 count；查看分页的两条 SQL 时分别调用两个入口。已经包装为 `CountWrapper` 的请求不会再叠加一层 count。诊断不会把原请求改成 EXPLAIN，请求随后仍可正常调用 `selectList()`、`count()` 等。

返回值保留数据库报告的列标签、行顺序、JDBC `getObject` 值及 NULL。H2 通常返回 `PLAN` / `plan` 文本列，PG 普通格式通常返回多行 `QUERY PLAN`；MySQL 结果受服务器默认 EXPLAIN 格式影响。框架不统一扫描量、成本或计划树，不对计划应用实体映射或日期/金额等业务解码。

执行流程复用数据源路由、事务中的节点/连接选择、查询前 `IFilterManager.before`、字段映射、root 参数编码和参数绑定。过滤器替换请求后，诊断使用替换后的条件；H2 的 `useIndex` 保留在计划 SQL 中，MySQL、PG 仍忽略它。计划是诊断数据，不经过业务结果 `IFilterManager.after`、实体代理、懒加载或自动更新，也不要求因实体自动更新而额外开启事务。

每次调用直接读取数据库计划，**绕过 ORM 查询缓存**，即使原请求设置了 `.cache()`；原请求的缓存选项保持不变。SQL 日志、慢 SQL 监控和执行监听记录实际的 `EXPLAIN ...`，操作类型为 `explain`。日志参数展示仍遵循原有配置。

这两个便利入口接受内置 SelectWrapper / GroupWrapper 及其 CountWrapper；不自动包装原生 CommandNode、写操作或自定义 Wrapper。需要解释原生 SQL 时，直接通过[原生 SQL 入口](#ai-orm-raw-sql)显式编写普通 EXPLAIN 并使用参数绑定。数据库权限、缺失索引等错误正常传播。普通 EXPLAIN 提供计划，不代表实测耗时或实际扫描量；`EXPLAIN ANALYZE` 会执行被分析语句，不在本接口范围内。

<a id="ai-orm-query-查询条件对象"></a>
#### 查询条件对象

业务页面查询优先定义 `XxxPo extends PagePo`，在子类业务字段上声明 `@JoinWhere`，一次复用条件、分页与排序。完整的 `PayChannelPo`、Controller 和 `ISuperService.page(po)`示例见[Common 业务开发：页面查询对象](#ai-practice-models-页面查询对象pagepo--joinwhere)。本节只解释对象条件如何转换为 WHERE，也适用于不分页的独立查询 DTO。

直接把实体作为查询条件：

```java
DemoUser filter = new DemoUser();
filter.setStatus(1); // 因为字段有 JoinWhere，参与条件。
var users = ModelSelectWrapper.newInstance("mysql", filter).selectList();
```

实体类型和查询参数也可以分开。推荐 Controller 接收独立查询 DTO，再把它作为第三个参数传入：

```java
package demo.query;

import com.yulinlin.data.core.anno.ConditionEnum;
import com.yulinlin.data.core.anno.JoinWhere;
import lombok.Data;

import java.util.List;

@Data
public class UserQuery {
    @JoinWhere(name = "id", condition = ConditionEnum.in)
    private List<String> ids;

    @JoinWhere(name = "username", condition = ConditionEnum.like)
    private String keyword;

    @JoinWhere(name = "status", condition = ConditionEnum.between)
    private List<Integer> statusRange;
}
```

```java
UserQuery condition = new UserQuery();
condition.setIds(List.of("user-1", "user-2"));
condition.setKeyword("alice");
condition.setStatusRange(List.of(1, 3));

List<DemoUser> users = ModelSelectWrapper
        .newInstance("mysql", DemoUser.class, condition)
        .orderByDesc("crtTime")
        .selectList();
```

这里 `DemoUser.class` 决定查询表、返回字段和结果类型，`condition` 只负责生成 WHERE。查询 DTO 不需要 `@JoinTable`，但必须提供可读取的 getter。`@JoinWhere.name` 写目标实体的 Java 属性名；省略时使用查询 DTO 自己的属性名。`condition` 可使用 `eq/ne/gt/gte/lt/lte/like/likeRight/match/in/between/isNull`。

只有带 `@JoinWhere` 的属性才会参与查询。`null`、空字符串和空集合会被忽略；`between` 传两个元素的集合，`in` 传集合。`isNull` 条件需要一个非 null 的启用字段，例如 Boolean 值为 true 时生成目标列的 `IS NULL`，值为 null 时不生成该条件。生成对象条件后仍可继续调用 `.eq()`、`.orderByDesc()`、`.page()` 等链式方法追加条件和排序。

`JoinWhere.and()` 默认为 `true`。所有 `and=true` 的字段进入同一个 AND 分组；`and=false` 的字段进入外层 OR 分组。混合 AND/OR 时应先确认期望的括号语义，复杂嵌套条件优先使用 Wrapper 的 `.where(...)`、`.and(...)`、`.or(...)`，不要只靠查询 DTO 猜测组合顺序。

不是所有非 null 属性都自动成为 WHERE 条件。字符串条件优先使用 Java 属性名，使 JoinField 映射生效。没有默认的全表写入保护；UPDATE/DELETE 前业务必须验证主键或条件。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-search"></a>
<!-- source: doc/orm/search.md -->
<a id="ai-orm-search-全文检索与高亮"></a>
## 全文检索与高亮

[文档首页](README.md) / [ORM 开发](orm/README.md)

统一 match/highlight API、中文分词和数据库差异。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-search-本页导航"></a>
### 本页导航

- [全文匹配与高亮](#ai-orm-search-全文匹配与高亮)

<a id="ai-orm-search-全文匹配与高亮"></a>
### 全文匹配与高亮

PostgreSQL 中文全文检索先在完整表实体上标记需要建立索引的文本字段：

```java
@JoinTable(value = "video", autoSchema = true)
public class Video {
    @JoinMeta(primaryKey = true)
    private String id;

    @JoinField(name = "title", fullText = true, textLength = 200)
    private String title;

    @JoinField(name = "content", fullText = true, textType = TextTypeEnum.text)
    private String content;

    // getter/setter
}
```

启动扫描在 PostgreSQL 上为 title、content 分别生成可单字段命中的 GIN 表达式索引。查询时 `match` 指定检索字段，`highlight` 把高亮后的摘要直接写回同名结果字段，不需要额外的 titleHighlight DTO 属性：

```java
List<Video> videos = ModelSelectWrapper.newInstance("postgresql", Video.class)
        .match(Video::getTitle, "Java 性能")
        .highlight(Video::getTitle)
        .orderByDesc("id")
        .selectList();
```

也可以同时检索多个字段：

```java
List<Video> videos = ModelSelectWrapper.newInstance("postgresql", Video.class)
        .or(or -> or.match(Video::getTitle, keyword)
                    .match(Video::getContent, keyword))
        .fieldMeta(fields -> fields
                .field("title")
                .field("content")
                .highlight("title")
                .highlight("content"))
        .selectList();
```

只有同一查询中实际出现原生 `match(field, ...)` 的字段才调用 `ts_headline`。单独写 `highlight()`、字段未声明 `fullText=true`、原始 SQL查询，都会返回普通原字段。计数只解析 WHERE，不生成高亮表达式。公共高亮标记与片段设置在 `yulinlin.postgresql.highlight`，PostgreSQL 专属摘要长度在 `yulinlin.postgresql.full-text`；pg_jieba 的安装和完整 YAML 见[PostgreSQL 中文全文检索](#ai-datasources-postgresql-postgresql-中文全文检索)。

MySQL、SQLite、H2 当前把 `match()` 解释为 `%关键词%` LIKE，并忽略 `highlight()`；这只是兼容回退，大表检索应改用 PostgreSQL 原生全文能力或 Elasticsearch。Elasticsearch 的 `match()` 使用原生 MatchQuery。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-join"></a>
<!-- source: doc/orm/join.md -->
<a id="ai-orm-join-sql-join"></a>
## SQL JOIN

[文档首页](README.md) / [ORM 开发](orm/README.md)

SQL 联表查询；与应用侧 JoinQuery 关联加载区分。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-join-本页导航"></a>
### 本页导航

- [SQL JOIN](#ai-orm-join-sql-join-1)

<a id="ai-orm-join-sql-join-1"></a>
### SQL JOIN

SQL JOIN 与[应用侧 JoinQuery](#ai-relations-query) 不是同一功能。以下完整投影类假设 sys_user、sys_dept 表存在，列名与示例一致；使用 Lombok 生成访问方法：

```java
package demo.dto;

import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinTable;
import lombok.Data;

@Data
@JoinTable(left = "sys_user a", right = "sys_dept b", on = "a.sys_dept_id = b.id")
public class UserDepartmentView {
    @JoinField(name = "a.id")
    private String id;
    @JoinField(name = "a.username")
    private String username;
    @JoinField(name = "b.dept_name")
    private String departmentName;
}
```

方法体查询：`ModelSelectWrapper.newInstance("mysql", UserDepartmentView.class).eq("id", id).selectList()`。更多表可用 JoinTableList。表表达式、别名和 ON 是可信代码，不能直接拼接 HTTP 输入；不能复用旧文档的 JoinPrimary、lambda().eq 或 getSql 调用来猜测当前 API。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-raw-sql"></a>
<!-- source: doc/orm/raw-sql.md -->
<a id="ai-orm-raw-sql-自定义-sql"></a>
## 自定义 SQL

[文档首页](README.md) / [ORM 开发](orm/README.md)

QueryRequest 和 ExecuteRequest 的参数化原始 SQL。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-raw-sql-本页导航"></a>
### 本页导航

- [自定义 SQL 执行](#ai-orm-raw-sql-自定义-sql-执行)
- [查询列表与单条](#ai-orm-raw-sql-查询列表与单条)
- [自定义写入](#ai-orm-raw-sql-自定义写入)
- [JSON 字段与原生 SQL](#ai-orm-raw-sql-json-字段与原生-sql)
- [占位符与安全](#ai-orm-raw-sql-占位符与安全)
- [Elasticsearch 原生命令](#ai-orm-raw-sql-elasticsearch-原生命令)

<a id="ai-orm-raw-sql-自定义-sql-执行"></a>
### 自定义 SQL 执行

SQL 文本由调用方提供，框架不会跨数据库翻译它。所有 Request 的便利执行方法仍走 RouteSession，需要初始化好的会话。

<a id="ai-orm-raw-sql-查询列表与单条"></a>
#### 查询列表与单条

完整 imports 加方法体片段：

```java
import com.yulinlin.data.core.request.QueryRequest;
import demo.domain.DemoUser;
import java.util.Map;

// MySQL 专用命令，不是 SQLite/H2/PostgreSQL 通用 SQL。
var tablesRequest = QueryRequest.newInstance("show tables", Map.of(), Map.class);
tablesRequest.setSession("mysql");
var tables = tablesRequest.selectList();

// SELECT 列别名与返回对象属性一致；只投影需要的列。
var userRequest = QueryRequest.newInstance(
        "select id, user_name as username, status from ai_demo_user where id=#{id}",
        Map.of("id", "existing-id"), DemoUser.class);
userRequest.setSession("mysql");
DemoUser user = userRequest.selectOne();
```

QueryRequest.newInstance(sql, params, clazz) 的 Map.class 返回按列标签组织的行 Map；对象结果按字段映射解码。selectOne 不检查“恰好一条”。多组时用 setSession 指定组；这是 void setter，不是可继续 selectList 的链式返回。

需要保留数据库原始类型时，结果类型用 `TypedRow`（`com.yulinlin.data.core.request.TypedRow`，一个 `LinkedHashMap<String, Object>`）：

```java
import com.yulinlin.data.core.request.TypedRow;

List<TypedRow> rows = QueryRequest.newInstance(
        "select id, amount, created_at from orders where id=#{id}", Map.of("id", 1L), TypedRow.class)
        .cache(false).selectList();
```

| 结果类型 | 值的读取方式 | NULL 列 | 列顺序 |
| --- | --- | --- | --- |
| `Map.class` | 方言 `readColumn` 规则（多数为字符串） | 不放入行 | 不保证 |
| `TypedRow.class` | `ResultSet.getObject`（数字、日期、布尔等原始类型） | 保留键，值为 null | 与 SELECT 一致 |

`TypedRow` 同样适用于 `selectEach`。Elasticsearch 原生命令本来就返回原始类型，结果相同。

限制读取行数时，直接构造 `CommandNode` 并调用 `maxRows(n)`：JDBC 用 `Statement.setMaxRows` 在驱动层截断，不会把多余的行读进内存；Elasticsearch 忽略它，请在命令里写 `size`。参数值可以是 null，按 SQL NULL 绑定。

```java
import com.yulinlin.data.core.node.CommandNode;
import com.yulinlin.data.core.parse.ParseType;

var command = new CommandNode<>("select id, amount from orders order by id", Map.of(), ParseType.select).maxRows(1000);
List<TypedRow> rows = QueryRequest.newInstance(TypedRow.class, command).cache(false).selectList();
```

自定义 SQL 不触发建表，`setFromClass` 也不再承担 Schema 初始化。MySQL/PostgreSQL/SQLite/H2 的结构只由启动扫描处理；原始 SQL 涉及但没有扫描实体的表，应由迁移脚本创建。`entityClass` 仅决定查询结果如何解码。

原始 CommandNode 不自动补分页或计数 SQL。需要时在可信 SQL 中明确写 LIMIT/OFFSET 或 COUNT，并用 selectList/selectOne 读取；不要把包装器分页能力直接套到任意原始命令。

<a id="ai-orm-raw-sql-自定义写入"></a>
#### 自定义写入

```java
import com.yulinlin.data.core.request.ExecuteRequest;
import java.util.Map;

var update = ExecuteRequest.newInstance(
        "update ai_demo_user set status=#{status} where id=#{id}",
        Map.of("status", 1, "id", "existing-id"));
update.setSession("mysql");
Integer affected = update.execute();
```

此入口走通用 update 执行路径，命令 ParseType 同为 update；不根据 SQL 首词猜测 INSERT/DELETE 类型。适用于后端支持的写语句，不作为返回查询结果的入口。DDL、驱动批量改写、受影响行数等行为仍由目标数据库/驱动决定。

Request 可以复用事务上下文，但可变请求对象不能跨线程共享。原始查询 SQL 可以参与缓存，Key 会包含 SQL 与带类型参数。引入缓存 Provider 后，自定义写 SQL 默认继承 `yulinlin.cache.clear-on-write`；开启时因为无法可靠推导目标表，会在提交成功后清理全部 ORM 查询缓存，也可调用 `update.clearCache(false)` 关闭本次清理。未引入 Provider 时没有查询缓存，因此也不执行这项全量失效判定。

<a id="ai-orm-raw-sql-json-字段与原生-sql"></a>
#### JSON 字段与原生 SQL

JDBC ORM 的职责是字段映射、参数编解码、SQL 执行和结果映射。Map、List、对象与 JSON 的整字段编解码保留；可以用 `.field("payloadData", value)` 替换整个 JSON 字段，再通过普通实体查询读取。已有列类型、JSON 格式和自动 Schema 策略不因本次调整而改变。

**自动 JSON 路径查询及局部更新已移除，不提供兼容开关。** 这是源码及二进制不兼容变更：

- 删除 `SqlJsonUtil`、MySQL 的 `MysqlJsonUtil`、PG 的 `JsonPath` 和 JSON 更新解析器，以及各方言的 `jsonExtract` 入口。
- 删除通用 `IConditionWrapper` / `ConditionManager` 的 `nested(...)`、core `Nested` 节点、`IConditionNestedWrapper` 和原路径前缀基类 `IChildrenWrapper`。相关 Wrapper 的带 `String name` 路径前缀构造器和 `getName()` 也删除；无参构造、普通字段、AND/OR/NOT 组合仍保留。
- 原 `.eq("payload->name", value)`、`.field("payload->name", value)` 等字段名路径语法在 JDBC 解析时直接报错，包括投影、条件、排序、聚合及更新；不会忽略条件、自动降级成整字段操作或产生路径更新 SQL。值中包含 `->` 不受影响。
- 自定义方言若覆盖过 `NameParse.resolve(name, params, comparisonValue)`，应改为 `resolve(name, params)`；字段解析不再根据比较值推断 JSON 类型。使用过已删除基类的扩展应改为普通 Wrapper / 节点。
- 所有模块使用同一版本，调用方重新编译；升级时清理旧构建产物，避免已删除的类残留在 JAR。没有依赖旧 API 的普通 CRUD 调用方式不变。

JDBC 自动 JSON 翻译层与通用 nested 入口均已移除；ES 专属的 `NestedNode`、`NestedParse` 和解析器注册也已删除，不保留另一套框架 nested 入口。普通条件与 AND/OR/NOT 分组仍保留。确需 ES nested 查询时，可以使用 [ES 原生查询命令](#ai-datasources-elasticsearch-原生查询命令)，或直接使用 Elasticsearch 原生客户端；框架不会把点路径条件自动改写成 nested 查询。详见 [ES 查询能力边界](#ai-datasources-elasticsearch-查询能力边界)。PG 数字区间和时间精度修复保留。

数据库自身的 JSON 操作仍可通过 `QueryRequest` / `ExecuteRequest` 执行。以下是 **PG 专用**示例，表和实体沿用 [PG JSON 整字段存储](#ai-datasources-postgresql-json-整字段存储)：

```java
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.lang.json.JsonUtil;
import demo.domain.PgDocument;
import java.util.Map;

var query = QueryRequest.newInstance(
        "select id, document_data as \"payloadData\" from pg_document_demo "
        + "where document_data #>> '{profile,name}' = #{name}",
        Map.of("name", "张三"), PgDocument.class);
query.setSession("postgresql");
var rows = query.selectList();

var update = ExecuteRequest.newInstance(
        "update pg_document_demo "
        + "set document_data = jsonb_set(document_data, '{profile,name}', "
        + "CAST(#{jsonValue} AS jsonb), true) where id = #{id}",
        Map.of("jsonValue", JsonUtil.toJson("李四"), "id", "demo-1"));
update.setSession("postgresql");
int affected = update.execute();
```

这里的路径和 SQL 由开发者明确编写，业务值用 `#{...}` 绑定；不要把前端输入拼接进 SQL，也不要用 `${...}` 传业务值。局部写入的新值显式 JSON 序列化：字符串、数字、对象的 JSON 类型由调用方决定，框架不再猜测。PG 的 `jsonb_set` 不自动补中间父路径，SQL NULL 文档也不自动变为对象；这些由业务和数据库原生规则决定。其他数据库需要自己的 SQL，不进行跨库翻译。

已有可信 `expression(...)`、SQL 元数据表达式入口仍保留；原生表达式应走这些明确入口，不把带 `->` 的 SQL 塞回普通字段名参数。整字段替换不会合并未提供的键；读改写场景需考虑并发覆盖，必要时使用版本条件或原生原子更新。

<a id="ai-orm-raw-sql-占位符与安全"></a>
#### 占位符与安全

```text
SQL 文本：where id=#{id}
参数 Map：{"id": 7}
SQL Node：where id=?，绑定列表：[7]
```

正则匹配 SQL 文本中的占位符，截取内部的裸键从 Map 取值；不要把参数键写成 "#{id}"。多个或重复占位符按 SQL 出现顺序绑定，Map 的迭代顺序不决定 JDBC 参数顺序。

- 匹配不区分字符串和注释：写在 `'...'` 或 `-- ...` 里的 `#{x}` 也会被替换成 `?`。
- 集合参数**不会**展开：`in (#{ids})` 传 List 只绑定一个值。需要 IN 列表时自己生成 `#{id0}, #{id1}, ...` 和对应参数。

`#{value}` 用于 PreparedStatement 绑定；`${identifier}` 是直接文本替换，仅用于业务预先校验的可信表名、列名或表达式，不用于用户数据。WHERE 必须明确限制写入目标。

参数值可以是 null，按 SQL NULL 绑定（注意 Map.of 不接受 null，需要用 HashMap）。比较 NULL 仍要用 IS NULL / IS NOT DISTINCT FROM。缺少键可能被绑定成 null，不当作可靠的参数校验。

<a id="ai-orm-raw-sql-elasticsearch-原生命令"></a>
### Elasticsearch 原生命令

`CommandNode` 的表达式按数据源类型解释：JDBC 是 SQL 文本，Elasticsearch 是 JSON 命令，都通过 `QueryRequest` 执行，用 `setSession` 选择数据源组。

| 数据源 | 表达式 | 说明 |
| --- | --- | --- |
| JDBC | SQL 字符串 | 见上文 |
| Elasticsearch | JSON 字符串、`Map` 或 `JsonNode` | 只支持查询，见 [ES 原生查询命令](#ai-datasources-elasticsearch-原生查询命令) |

ES 命令的参数：值恰好是 `"#{名称}"` 的字符串节点会被替换成参数值。替换发生在 JSON 节点上，不做文本拼接，参数里的引号不会改变命令结构。缺少参数，或传入了命令中没有用到的参数，都会报错。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-analytics"></a>
<!-- source: doc/orm/analytics.md -->
<a id="ai-orm-analytics-统计分析"></a>
## 统计分析

[文档首页](README.md) / [ORM 开发](orm/README.md)

指标、分组、日期筛选和统计结果模型。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-analytics-本页导航"></a>
### 本页导航

- [统计分析](#ai-orm-analytics-统计分析-1)
- [注解模型](#ai-orm-analytics-注解模型)
- [分组求和与日期筛选](#ai-orm-analytics-分组求和与日期筛选)
- [指标与维度速查](#ai-orm-analytics-指标与维度速查)
- [聚合类型的含义与结果格式](#ai-orm-analytics-聚合类型的含义与结果格式)
- [每种类型的注解用法](#ai-orm-analytics-每种类型的注解用法)
- [每种类型的链式用法](#ai-orm-analytics-每种类型的链式用法)
- [数字区间的边界](#ai-orm-analytics-数字区间的边界)
- [H2 的 HAVING 别名处理](#ai-orm-analytics-h2-的-having-别名处理)
- [数据库差异与当前限制](#ai-orm-analytics-数据库差异与当前限制)

<a id="ai-orm-analytics-统计分析-1"></a>
### 统计分析

指标接口只保留 `count`、`distinctCount`、`sum`、`avg`、`min`、`max` 及对应 `field(MetricsEnum, ...)` 入口。原 `IMetricsWrapper.object(...)` 两个重载只是返回 `null` 的占位实现，现已删除；没有实现或接入解析链的 `IConditionObjectWrapper` 同时移除。需要嵌套文档统计时使用目标后端原生能力，不将普通字段聚合当成嵌套聚合。使用过这些占位 API 的调用方需要修改代码并重新编译。

<a id="ai-orm-analytics-注解模型"></a>
#### 注解模型

下面保留 MetricsTable 的业务结构。name 用于分组，metrics 用于 SUM；dateStr 映射 crt_time，默认不作为分组输出。

```java
package demo.statistics;

import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinAggregations;
import com.yulinlin.data.core.anno.JoinMetrics;
import com.yulinlin.data.core.anno.MetricsEnum;
import lombok.Data;

@Data
@JoinTable("sta_metrics")
public class MetricsTable {
    @JoinAggregations
    private String name;

    @JoinField(name = "crt_time")
    private String dateStr;

    @JoinMetrics(MetricsEnum.sum)
    private int metrics;

    public MetricsTable() { }
    public MetricsTable(String name) { this.name = name; }
}
```

仅用于自己的示例数据库的配套表：

```sql
CREATE TABLE sta_metrics (
    name VARCHAR(100),
    crt_time VARCHAR(19),
    metrics INT
);
```

大范围 SUM/COUNT 推荐用 Long/long 或 BigDecimal 等适当结果类型，避免 int 溢出、截断；AVG 也不应假定整数结果。编码器的 Java 类型和目标数据库返回类型一起验证。

<a id="ai-orm-analytics-分组求和与日期筛选"></a>
#### 分组求和与日期筛选

```java
import com.yulinlin.common.model.ModelGroupWrapper;
import demo.statistics.MetricsTable;

var totals = ModelGroupWrapper.newInstance("mysql", MetricsTable.class)
        .gte("dateStr", "2026-10-01 00:00:00")
        .lt("dateStr", "2026-11-01 00:00:00")
        .having(h -> h.gt("metrics", 100))
        .orderByDesc("metrics")
        .selectList();
```

逻辑上是按 name 分组、SUM(metrics)，WHERE 先限定原始行的 crt_time，HAVING 再过滤聚合结果。属性到列、别名、分页和 HAVING 的具体 SQL 由数据库解析器处理，不强行用 MySQL 写法描述全部数据库。

new MetricsTable("foo") 只赋值，不自动生成 WHERE，因为 name 没有 JoinWhere。筛选用 `.eq("name", "foo")`；要让对象值参与条件则明确加 JoinWhere。

<a id="ai-orm-analytics-指标与维度速查"></a>
#### 指标与维度速查

| 类型 | 支持入口 |
| --- | --- |
| JoinMetrics | MetricsEnum.count、distinctCount、sum、avg、min、max |
| JoinAggregations | field、minute、hour、day、month、quarter、year、interval |
| 数字区间 | JoinAggregations(value = AggregationsEnum.interval, interval = 10) |
| ModelGroupWrapper | selectList、selectOne、page(...).selectPage、having、orderByAsc/Desc |
| 结果组织 | selectByMap / selectByGroup 是 Java 端索引或分组，不替代 SQL 聚合 |

要在 name 外增加日期维度，可在支持的数据库上补一个分组表达式：

```java
var daily = ModelGroupWrapper.newInstance("mysql", MetricsTable.class)
        .apply(w -> w.aggregations().day("dateStr", "dateStr"))
        .orderByAsc("dateStr")
        .selectList();
```

也可在 dateStr 字段增加 `@JoinAggregations(AggregationsEnum.day)`，并保留 JoinField 映射。日期维度生成分组格式字符串；没有该表达式时 dateStr 不自动出现在统计结果里。

<a id="ai-orm-analytics-聚合类型的含义与结果格式"></a>
#### 聚合类型的含义与结果格式

`AggregationsEnum` 决定“按什么维度分组”，`MetricsEnum` 决定“每组计算什么指标”。例如按天分组后求和，需要日期字段上的 `JoinAggregations(day)` 和指标字段上的 `JoinMetrics(sum)`，而不是二选一。

以下以 SQL 数据源 MySQL、PostgreSQL、H2 为主。日期输入示例为 `2026-10-23 21:37:56.123`；格式是分组结果的形状，不是需要传给注解的格式参数。季度存在数据库差异，不应假定各模块输出完全相同。

| 类型 | 含义 | 结果格式 / 类型 | 输入 → 分组结果示例 |
| --- | --- | --- | --- |
| `field` | 按字段原值分组，不截断日期、不划数字区间；相等规则由数据库及列的排序规则决定 | 原字段值，Java 属性类型应与字段匹配 | `login` → `login` |
| `minute` | 按完整年月日和小时中的每一分钟分组，秒及小数秒不参与区分 | 字符串 `yyyy-MM-dd HH:mm:00` | `2026-10-23 21:37:56.123` → `2026-10-23 21:37:00` |
| `hour` | 按完整年月日中的每个小时分组，不是把不同日期的同一小时合并 | 字符串 `yyyy-MM-dd HH` | `2026-10-23 21:37:56.123` → `2026-10-23 21` |
| `day` | 按年月日分组，当天的时分秒不参与区分 | 字符串 `yyyy-MM-dd` | `2026-10-23 21:37:56.123` → `2026-10-23` |
| `month` | 按年月分组，不会把不同年份的同一月份合并 | 字符串 `yyyy-MM` | `2026-10-23 21:37:56.123` → `2026-10` |
| `quarter` | 按年份和自然季度分组：1–3 月 Q1、4–6 月 Q2、7–9 月 Q3、10–12 月 Q4 | MySQL / H2 为 `yyyy-Qn`；PostgreSQL 为季度首月 `yyyy-MM` | MySQL / H2 → `2026-Q4`；PostgreSQL → `2026-10` |
| `year` | 按年份分组 | 字符串 `yyyy` | `2026-10-23 21:37:56.123` → `2026` |
| `interval` | 将数值按指定正整数步长分组，MySQL / PostgreSQL / H2 以区间上界作为分组键 | 数值，不是区间字符串；示例用 `BigDecimal` 接收 | 步长 `10` 时，`12` → `20`，表示 `[10, 20)` |

日期维度建议用 `String` 接收分组键，不要把 `2026-10`、`2026-Q4` 当成完整时间交给 `Date` / `DateTime` 解码。格式化发生在分组查询中，不改变源表保存的时间，也不修改日期编码器。

<a id="ai-orm-analytics-每种类型的注解用法"></a>
#### 每种类型的注解用法

下面是复用前面 `sta_metrics` 表的只读统计结果模型。它没有预设分组维度；从后面的表格选择一项，把注解加到对应属性上。不要用这个结果模型建表、插入或更新：`bucketEnd` 和 `metrics` 都映射源列 `metrics`，分别接收区间键和组内总和。

```java
package demo.statistics;

import com.yulinlin.data.core.anno.AggregationsEnum;
import com.yulinlin.data.core.anno.JoinAggregations;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinMetrics;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.MetricsEnum;
import java.math.BigDecimal;
import lombok.Data;

@Data
@JoinTable("sta_metrics")
public class AggregationRow {
    private String name;

    @JoinField(name = "crt_time")
    private String dateStr;

    @JoinField(name = "metrics")
    private BigDecimal bucketEnd;

    @JoinMetrics(MetricsEnum.sum)
    private long metrics;
}
```

每一行都是一个独立的注解示例，保留该属性原有的 `JoinField` 映射即可：

| 类型 | 在 `AggregationRow` 的哪个属性上添加 | 注解写法 |
| --- | --- | --- |
| `field` | `name` | `@JoinAggregations(AggregationsEnum.field)`，也可简写为 `@JoinAggregations` |
| `minute` | `dateStr` | `@JoinAggregations(AggregationsEnum.minute)` |
| `hour` | `dateStr` | `@JoinAggregations(AggregationsEnum.hour)` |
| `day` | `dateStr` | `@JoinAggregations(AggregationsEnum.day)` |
| `month` | `dateStr` | `@JoinAggregations(AggregationsEnum.month)` |
| `quarter` | `dateStr` | `@JoinAggregations(AggregationsEnum.quarter)`；使用前检查数据库限制 |
| `year` | `dateStr` | `@JoinAggregations(AggregationsEnum.year)` |
| `interval` | `bucketEnd` | `@JoinAggregations(value = AggregationsEnum.interval, interval = 10)` |

例如按天统计时，将 `dateStr` 改为：

```java
@JoinField(name = "crt_time")
@JoinAggregations(AggregationsEnum.day)
private String dateStr;
```

按数值区间统计时，不给 `dateStr` 加分组注解，改为在 `bucketEnd` 上声明：

```java
@JoinField(name = "metrics")
@JoinAggregations(value = AggregationsEnum.interval, interval = 10)
private BigDecimal bucketEnd;
```

配置好所选注解后，查询入口相同：

```java
import com.yulinlin.common.model.ModelGroupWrapper;
import demo.statistics.AggregationRow;

// "postgresql" 是已配置的数据源名称；请替换为自己的数据源名称。
// 这里选用支持上述八种分组的 PostgreSQL；换库前请检查下文限制。
var rows = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .selectList();
```

`JoinAggregations.value` 默认是 `field`。只有选择 `interval` 时，注解的 `interval` 参数才有意义；省略步长时默认 `5`，不是 `10`。可在不同属性上声明多个维度，例如 `name` 加 `field`、`dateStr` 加 `day`，结果按“名称 + 日期”组合分组。同一属性不要同时声明 `JoinAggregations` 和 `JoinMetrics`，应像 `bucketEnd` / `metrics` 一样使用不同结果属性。

<a id="ai-orm-analytics-每种类型的链式用法"></a>
#### 每种类型的链式用法

动态选择分组方式时，使用上面**未添加任何 `JoinAggregations`** 的 `AggregationRow`。链式调用会追加分组，不会覆盖模型上的注解；对同一结果别名重复添加分组可能产生重复输出，不能用它来替换已有注解。

下面每条查询分别演示一种类型，按需选择执行。`name` / `dateStr` / `bucketEnd` 是模型属性名，框架通过 `JoinField` 映射到实际列；第二个参数是结果别名，应对应接收结果的 Java 属性。不要把这八种分组同时追加到同一查询。

```java
import com.yulinlin.common.model.ModelGroupWrapper;
import demo.statistics.AggregationRow;

// field：按 name 原值分组，metrics 为每组 SUM(metrics)。
var byField = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().field("name", "name"))
        .selectList();

// minute：dateStr 示例为 2026-10-23 21:37:00。
var byMinute = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().minute("dateStr", "dateStr"))
        .selectList();

// hour：dateStr 示例为 2026-10-23 21。
var byHour = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().hour("dateStr", "dateStr"))
        .selectList();

// day：dateStr 示例为 2026-10-23。
var byDay = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().day("dateStr", "dateStr"))
        .selectList();

// month：dateStr 示例为 2026-10。
var byMonth = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().month("dateStr", "dateStr"))
        .selectList();

// quarter：PostgreSQL 的 dateStr 为 2026-10；MySQL / H2 为 2026-Q4。
var byQuarter = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().quarter("dateStr", "dateStr"))
        .selectList();

// year：dateStr 示例为 2026。
var byYear = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().year("dateStr", "dateStr"))
        .selectList();

// interval：bucketEnd 为上界，例如原始 metrics=12 落入 [10, 20)，键为 20。
// MySQL / H2 也按相同的左闭右开规则返回上界键。
var byInterval = ModelGroupWrapper.newInstance("postgresql", AggregationRow.class)
        .apply(w -> w.aggregations().interval("bucketEnd", "bucketEnd", 10))
        .orderByAsc("bucketEnd")
        .selectList();
```

`interval` 请使用专用三参数方法 `.interval(name, alias, interval)`；当前 `.field(AggregationsEnum.interval, name, alias)` 重载没有处理 `interval`，不能用它生成数字区间。其他枚举可用对应的具名方法，示例优先采用这种可读性更好的写法。

<a id="ai-orm-analytics-数字区间的边界"></a>
#### 数字区间的边界

MySQL、PostgreSQL、H2 的区间键遵循以下数学公式。MySQL 直接使用 `FLOOR` 除法表达式；PostgreSQL / H2 使用等价的精确余数表达式，避免定点转换或除法舍入影响边界。

```text
步长 s > 0
分组键 upper = (floor(x / s) + 1) * s
对应区间 [upper - s, upper)
```

这三个 SQL 模块的分组规则即**左闭右开、键为上界**。不是四舍五入，也不是向上取整 `ceil(x / s) * s`：恰好位于边界的值会进入下一组。步长 `10` 的例子：

| 原始值 x | 所属区间 | 返回的分组键 upper |
| --- | --- | --- |
| `-20`、`-10.01` | `[-20, -10)` | `-10` |
| `-10`、`-1`、`-0.01` | `[-10, 0)` | `0` |
| `0`、`1`、`9.99` | `[0, 10)` | `10` |
| `10`、`12`、`19.99` | `[10, 20)` | `20` |
| `20` | `[20, 30)` | `30` |

例如原始 `metrics` 为 `10`、`12`、`19` 时，区间查询得到一组：`bucketEnd = 20`、`metrics = 41`。前者是区间上界，后者是 `SUM(metrics)`，不是区间内的记录数；需要记录数时另用 `JoinMetrics(count)`。

- 步长必须是正整数。注解默认 `5`；链式方法必须显式传步长。H2 / PostgreSQL 在解析阶段拒绝 `0` 和负数；MySQL 当前没有同样的前置校验，调用方也必须保证为正，不能依赖无效参数的数据库执行结果。
- 负数使用数学上的向下取整 `floor`，不是 Java 整数除法的向零截断，因此 `-1` 属于 `[-10, 0)`。
- SQL 中源值 `NULL` 不属于任何数字区间，表达式结果仍为 `NULL`，分组时可能形成单独的空值组；接收属性不要用基本类型强行表示这个空值。需要排除空值时在 `WHERE` 中处理。
- 结果只包含实际存在记录的组，不会自动补出空区间。需要连续区间时由业务补齐。
- 数据库中的小数可以参与计算，但步长 API 是 `int`，不支持 `0.5` 等小数步长。边界敏感的金额等数据建议使用 `DECIMAL` / `NUMERIC`；浮点列可能在边界附近存在精度误差。
- 返回的 JDBC 数值类型由数据库决定，不保证一定是 `Integer`；示例用 `BigDecimal` 接收。源列应使用数值类型，不要把 TEXT 字段的隐式转换当作统一支持。

<a id="ai-orm-analytics-h2-的-having-别名处理"></a>
#### H2 的 HAVING 别名处理

H2 支持在 Wrapper 的 `having(...)` 中使用结果别名，包括原值分组、日期分组、数字区间键和聚合指标。业务仍使用属性 / 别名，不需要自行拼接数据库表达式。例如使用前面未添加 `JoinAggregations` 的 `AggregationRow`：

```java
var ranges = ModelGroupWrapper.newInstance("h2", AggregationRow.class)
        .apply(w -> w.aggregations().interval("bucketEnd", "bucketEnd", 10))
        .gte("bucketEnd", 0) // WHERE：对源列 metrics 过滤，发生在分组之前。
        .having(h -> h.gt("bucketEnd", 10).gte("metrics", 40))
        .orderByAsc("bucketEnd")
        .selectList();
```

这里 HAVING 的 `bucketEnd` 是区间上界，`metrics` 是 `SUM(metrics)`；不是直接比较原始行的两个字段。原始 `metrics` 为 `10`、`12`、`19` 时，结果为 `bucketEnd = 20`、`metrics = 41`。

H2 2.3.232 对计算型分组键直接用于 HAVING 的处理存在兼容问题，简单地把别名展开成原表达式也可能报“列必须出现在 GROUP BY 中”。H2 解析器现在按以下规则生成 SQL：

- `GROUP BY` 使用完整分组表达式，避免结果别名与原列同名时误按原列分组。
- HAVING 中的分组键别名转换为 `MIN(分组表达式)`。分组表达式在同组内取值相同，因此值和 `NULL` 语义保持不变；不会把条件提前到 WHERE。
- HAVING 中的指标别名还原为原聚合表达式，例如 `SUM(metrics)`、`COUNT(...)`，不会生成 `MIN(SUM(...))` 这类嵌套聚合。
- 排序继续使用输出别名，分页发生在 HAVING 过滤之后；分组计数也复用相同的 HAVING 规则。

以上转换只针对 H2 自动生成的别名条件，不修改实体属性或源数据，也不改变 MySQL / PostgreSQL / SQLite 的别名策略。手写 `expression(...)` 是目标数据库的原生 SQL，不会自动重写其中的别名。

[H2 HAVING 回归测试](../h2/src/test/java/com/yulinlin/jdbc/h2/parse/group/H2HavingAliasTest.java)在 H2 内存库执行生成的 SQL，覆盖注解与链式入口、全部日期维度、数值区间、原值分组、全部指标类型、原列同名别名、多个分组维度、WHERE / HAVING 区分、嵌套条件、NULL、排序分页、分组计数、参数绑定及请求间隔离。

<a id="ai-orm-analytics-数据库差异与当前限制"></a>
#### 数据库差异与当前限制

本页描述当前仓库实现，不把已知缺陷描述成正常功能；注解和链式入口最终使用相同解析器，换一种写法不能绕过限制。

| 数据源 | 日期分组 | 数字区间 |
| --- | --- | --- |
| MySQL | 支持日期维度；`quarter` 返回 `2026-Q4` | 上界键，左闭右开；步长需由调用方保证大于 0 |
| PostgreSQL | 支持日期维度；`quarter` 返回季度首月，例如 `2026-10` | 上界键，左闭右开；numeric 精确余数计算，解析时校验正步长 |
| H2 | 支持日期维度；`quarter` 返回 `2026-Q4` | 上界键，左闭右开；保留十进制余数精度，解析时校验正步长 |
| SQLite | 当前自动日期分组入口抛出不支持异常，需自行编写 `strftime` 等专用 SQL | 当前自动区间分组入口不支持，需自行编写表达式 |
| Elasticsearch | 使用 `date_histogram`；分钟、日、月、年格式与上表相同；小时为 `2026-10-23 21:00:00`，季度为季度首月 `2026-10` | 已生成 `histogram` 请求，但当前结果转换器未展开普通 histogram 桶；不能据此承诺 `selectList()` 返回完整区间结果，也不能套用 SQL 的上界键示例 |

MySQL 的自然季度表达式为：

```sql
CONCAT(YEAR(crt_time), '-Q', QUARTER(crt_time))
```

同年 10 月、11 月、12 月合并为 `2026-Q4`；`2026-12-31 23:59:59.999999` 与 `2027-01-01 00:00:00` 分别进入 `2026-Q4`、`2027-Q1`，不同年份不会合并。MySQL 的 `QUARTER` 返回自然季度编号，日期为 `NULL` 时返回 `NULL`，此表达式的整体结果也为 `NULL`。函数语义见 [MySQL 日期函数文档](https://dev.mysql.com/doc/refman/8.4/en/date-and-time-functions.html#function_quarter)。

兼容性注意：旧版 MySQL 季度表达式保留了原月份，未正确合并自然季度。本次修复后的键为 `yyyy-Qn`，依赖旧错误分组键的报表、缓存或持久化统计结果应重新计算；框架不会自动重写已有统计数据。

H2 先将源值和步长都转换为 `DECFLOAT`，再按下式计算。这里的 `r` 是带源值符号的余数，不是数学上的非负模：

```text
v = CAST(column AS DECFLOAT)
r = MOD(v, CAST(step AS DECFLOAT))
upper = v - r + CASE WHEN r < 0 THEN 0 ELSE step END
```

负数且不在整边界时，去掉负余数已经得到上界；余数为 0 时（包括负整边界、零、正整边界）必须再加一步长。两侧均转为 `DECFLOAT` 是必要的，因为 H2 的 `MOD` 结果类型取决于除数类型，只转换源值仍可能丢失小数余数。这里不使用二进制 `DOUBLE` 或固定小数位截断；类型与函数说明见 [H2 数值类型](https://www.h2database.com/html/datatypes.html#decfloat_type)、[H2 MOD](https://www.h2database.com/html/functions.html#mod)。

旧版 H2 区间表达式的裸 `NUMERIC` 转换和除法会丢失精度。修复后，步长 `10` 时 `-1 → 0`、`9 → 10`、`19 → 20`、`9.99 → 10`、`-10.01 → -10`，并保留 `NULL`。若业务保存了旧计算结果，应重新统计。

PostgreSQL 采用同一余数公式，但 `v = CAST(column AS numeric)`、`r = MOD(v, step)`。旧表达式即使使用 `numeric`，除法也可能先把边界附近的商舍入：步长 `3` 时，`2.99999999999999999999` 曾错误返回 `6`，修复后返回 `3`；恰好 `3` 仍返回 `6`。高精度负数、极大整数和 NULL 同样保留原有数学规则。已有错误统计结果需要重新计算；不会自动修改持久化报表或缓存。

[PostgreSQL 集成测试](../postgresql/src/test/java/com/yulinlin/jdbc/postgresql/PostgresqlAggregationIntegrationTest.java)在真实 PostgreSQL 18 上覆盖正负边界、高精度小数、极大整数、600 组固定种子随机数值/步长、六种日期分组、HAVING 别名与源列同名、分页排序及分组计数。运行方式见 [PostgreSQL 回归测试](#ai-datasources-postgresql-运行-postgresql-回归测试)；未提供测试库 URL 时会跳过集成用例。

回归覆盖：[MySQL 季度测试](../mysql/src/test/java/com/yulinlin/jdbc/mysql/parse/group/MysqlQuarterAggregationTest.java)覆盖全部月份、季度切换、跨年和闰日，并比较注解与链式查询；日期边界 SQL 在 H2 MySQL 兼容模式运行，不等同于真实 MySQL 服务集成验证。[H2 区间测试](../h2/src/test/java/com/yulinlin/jdbc/h2/parse/group/H2IntervalAggregationTest.java)在 H2 内存库执行实际生成 SQL，覆盖正负整边界、小数、高精度数值、大整数、不同步长、无效步长、`NULL`、组合查询、分组键排序与指标 HAVING。

H2 的分组键 HAVING 别名兼容问题已修复，使用方式、生成规则与专门的回归测试见上面的 [H2 的 HAVING 别名处理](#ai-orm-analytics-h2-的-having-别名处理)。

以上示例假定日期值已经处于期望的统计时区。日期分组 API 没有统一的时区参数，不负责替所有数据库统一时区；带时区类型、数据库会话时区与存储方式需按具体模块验证。TEXT 日期须统一格式与时区，H2 / PostgreSQL 的当前解析器会转为 `TIMESTAMP`；TEXT 数字的比较、排序和聚合不能直接当作原生数值列。自定义函数和表达式始终按目标库语法编写。

实现核对入口：[注解默认值](../core/src/main/java/com/yulinlin/data/core/anno/JoinAggregations.java)、[链式接口](../core/src/main/java/com/yulinlin/data/core/wrapper/IAggregationsWrapper.java)、[MySQL 日期](../mysql/src/main/java/com/yulinlin/jdbc/mysql/parse/group/DateParse.java)、[MySQL 区间](../mysql/src/main/java/com/yulinlin/jdbc/mysql/parse/group/IntervalParse.java)、[PostgreSQL 日期](../postgresql/src/main/java/com/yulinlin/jdbc/postgresql/parse/group/DateParse.java)、[PostgreSQL 区间](../postgresql/src/main/java/com/yulinlin/jdbc/postgresql/parse/group/IntervalParse.java)、[H2 日期](../h2/src/main/java/com/yulinlin/jdbc/h2/parse/group/DateParse.java)、[H2 区间](../h2/src/main/java/com/yulinlin/jdbc/h2/parse/group/IntervalParse.java)、[SQLite 支持边界](../sqlite/src/main/java/com/yulinlin/jdbc/sqlite/SqliteParseManager.java)、[Elasticsearch 日期](../elasticsearch/src/main/java/com/yulinlin/elasticsearch/parse/group/DateParse.java)、[Elasticsearch 区间](../elasticsearch/src/main/java/com/yulinlin/elasticsearch/parse/group/IntervalParse.java)、[Elasticsearch 结果转换](../elasticsearch/src/main/java/com/yulinlin/elasticsearch/util/AggregationUtil.java)。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-filters"></a>
<!-- source: doc/orm/filters.md -->
<a id="ai-orm-filters-请求与结果过滤器"></a>
## 请求与结果过滤器

[文档首页](README.md) / [ORM 开发](orm/README.md)

查询和写入使用独立接口，对象后置增强统一使用 `afterRow`，全部由 RouteSession 调用。

示例基础模型见[实体映射与最小模型](#ai-orm-entity)，数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-filters-本页导航"></a>
### 本页导航

- [请求与结果增强（过滤器）](#ai-orm-filters-请求与结果增强过滤器)
- [查询拦截与对象增强](#ai-orm-filters-查询拦截与对象增强)
- [写入拦截](#ai-orm-filters-写入拦截)
- [流式查询与过滤器](#ai-orm-filters-流式查询与过滤器)
- [迁移与自定义管理器](#ai-orm-filters-迁移与自定义管理器)

<a id="ai-orm-filters-请求与结果增强过滤器"></a>
### 请求与结果增强（过滤器）

实现 `IQueryFilter` 或 `IWriteFilter` 并注册成 Spring Bean，即可自动加入过滤链；一个 Bean 也可同时实现两者。`IFilter` 只保留 `test(group, request)` 和 `order()`，仅实现 IFilter 的 Bean 会在注册时被拒绝。order 从小到大执行，同序保留注册顺序；仅查询过滤器参与查询，仅写入过滤器参与写入，另一类的 test 也不会被调用。过滤器是共享实例，不要将当前用户、请求或分表名存入实例字段。

```text
查询：RouteSession.beforeQuery → 最终请求/数据源 → EntitySession 查询与解码 → afterRow → 返回
流式：RouteSession.beforeQuery → EntitySession.selectEach → afterRow → 业务 consumer
写入：RouteSession.beforeWrite → 最终请求/数据源 → EntitySession 执行 → afterWrite
```

| 接口 | 方法 | 约定 |
| --- | --- | --- |
| IQueryFilter | `QueryRequest<?> beforeQuery(String group, QueryRequest<?> request)` | 每个查询入口一次，SQL 解析、缓存 Key 生成之前处理 |
| IQueryFilter | `void afterRow(String group, QueryRequest<?> request, Object row)` | 每个返回对象一次；原地增强，不替换、丢弃行或改分页总数 |
| IWriteFilter | `ExecuteRequest<?> beforeWrite(String group, ExecuteRequest<?> request)` | 插入、更新、删除执行前处理，可将删除替换为逻辑更新 |
| IWriteFilter | `void afterWrite(String group, ExecuteRequest<?> request, int affectedRows)` | 实际执行完成通知，不修改影响行数，不等于事务提交成功 |

EntitySession/JdbcSession 不注入或调用过滤器，业务通过 Wrapper、QueryRequest 或 RouteSession 进入。普通列表的缓存、关联加载、懒加载和自动更新代理处理保持原有位置；过滤器拿到的是该入口完成这些处理后的对象。直接调用底层 EntitySession 不执行业务过滤。

<a id="ai-orm-filters-查询拦截与对象增强"></a>
### 查询拦截与对象增强

`beforeQuery` 可以原地修改节点，也可以返回新的 QueryRequest，用于动态表名、租户条件或数据源选择，不能返回 null。以下为配置方法片段，固定后缀仅演示可信的业务分表规则：

```java
@Bean
public com.yulinlin.data.core.filter.IQueryFilter userTableFilter() {
    return new com.yulinlin.data.core.filter.IQueryFilter() {
        @Override
        public QueryRequest<?> beforeQuery(String group, QueryRequest<?> request) {
            if (request.getFromClass() != DemoUser.class) return request;
            var node = request.getWrapper();
            if (node instanceof com.yulinlin.data.core.wrapper.ICountWrapper count) {
                node = count.getWrapper();
            }
            if (node instanceof com.yulinlin.data.core.wrapper.impl.AbstractSelectWrapper<?> select) {
                select.table("demo_user_202610");
            }
            return request;
        }
    };
}
```

表名必须来自服务端可信规则，不能直接拼接客户端输入。改表名不改变 fromClass，它仍负责实体映射和编解码。替换查询节点优先用 `request.copy(newWrapper)` 保留模型、参数、路由、缓存、索引和代理选项。最终请求改变 group 或 master/slave 时重新选库；SQL、缓存 Key 和失效范围使用最终请求。写入节点的替换遵循相同规则，批量请求须处理全部节点。

| 查询入口 | beforeQuery | afterRow |
| --- | --- | --- |
| selectList、selectOne、group 的列表 | 一次 | 每条非 null 对象一次，空结果不执行 |
| selectPage | 一次 | 仅当前页每条对象一次，内部 count/select 不重复增强 |
| count | 一次 | 不执行 |
| explain、explainCount | 一次 | 不执行，保留原生执行计划 |
| selectEach | 一次 | 每条解码后、consumer 之前执行 |

例如为查询 DTO 补充展示字段，`UserView.displayName` 是 `@JoinField(exist = false)` 字段：

```java
@Bean
public com.yulinlin.data.core.filter.IQueryFilter userViewFilter() {
    return new com.yulinlin.data.core.filter.IQueryFilter() {
        @Override
        public void afterRow(String group, QueryRequest<?> request, Object row) {
            if (row instanceof UserView user) {
                user.setDisplayName("用户：" + user.getUsername());
            }
        }
    };
}
```

框架默认注册 `InitFilter`（order 为 9999），统一通过 afterRow 对实现 `IInitEvent` 的对象调用 `init()`；业务无需再手动调用。缓存命中也重新解码并增强，基础缓存不保存后处理结果或事务代理。增强顺序遵守 order，分页 total、extra 保持原样。修改自动更新代理的持久化字段仍遵守原有自动更新语义，展示数据宜放在非持久化字段或 DTO 中。

<a id="ai-orm-filters-写入拦截"></a>
### 写入拦截

```java
@Bean
public com.yulinlin.data.core.filter.IWriteFilter writeLogFilter() {
    return new com.yulinlin.data.core.filter.IWriteFilter() {
        @Override
        public void afterWrite(String group, ExecuteRequest<?> request, int affectedRows) {
            org.slf4j.LoggerFactory.getLogger("business.write").info(
                    "group={} operation={} affectedRows={}",
                    group, request.getRequestType(), affectedRows);
        }
    };
}
```

没有影响任何行的成功写入仍通知，SQL 执行失败不通知。批量请求按实际执行请求通知，不承诺每个对象单独通知。`TableLogicFilter` 同时实现查询与写入接口，查询前添加逻辑删除条件，删除前改成更新；`SyncRequestFilter` 仅实现写入接口，不影响查询或阻止流式读取。

延迟队列入队前执行一次 beforeWrite 并保存增强后节点，后台刷新不再次改表名或选库；afterWrite 只在实际执行后调用。后台写后过滤器的 RuntimeException 只记录日志，保留实际执行结果，不因此重试已经执行的节点。普通写入后处理失败则向外传播，并标记当前路由事务回滚。事务外独立 batch 已成功执行的 SQL 不能因此撤销。

afterWrite 不代表事务已经提交，提交成功通知使用 `TransactionUtil.afterCommit`。路由作用域按实际入栈次数清理，复用 Request 或过滤器异常不会误弹外层路由。

<a id="ai-orm-filters-流式查询与过滤器"></a>
### 流式查询与过滤器

RouteSession 组合消费者：先执行 `filterManager.afterRow(group, request, row)`，然后调用业务 `consumer.accept(row)`。底层只负责读取、解码、调用消费者和释放资源，不知道过滤器的存在，不收集完整列表。查询前仍执行一次 beforeQuery，使用最终请求解析 SQL。

新 IQueryFilter 默认支持流式查询。若对象增强依赖关联字段、懒加载或需要额外查库，应明确拒绝流式入口：

```java
@Override
public boolean supportsSelectEach() {
    return false; // 此过滤器依赖关联加载或需要额外执行 SQL。
}
```

SimpFilterManager 检查最终请求匹配的查询过滤器；未允许时，在读取任何行或调用消费者之前抛出异常。supportsSelectEach 仅属于 IQueryFilter，纯写入过滤器不参与此检查。权限和租户限制必须在读取前完成，不能用返回 true 来跳过必要过滤。

afterRow 不提供丢弃行、整列表排序或汇总语义；权限和租户过滤条件应在 beforeQuery 中加入 SQL。抛出异常时立即停止，本条不交给消费者，底层关闭读取资源并原样传播异常；已经执行的消费者副作用不会自动撤销。

afterRow、init() 同消费者一样不能重入当前 RouteSession/底层 JDBC Session 的查询、写入或事务操作。如果 init 原本会查询数据库或依赖关联增强，请继续用 selectList。流式仍不提供缓存、关联查询、懒加载、自动更新；详见[大结果集逐条消费](#ai-orm-query-大结果集逐条消费)。

<a id="ai-orm-filters-迁移与自定义管理器"></a>
### 迁移与自定义管理器

`IRequestFilter`、`IEntityFilter` 已移除。查询使用 `IQueryFilter.beforeQuery/afterRow`，写入使用 `IWriteFilter.beforeWrite/afterWrite`；原来的 selectAfter 整列表处理应迁移为逐行 afterRow，不再提供额外的混合请求接口。需要按实体匹配时，直接在查询或写入过滤器中实现 test：

```java
@Override
public boolean test(String group, com.yulinlin.data.core.request.BaseRequest request) {
    Class<?> type = request.getEntityClass();
    return type != null && DemoUser.class.isAssignableFrom(type);
}
```

此例匹配 DemoUser 及其子类；只匹配某个具体类型可使用 `type == DemoUser.class`。这里的 entityClass 是返回/操作对象类型；要按底层映射实体筛选，则使用 request.getFromClass()。

`IFilter` 和 `IFilterManager` 的旧 before/after 已删除，没有兼容分发。旧 before 根据请求类别迁移到 beforeQuery 或 beforeWrite；旧 after 的对象处理迁移到 afterRow，写入通知迁移到 afterWrite。afterRow、afterWrite 都返回 void，不再提供替换整个 List/Page 或改写 count/影响行数的钩子。需要排序、汇总等整列表操作时，在业务拿到查询结果后处理。

之前试用版的 afterEach 已统一为 `IQueryFilter.afterRow`，列表和流式共享同一实现。RouteSession 对 List/Page 中的非 null 对象逐条调用管理器 afterRow，保留原容器、total 和 extra；count 和执行计划不经过对象增强。管理器不再提供 afterQuery 整结果入口。

直接自定义 IFilterManager 时分别实现 beforeQuery、beforeWrite、afterRow、afterWrite：前置方法默认返回原请求，两个后置方法默认无操作。`checkSelectEach(String group, QueryRequest<?> request)` 默认允许，自定义管理器若依赖关联加载或额外 SQL，可覆盖该方法并抛出异常。替换管理器后，过滤器和 InitFilter 的执行由自定义实现负责；一般直接注册过滤器 Bean，无需替换管理器。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-orm-repository"></a>
<!-- source: doc/orm/repository.md -->
<a id="ai-orm-repository-repository-接口"></a>
## Repository 接口

[文档首页](README.md) / [ORM 开发](orm/README.md)

方法查询、缓存注解、多数据源与 Service 职责。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](datasources/README.md)。

<a id="ai-orm-repository-本页导航"></a>
### 本页导航

- [Repository 接口](#ai-orm-repository-repository-接口-1)
- [Service 与 Repository 的职责边界](#ai-orm-repository-service-与-repository-的职责边界)

<a id="ai-orm-repository-repository-接口-1"></a>
### Repository 接口

Repository 根据方法名生成普通 Wrapper 查询。引入模块后自动启用，不再需要扫描注解：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>repository</artifactId>
    <version>3.0</version>
</dependency>
```

未配置扫描路径时，默认从 `@SpringBootApplication`所在根包递归查找。需要限制范围或扫描多个业务模块时，在配置文件指定：

```yaml
yulinlin:
  repository:
    scan-packages:
      - "com.example.*.*.local"       # 每个 * 匹配一层
      - "com.example.**.repository"  # ** 跨任意层级
      - "${APP_REPOSITORY_PACKAGE:com.example.repository}"
```

扫描使用类元数据，不会加载路径下所有普通类。普通包名递归扫描；路径段支持 Ant 风格通配符：`*`匹配一级包，`**`匹配任意层级，`?`匹配单个字符。YAML 中包含 `*`的路径必须加引号。配置缺失时使用应用根包，而配置存在时只扫描列出的路径。

Repository 默认 Bean 名是接口简单类名首字母小写。同名接口会明确报错，不会静默覆盖；使用 `@JoinRepository("localUserRepository")`指定唯一名称。重复或重叠扫描路径会自动去重。`JoinRepository`、`JoinCache` 和 `JoinSession` 均从 `com.yulinlin.data.core.anno` 导入；Repository 模块只提供扫描与代理实现。

Repository 接口和方法都可以使用 `@JoinSession`切换数据源，方法注解优先于接口注解：

```java
@JoinRepository
@JoinSession("mysql")
public interface DemoUserRepository extends BaseRepository<DemoUser> {

    // 使用 mysql/master
    DemoUser findByUsernameEq(String username);

    // 仅此方法切换到 postgresql/master，返回后恢复 mysql
    @JoinSession("postgresql")
    List<DemoUser> findByStatusEq(Integer status);

    // 指定同组从库
    @JoinSession(value = "mysql", cluster = JoinCluster.slave)
    List<DemoUser> findByTypeEq(Integer type);
}
```

Repository 必须从 Spring 容器注入后调用，不能自行创建代理。显式 Request group 仍高于注解；最终选中的 group 和 cluster 会进入查询缓存 Key，因此不同数据源不会共用查询缓存。

<a id="ai-orm-repository-service-与-repository-的职责边界"></a>
#### Service 与 Repository 的职责边界

推荐把一个完整的业务事务放在 Service 层：Service 方法使用 `@Transactional`（或框架 `@JoinTransaction`）定义事务边界，需要 setter 自动回写时再同时添加 `@JoinSync`。Repository 主要声明查询方法、`@JoinCache` 缓存策略，以及确实需要的 `@JoinSession` 数据源路由。

```java
@JoinRepository
public interface DemoUserRepository extends BaseRepository<DemoUser> {

    @JoinCache
    DemoUser findByIdEq(String id);
}

@Service
public class DemoUserService {
    private final DemoUserRepository repository;

    public DemoUserService(DemoUserRepository repository) {
        this.repository = repository;
    }

    @Transactional
    @JoinSync
    public void rename(String id, String name) {
        DemoUser user = repository.findByIdEq(id);
        if (user == null) throw new IllegalStateException("user not found");
        user.setName(name); // 事务提交前生成部分更新
    }
}
```

`@JoinSync` 只开启查询结果的自动更新策略，不会开启事务。它可用在 Repository 查询方法上，用于精确指定某个查询返回代理对象；但 setter 仍必须发生在外层 Service 持有的原事务内。一般业务更推荐在 Service 统一使用 `@Transactional + @JoinSync`，避免把事务和更新意图分散到多个 Repository。不要只在 Repository 查询方法上开启事务后，在方法返回之外再修改实体；此时原始事务已经结束。只读查询不需要 `@JoinSync`，显式 Wrapper 查询仍可在事务内使用 `.autoUpdate()` 覆盖单次行为。

`@JoinCache` 可以标记 Repository 接口，为其中全部抽象查询方法提供默认缓存配置；方法级注解优先，可覆盖接口配置或用 `CacheMode.NONE` 关闭单个查询。父接口上的类级和方法级配置均可继承：

```java
@JoinRepository
@JoinCache(ttl = 10, unit = TimeUnit.MINUTES)
public interface DemoUserRepository extends BaseRepository<DemoUser> {

    // 继承接口配置：READ_THROUGH，缓存 10 分钟
    DemoUser findByUsernameEq(String username);

    // 明确关闭该查询的缓存
    @JoinCache(mode = CacheMode.NONE)
    List<DemoUser> findByStatusEq(Integer status);

    // 方法配置完整覆盖接口配置：强制查库，TTL 改为 30 秒
    @JoinCache(mode = CacheMode.REFRESH, ttl = 30, unit = TimeUnit.SECONDS)
    DemoUser findByIdEq(String id);

    // 额外把角色表版本纳入 Key，角色表更新后该查询也失效
    @JoinCache(namespaces = "sys_role")
    List<DemoUser> findAll();
}
```

方法级注解是完整替换而不是逐项合并：上例 `REFRESH` 方法不会继承接口的 10 分钟 TTL。`ttl = -1`是默认值，表示使用 `yulinlin.cache.ttl`；显式 TTL 必须为正数。默认 `yulinlin.cache.ttl-in-key=false`，不同 TTL 的相同查询会复用 Key；设为 `true`才按 TTL 隔离。`CACHE_ONLY`只读已有缓存，未命中抛出 `CacheMissException`。未引入缓存 Provider 时，`READ_THROUGH`和`REFRESH`安全退化为查询数据源但不保存，`CACHE_ONLY`仍然报未命中。

接口级配置只影响查询，写方法不会继承它。写方法直接添加 `@JoinCache`、TTL 非法或 namespace 为空，会在 Repository 代理创建阶段失败；已引入缓存 Provider 时，Repository 的 insert/update/delete 按 `yulinlin.cache.clear-on-write` 决定是否在提交成功后清理解析出的表缓存。需要单次覆盖时使用写 Wrapper 或 `ExecuteRequest.clearCache(boolean)`。基础对象在关联代理处理前进入缓存，懒加载和批量预加载会按关联实体单独查询并继承入口缓存模式，因此普通懒加载关系不需要额外声明关联表 namespace；`namespaces` 主要用于无法从查询节点识别全部依赖的自定义 SQL 或非懒加载聚合。

---

下一步：返回[ORM 开发主题目录](orm/README.md)按需选择相关专题。

---

<a id="ai-relations-transactions"></a>
<!-- source: doc/relations/transactions.md -->
<a id="ai-relations-transactions-事务与提交后回调"></a>
## 事务与提交后回调

[文档首页](README.md) / [关联与事务](relations/README.md)

ORM 自己管理事务；回调和两种注解都进入同一个 RouteSession。

<a id="ai-relations-transactions-本页导航"></a>
### 本页导航

- [事务使用](#ai-relations-transactions-事务使用)
- [框架路由事务](#ai-relations-transactions-框架路由事务)
- [多数据源](#ai-relations-transactions-多数据源)
- [事务超时](#ai-relations-transactions-事务超时)
- [Spring 事务注解兼容](#ai-relations-transactions-spring-事务注解兼容)
- [SQL 失败与业务捕获](#ai-relations-transactions-sql-失败与业务捕获)
- [排查事务是否提交](#ai-relations-transactions-排查事务是否提交)
- [提交成功回调](#ai-relations-transactions-提交成功回调)
- [路由是唯一业务入口](#ai-relations-transactions-路由是唯一业务入口)
- [迁移说明](#ai-relations-transactions-迁移说明)

<a id="ai-relations-transactions-事务使用"></a>
### 事务使用

<a id="ai-relations-transactions-框架路由事务"></a>
#### 框架路由事务

统一使用 `SessionUtil.route().transaction(callable)`。成功返回提交，异常离开回调则回滚并原样抛出，受检异常也默认回滚。回调可返回业务结果，不需要结果时返回 null。

```java
SessionUtil.route().transaction(() -> {
    ModelInsertWrapper.newInstance("mysql", order).execute();
    ModelInsertWrapper.newInstance("mysql", details).execute();
    return null;
});
```

也可以在 Spring 管理的 public Service 方法上标注 `@JoinTransaction` 或 `@Transactional`，通过代理调用（见下文「Spring 事务注解兼容」）。普通方法自调用不经过代理，需要嵌套边界时显式调用 transaction 或另一个代理 Bean。

| 当前状态 | transaction 的行为 |
| --- | --- |
| 没有事务 | 建立外层事务；每个访问到的 JDBC 数据源各用一条连接，最终依次 commit/rollback |
| 已有事务 | 在每个已登记数据源的连接上建立保存点；成功释放保存点，失败回滚到该保存点 |
| 内层成功，外层随后失败 | 内层修改也随外层全部回滚 |
| 内层失败，外层捕获 | 内层修改已撤销；数据库资源仍有效时，外层可以继续 |
| 内层失败，外层不捕获 | 异常继续向外传播，各层依次回滚 |
| 驱动不支持保存点 | 明确报错，不降级成共享回滚标记或独立提交 |

<a id="ai-relations-transactions-多数据源"></a>
#### 多数据源

一次事务可以访问多个数据源组：

| 数据源 | 在事务中的行为 |
| --- | --- |
| JDBC 等支持事务的数据源 | 第一次访问时登记到本事务（固定使用 master 节点，同一组只用一个节点），之后的请求都用同一条连接；嵌套范围对每个已登记的数据源各建一个保存点 |
| Elasticsearch 等没有事务的数据源 | 不登记，请求立即执行；事务回滚时**不会**撤销这些写入 |

```java
SessionUtil.route().transaction(() -> {
    ModelInsertWrapper.newInstance("order-db", order).execute();
    ModelInsertWrapper.newInstance("stock-db", stockLog).execute();
    ModelInsertWrapper.newInstance("es", searchDoc).execute();   // ES 没有事务：立即写入，回滚也不撤销
    return null;
});
```

提交按数据源第一次登记的顺序依次进行，回滚按相反顺序。**这不是两阶段提交**：如果前面的数据源已经提交、后面的提交失败，已提交的部分无法撤销，后面未提交的会回滚，异常里会附带说明哪些组已经提交。对一致性要求严格的跨库写入，请改用可补偿的业务流程（例如本地消息表）。

禁止将非事务表、DDL 隐式提交或直接操作独立 JDBC 连接视为受本事务保护。

嵌套开始前刷新外层代理修改，再创建保存点并记录代理状态。内层成功前刷新内层代理；内层回滚会恢复已有代理的字段、乐观锁版本和懒加载状态，并丢弃内层回调和缓存失效记录。内层新建的代理在回滚后不能再使用，请重新查询。快照针对 ORM 跟踪的字段赋值，不承诺撤销业务对象内集合、Date 等可变对象的任意原地修改。最外层结束后的代理不能继续自动写回。

<a id="ai-relations-transactions-事务超时"></a>
#### 事务超时

`transaction` 可以传入超时时间。整个事务共用一个截止时间：事务内每条 JDBC 语句执行前，按剩余时间设置 `Statement.setQueryTimeout`（向上取整到秒，至少 1 秒），由数据库驱动在超时后取消语句；如果执行语句时时间已经用完，直接抛出 `SQLTimeoutException`，事务回滚。

```java
import java.time.Duration;

SessionUtil.route().transaction(() -> {
    ModelInsertWrapper.newInstance("mysql", order).execute();
    ModelInsertWrapper.newInstance("mysql", details).execute();
    return null;
}, Duration.ofSeconds(30));
```

| 情况 | 行为 |
| --- | --- |
| 不传超时 | 与原来一致，不设置查询超时 |
| 嵌套事务都设置了超时 | 取所有层中最早的截止时间；内层结束后恢复外层的截止时间 |
| 回调里执行非 SQL 的耗时操作 | 不会被中断；超时只在执行下一条语句时生效。提交本身不受超时限制 |
| 超时值为 0 或负数 | 抛出 `IllegalArgumentException`，不开启事务 |

查询超时的实际效果取决于驱动：多数驱动会在超时后向数据库发送取消请求，长时间持有锁的语句也会被取消。只对 JDBC 数据源生效。

注解同样支持超时（单位秒），规则与上面相同：

```java
@JoinTransaction(timeout = 30)
public void settle() { ... }

@Transactional(timeout = 30)            // 也可以写 timeoutString = "${order.tx-timeout:30}"
public void createOrder() { ... }
```

两种注解都写了超时时以 `@Transactional` 为准；超时为 0 或负数（-1 除外，表示不设置）在启动时报错。

<a id="ai-relations-transactions-spring-事务注解兼容"></a>
#### Spring 事务注解兼容

可以保留 `org.springframework.transaction.annotation.Transactional`。统一的 `JoinTransactionAop` 同时识别它和 `@JoinTransaction`，调用 ORM transaction；没有自定义 Spring 事务管理器，也没有第二套连接上下文。

```java
import org.springframework.transaction.annotation.Transactional;

@Transactional
public void createOrder() throws Exception {
    // Repository / Wrapper 在同一个 ORM 事务内执行。
}
```

**兼容的是注解入口，不是 Spring 完整事务语义。**

- 注解默认值 REQUIRED 表示使用 ORM 自动嵌套保存点规则，不是 Spring REQUIRED 的共享回滚规则。写 `propagation=NESTED`、REQUIRES_NEW 等也不会生效（只打 WARN 日志）。
- 支持 rollbackFor、noRollbackFor 以及两个 ClassName 属性。最具体的匹配规则优先；无匹配时所有异常默认回滚，包括受检异常。noRollbackFor 不会清除数据库资源失效状态。
- 类、接口、方法和组合注解按 Spring 注解解析规则识别；方法声明覆盖类声明。同一方法同时有两种注解，只建立一个范围，使用 Transactional 的显式回滚规则。
- 支持 timeout、timeoutString（整数秒，可以用 `${...}` 占位符），见上文「事务超时」。readOnly 直接忽略，不设置只读连接。
- propagation、isolation、transactionManager/value、label 不生效：每个方法打一次 WARN 日志后忽略，照常使用 ORM 事务（自动嵌套保存点）。写错的超时（0、负数、非整数的 timeoutString）在创建代理时报错。
- JDBC 模块阻止 Boot 自动创建默认 DataSourceTransactionManager；显式启用 `@EnableTransactionManagement` 或注册原生 TransactionInterceptor/事务 Advisor 会与 ORM 切面冲突并启动失败。
- 不使用 Spring 连接绑定、TransactionTemplate、TransactionSynchronizationManager 或 TransactionalEventListener。JdbcTemplate、MyBatis、JPA 不会加入 ORM 事务；业务异步线程也不继承它。
- `@JoinTransaction({"mysql", "other"})` 的数据源列表被忽略并打 WARN 日志；事务按实际访问自动登记数据源，见上文「多数据源」。

<a id="ai-relations-transactions-sql-失败与业务捕获"></a>
#### SQL 失败与业务捕获

可预期的失败操作放进内层 transaction，**在内层范围外捕获**，MySQL、H2、PG 可以使用同一种业务写法：

```java
import com.yulinlin.data.core.exception.DuplicateDataException;

var route = SessionUtil.route();
route.transaction(() -> {
    users.updateProfile();
    try {
        route.transaction(() -> {
            users.insertOptionalRecord();
            return null;
        });
    } catch (DuplicateDataException error) {
        // 内层已回滚；业务允许记录已存在。
    }
    audit.insertRecord();
    return null;
});
```

例中 users/audit 是同一数据源的业务仓库。JDBC 主键/唯一约束冲突抛 `DuplicateDataException`，其他 JDBC 执行错误抛 `OrmException`；前者继承后者，原始 SQLException 保留在 cause 中，可读 SQLState 和错误码。业务回调自身异常保留原类型。

不会给每条 SQL 偷加保存点。MySQL/H2 某些普通语句错误在当前范围内捕获后仍能继续，但不能把这一点推广到所有数据库。PG 发生普通 SQL 错误后，当前范围不能继续执行或提交，必须回滚当前保存点；没有保存点时只能回滚外层事务。即使在 PG 内层吞掉 SQL 异常，内层提交也会失败并尝试回滚保存点。

死锁、连接失效、事务回滚类 SQLState、JDBC 超时、MySQL/MariaDB 锁等待超时以及无法确认连接状态的错误保守标记物理事务失效；catch、保存点或 noRollbackFor 都不能保证恢复。框架不自动重试。

无外层事务时，普通 JDBC 写请求自动包一层事务；`.batch()` 走独立自动提交路径，等待全部已派发任务结束，任一失败就抛异常，已成功数据保留并清理相关缓存。事务内的 `.batch()` 自动使用本事务单连接 JDBC batch，不并行、不独立提交。详见[批量写入](#ai-write-sync-batch)。

当前 ES 保留普通 CRUD 路径，不提供 ORM 物理事务；在事务内访问不登记、立即执行，事务回滚不会撤销这些写入。

<a id="ai-relations-transactions-排查事务是否提交"></a>
#### 排查事务是否提交

开启 `yulinlin.data.transaction-log: true`，默认关闭。嵌套保存点沿用外层事务 ID；SQL 成功或内层成功不等于物理提交，以最外层 JDBC commit/rollback 结果为准。独立批量写入和事务外查询显示 `事务ID=none`，不会伪造整体事务 ID。详见[事务诊断日志](operations/sql-log.md#事务诊断日志)。

<a id="ai-relations-transactions-提交成功回调"></a>
#### 提交成功回调

```java
@Transactional
@JoinSync
public void changeNickname(String id, String nickname) {
    UserEntity user = userRepository.findByIdEq(id);
    user.setNickname(nickname);
    TransactionUtil.afterCommit(() -> security.refresh(id));
}
```

userRepository 和 security 是业务注入的仓库、权限服务。也可调用 `route.afterCommit(action)`。

- 回调登记在当前范围。内层成功后合并进父层，保持注册顺序；内层回滚时丢弃，最外层实际提交后才执行一次。
- 最外层提交顺序：提交前监听 → 代理 flush → JDBC commit/释放 → 清理代理与上下文 → afterCompletion → 缓存失效 → 固定 afterCommit 监听 → 业务回调。
- 回滚、失效或提交失败不发成功通知。提交结果不明确时仍尝试清理缓存。
- 没有活动 ORM 事务时注册回调会报错；具体 Session 的资源事务不等于 ORM 业务事务。
- 清理或某个回调失败仍尝试后续任务，最后抛首个异常，其余放 suppressed。已经提交的数据不会因此回滚，不能盲目重试原始写入。
- 回调同步运行在当前线程，可以开启新的 ORM 事务；这是旧事务完成后的新事务，不是 REQUIRES_NEW。不要修改旧代理。
- 这是进程内通知，不是可靠消息投递；需要可靠投递时由业务使用持久化任务/Outbox。

<a id="ai-relations-transactions-路由是唯一业务入口"></a>
#### 路由是唯一业务入口

Wrapper、Repository、注解和 callback 都通过 RouteSession。具体 Session 的 startTransaction/commitTransaction/rollbackTransaction、保存点方法是底层资源接口，不用于业务手动组合。RouteSession 保留手动生命周期方法以兼容已有调用，必须同线程、按栈配对；推荐统一迁移到 transaction。

同一线程不得混用不同 RouteSession 的事务。一次事务可以跨多个数据源组（每组固定一个 master 节点），但不可跨线程；不提供分布式事务、XA 或自动重试，多数据源提交是逐个进行的，见「多数据源」。

<a id="ai-relations-transactions-迁移说明"></a>
#### 迁移说明

本次属于事务语义变更，需要一起升级 core、jdbc 和数据库模块：

1. 移除业务配置里的 yulinlinTransactionManager、RouteTransactionManager、TransactionListenerManager、EnableTransactionManagement 和额外事务拦截器。
2. Transactional 中的 transactionManager、propagation、isolation 等选项不再生效（只打 WARN 日志），建议删除以免误导；timeout 生效。注解默认对受检异常也回滚，明确需要提交某类业务异常时写 noRollbackFor。
3. 将捕获 Spring DuplicateKeyException/DataAccessException 的业务处理改成 ORM DuplicateDataException/OrmException。
4. 原来依赖“内层失败使外层全部回滚”的业务，继续向外抛异常，或显式标记外层 rollback-only。现在捕获内层异常后可继续。
5. 跨多个 JDBC 数据源的事务现在可以直接写在一个 transaction 里，但提交是逐个进行的，不是原子提交；对跨库原子性有要求时由业务重新设计（例如本地消息表）。
6. 需要整批成功或全回滚时，把 batch 包进 transaction；仅把 parallel-connections 设为 1 不会使事务外 batch 变成原子事务。
7. 自定义 Session 只有真正实现物理事务时才能声明 supportsTransactions；需要嵌套还必须实现保存点。ES 普通 CRUD 不受此限制。

---

下一步：返回[关联与事务主题目录](relations/README.md)。

---

<a id="ai-relations-query"></a>
<!-- source: doc/relations/query.md -->
<a id="ai-relations-query-关联查询"></a>
## 关联查询

[文档首页](README.md) / [关联与事务](relations/README.md)

JoinQuery 级联、动态值、固定值和复杂查询条件。

<a id="ai-relations-query-本页导航"></a>
### 本页导航

- [行为速查](#ai-relations-query-行为速查)
- [用户角色菜单级联](#ai-relations-query-用户角色菜单级联)
- [动态值和固定值](#ai-relations-query-动态值和固定值)
- [复杂查询条件](#ai-relations-query-复杂查询条件)

<a id="ai-relations-query-行为速查"></a>
### 行为速查

| 配置/注解 | 加载 | 修改 |
| --- | --- | --- |
| JoinQuery | 查询结果增强时立即查询关联 | 普通对象，不因此自动写库 |
| JoinQuery + JoinLazy | 框架业务事务内首次访问 getter 时加载 | 仅延迟读取；关联选库仍需要路由 |
| 查询 `.autoUpdate()` | 主对象与关联对象使用同一层代理 | setter 的非 null 修改在提交前写回 |
| 方法/类 `@JoinSync` | 作用域内所有查询等同 `.autoUpdate()` | 必须同时存在框架业务事务 |
| `yulinlin.data.auto-update=true` | 全局查询默认自动更新 | 可由单次 `.autoUpdate(false)` 覆盖 |

ORM 查询得到的模型统一由 EntityProxyFactory 增强。一个实体最多只有一层代理；同一拦截器处理 JoinLazy getter 与持久化 setter，不再叠加 LazyProxy/SyncProxy。自己 new 出来的 DTO 仍需调用 RouteSession 的兼容代理入口。

<a id="ai-relations-query-用户角色菜单级联"></a>
### 用户角色菜单级联

以下完整 DTO 放在 demo.dto.RouterDetails。引用的三个业务实体必须由应用提供，不依赖 admin 模块；每个目标实体需有表映射、无参构造、getter/setter 和明确类型的 ID。

| 实体 | 示例契约 |
| --- | --- |
| demo.domain.SysUserEntity | String id、username、nickname；List<String> sysRoleIds |
| demo.domain.SysRoleEntity | String id；List<String> sysMenuIds |
| demo.domain.SysMenuEntity | String id；菜单显示属性 |

sysRoleIds/sysMenuIds 的元素类型必须与目标 id 一致，字段与表中 JSON/集合存储匹配。Lombok Data 需要业务项目配置注解处理。

```java
package demo.dto;

import com.yulinlin.data.core.anno.JoinQuery;
import demo.domain.SysUserEntity;
import demo.domain.SysRoleEntity;
import demo.domain.SysMenuEntity;
import lombok.Data;
import java.util.List;

@Data
public class RouterDetails {
    private String username;
    private String loginType;

    @JoinQuery(primary = "username", value = "${username}")
    private SysUserEntity user;

    @JoinQuery(primary = "id", value = "${user.sysRoleIds}")
    private List<SysRoleEntity> roles;

    @JoinQuery(primary = "id", value = "${roles.sysMenuIds}")
    private List<SysMenuEntity> menus;

    public RouterDetails() { }
    public RouterDetails(String username, String loginType) {
        this.username = username;
        this.loginType = loginType;
    }
}
```

业务方法体片段，username/loginType 已由调用方提供：

```java
import com.yulinlin.data.core.session.SessionUtil;
import demo.dto.RouterDetails;

RouterDetails details = SessionUtil.callable("mysql", () ->
        SessionUtil.route().getLazyProxy(new RouterDetails(username, loginType)));
```

这个类没有 JoinLazy，入口会立即尝试加载 user、roles、menus。getLazyProxy 的名称不代表所有字段都延迟。

即时关联按反射字段顺序处理，不是依赖拓扑排序。示例按 user → roles → menus 放置，但复杂图不能仅靠反射顺序保证正确，必要时分步查询或采用下面的懒字段方案。路由的默认递归深度保护是 6，不等于循环关联可以安全展开。

<a id="ai-relations-query-动态值和固定值"></a>
#### 动态值和固定值

| JoinQuery.value | 含义 |
| --- | --- |
| "${username}" | 当前对象 username |
| "${user.sysRoleIds}" | 当前对象 user 的角色 ID |
| "${roles.sysMenuIds}" | 遍历 roles 汇集菜单 ID |
| "username" | 固定字符串，不是当前属性值 |

动态取值必须带 ${...}，不能按其他 ORM 的属性名规则猜测。primary 是目标匹配属性，默认 id，不要求一定是物理主键。

放在数据库实体里的关系属性加 `@JoinField(exist = false)`，避免被当作列。纯组装 DTO 可以没有 JoinTable，但目标实体仍需完整映射和实际表。

List/Set 的元素类型必须可推断，不使用原始 List、List<?> 或不明确泛型。无匹配时单对象为 null，集合为空；单对象匹配键应保证唯一，否则取第一条。

<a id="ai-relations-query-复杂查询条件"></a>
#### 复杂查询条件

`wheres` 用于根据当前父对象的多个属性构造关联查询。下面的对象会查询指定视频下、状态可见、创建时间较新且正文包含关键词的前 20 条评论：

```java
package demo.dto;

import com.yulinlin.data.core.anno.ConditionEnum;
import com.yulinlin.data.core.anno.JoinOrder;
import com.yulinlin.data.core.anno.JoinQuery;
import com.yulinlin.data.core.anno.JoinWhere;
import demo.domain.CommentEntity;
import lombok.Data;

import java.util.List;

@Data
public class VideoCommentDetails {
    private String videoId;
    private List<Integer> visibleStatuses;
    private String keyword;
    private String createdAfter;
    private String createdBefore;

    @JoinQuery(
        wheres = {
            @JoinWhere(name = "videoId", value = "${videoId}"),
            @JoinWhere(
                name = "status",
                value = "${visibleStatuses}",
                condition = ConditionEnum.in
            ),
            @JoinWhere(
                name = "content",
                value = "${keyword}",
                condition = ConditionEnum.like
            ),
            @JoinWhere(
                name = "crtTime",
                value = "${createdAfter}",
                condition = ConditionEnum.gte
            ),
            @JoinWhere(
                name = "crtTime",
                value = "${createdBefore}",
                condition = ConditionEnum.lte
            )
        },
        order = @JoinOrder(name = "crtTime", asc = false),
        size = 20
    )
    private List<CommentEntity> comments;
}
```

创建条件对象并执行关联增强：

```java
VideoCommentDetails details = new VideoCommentDetails();
details.setVideoId("video-1001");
details.setVisibleStatuses(List.of(1, 2));
details.setKeyword("Java");
details.setCreatedAfter("2026-10-01 00:00:00");
details.setCreatedBefore("2026-11-01 00:00:00");

VideoCommentDetails result = SessionUtil.callable("mysql", () ->
        SessionUtil.route().getLazyProxy(details));

List<CommentEntity> comments = result.getComments();
```

该示例等价于以下逻辑条件：

```sql
video_id = ?
AND status IN (?, ?)
AND content LIKE ?
AND crt_time >= ?
AND crt_time <= ?
ORDER BY crt_time DESC
LIMIT 20
```

`name` 写目标实体的 Java 属性名，字段到数据库列名的转换仍由 `@JoinField` 和具体数据源解析器完成。`value = "${...}"` 从当前父对象取值；不带 `${}` 的值会作为固定字符串，例如 `@JoinWhere(name = "type", value = "PUBLIC")`。

值为 `null`、空字符串或空集合的条件会被忽略；如果所有动态条件都没有值，框架返回空关联结果，不会退化成无条件全表查询。`ConditionEnum.in` 的值必须是集合或数组属性，其元素会展开并去重。

当前 `wheres` 中的条件统一按 AND 使用，并且每个父对象单独构造查询。因此列表场景可能产生 N+1，不享受普通 `primary/value` 分支的批量 IN 分配。`JoinWhere.and()` 当前没有接入代理查询；`between` 也不应在 `wheres` 中使用，需要范围条件时分别写 `gte` 和 `lte` 两个父对象属性。

关联计数使用 `model` 指定被统计的实体，字段使用 `Long`：

```java
@JoinQuery(
    model = CommentEntity.class,
    wheres = {
        @JoinWhere(name = "videoId", value = "${videoId}"),
        @JoinWhere(name = "status", value = "${visibleStatuses}", condition = ConditionEnum.in)
    }
)
private Long visibleCommentCount;
```

这里的 `model` 会进入 `count()` 分支，不是用来替代 `List<CommentEntity>` 泛型声明的通用参数。

---

下一步：返回[关联与事务主题目录](relations/README.md)按需选择相关专题。

---

<a id="ai-relations-lazy"></a>
<!-- source: doc/relations/lazy.md -->
<a id="ai-relations-lazy-懒加载与批量预加载"></a>
## 懒加载与批量预加载

[文档首页](README.md) / [关联与事务](relations/README.md)

首次访问触发加载；主键关系按 IN 批量预加载。

<a id="ai-relations-lazy-本页导航"></a>
### 本页导航

- [懒加载](#ai-relations-lazy-懒加载)
- [列表批量预加载](#ai-relations-lazy-列表批量预加载)

<a id="ai-relations-lazy-懒加载"></a>
### 懒加载

在上面的三个关联字段上各加 JoinLazy；其余类结构不变：

```java
import com.yulinlin.data.core.anno.JoinLazy;

@JoinLazy
@JoinQuery(primary = "username", value = "${username}")
private SysUserEntity user;

@JoinLazy
@JoinQuery(primary = "id", value = "${user.sysRoleIds}")
private List<SysRoleEntity> roles;

@JoinLazy
@JoinQuery(primary = "id", value = "${roles.sysMenuIds}")
private List<SysMenuEntity> menus;
```

在创建它的同一线程、同一框架业务事务中读取所需字段：

```java
SessionUtil.route().transaction(() ->
        SessionUtil.callable("mysql", () -> {
            RouterDetails details = SessionUtil.route()
                    .getLazyProxy(new RouterDetails(username, loginType));
            var user = details.getUser();
            var roles = details.getRoles();
            var menus = details.getMenus();
            // 在事务内将所需字段复制到普通响应 DTO。
            return null;
        }));
```

也可在 Spring Service public 方法上用 JoinTransaction，经代理调用。业务事务统一通过 RouteSession 开启，事务注解也接入同一入口。具体 JdbcSession 只处理自己的连接资源，不再反向调用管理器或独立创建业务上下文；关联查询与代理写回均通过 RouteSession 解析来源组和执行。

- 没有框架业务事务时，JoinLazy 字段会被跳过，不自动改成立即查询。
- getter 才触发加载，直接访问字段或原始对象不是等价调用。
- 未加载字段在事务外、其他线程或新事务读取会报错；已加载数据可在事务后读取。
- 不直接把未加载代理交给 Controller JSON 序列化或异步任务。
- 代理类不能是 final/record；需要无参构造，相关 getter/setter 可被 CGLIB 覆盖。
- 一次成功加载包括 null/空结果，不反复查询；失败不标记完成，可重试；显式 setter 值不被后续批量赋值覆盖。
- 循环懒加载会报错，仍应避免循环图。

<a id="ai-relations-lazy-列表批量预加载"></a>
### 列表批量预加载

普通关联会汇集同批父对象的关联键，去重后按 IN 分批查询，再按目标属性建立索引分配。默认 batchSize 为 512，表示每批去重键数，不是结果行数或事务提交大小。

同一次 selectList 的懒代理共享上下文，首次访问某个关联 getter 时为同批对象加载该字段，不逐个父对象发查询。手动 DTO 列表一次性传入：

```java
SessionUtil.route().transaction(() ->
        SessionUtil.callable("mysql", () -> {
            var details = SessionUtil.route().getLazyProxy(
                    java.util.List.of(new RouterDetails("alice", "password"),
                                      new RouterDetails("bob", "password")));
            details.getFirst().getUser(); // 汇集 alice/bob 查询并分配。
            details.get(1).getUser();     // 这一批已加载，不再单独查 bob。
            return null;
        }));
```

这段使用的是加过 JoinLazy 的 RouterDetails。不要逐个 getLazyProxy(dto)，否则不是同一批。不同查询结果不自动合并。

`@JoinQuery(value = "${ids}", batchSize = 256)` 可调每批 IN 键上限。关联集合不保证输入 ID 顺序；复杂 wheres/model 分支仍可能 N+1，不把全部关联规则都描述成自动 IN。

---

下一步：返回[关联与事务主题目录](relations/README.md)按需选择相关专题。

---

<a id="ai-relations-auto-update"></a>
<!-- source: doc/relations/auto-update.md -->
<a id="ai-relations-auto-update-代理自动更新"></a>
## 代理自动更新

[文档首页](README.md) / [关联与事务](relations/README.md)

事务内 setter 跟踪、代理生命周期及限制。

<a id="ai-relations-auto-update-本页导航"></a>
### 本页导航

- [自动更新](#ai-relations-auto-update-自动更新)
- [会话与代理边界](#ai-relations-auto-update-会话与代理边界)
- [修改跟踪的限制](#ai-relations-auto-update-修改跟踪的限制)
- [常见问题](#ai-relations-auto-update-常见问题)

<a id="ai-relations-auto-update-自动更新"></a>
### 自动更新

自动更新捕获事务内的 setter 修改，在事务边界刷新到数据库，不是每次 setter 立即执行 SQL，也不是后台线程写入。`ProxyChanges` 按需保存在 RouteSession 的统一 `TransactionContext` 中，代理工厂不维护独立事务 ThreadLocal；主对象和懒加载出的关联代理共用这份记录。单次查询开启：

```java
SessionUtil.route().transaction(() ->
        SessionUtil.callable("mysql", () -> {
            DemoUser user = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
                    .autoUpdate()
                    .eq("id", id)
                    .selectOne();
            if (user == null) throw new IllegalStateException("user not found");
            user.setStatus(1);
            return null;
        }));
```

没有 ORM 业务事务时，`.autoUpdate()` 会在执行 SQL 前提示“请开启事务”。setter 只保存脏字段的最终非 null 值，不为每次修改创建 Runnable；写回按实体类型合并为 JDBC 批处理，使用当前事务的同一连接，保留主键校验和乐观锁，不拆多连接。

嵌套开始前先刷新外层修改，再建立保存点；内层成功时刷新内层修改并释放保存点，但数据库仍等最外层提交。内层回滚会恢复已有代理的字段、版本和懒加载状态，内层新建的代理失效，需要重新查询。最外层提交前刷新剩余修改；最外层回滚丢弃待写记录，不承诺还原已脱离事务的 Java 对象。保存点快照只恢复 ORM 跟踪的字段赋值，不撤销可变对象内部的任意修改。这些更新不能放进 `afterCommitTasks`。

全局开启：

```yaml
yulinlin:
  data:
    auto-update: true
```

全局开启后，可更新实体的查询都必须处于事务中。单次查询可用 `.autoUpdate(false)` 明确返回普通对象。

方法或类级入口：

```java
@Transactional
@JoinSync
public void rename(String id, String name) {
    DemoUser user = ModelSelectWrapper.newInstance("mysql", DemoUser.class)
            .eq("id", id)
            .selectOne();
    user.setName(name);
}
```

`@JoinSync` 只开启当前调用作用域的自动更新，不创建事务；需配合 `@Transactional`、`@JoinTransaction` 或 `RouteSession.transaction(...)`。它不再允许标在字段上。

在 Spring 项目中，推荐把 `@Transactional` 和 `@JoinSync` 一起放在 Service 的 public 业务方法上，让查询、setter 修改与提交共享同一个边界。Repository 保持查询声明，通常只配置 `@JoinCache` 和必要的 `@JoinSession`。Repository 方法也可用 `@JoinSync` 精确指定该查询返回代理，但后续 setter 必须仍位于外层 Service 的活动事务内；不建议把它当作默认分层方式。代理对象不能在创建它的事务结束后继续自动更新。只读 Service 不需要 `@JoinSync`。Repository 完整示例见[ORM 开发](#ai-orm-repository-service-与-repository-的职责边界)。

主对象的关联查询继承相同策略。懒字段首次 getter 得到的实体或集合元素也是同一层代理，因此在原事务内调用关联实体 setter 同样会写回对应表。

通常直接使用 `.autoUpdate()` 或 `@JoinSync`，不再手动调用 `getSyncProxy`；旧公开方法只用于已有代码迁移。

<a id="ai-relations-auto-update-会话与代理边界"></a>
### 会话与代理边界

字段可以指定独立会话，下面是已有 DTO 中的字段片段：

```java
import com.yulinlin.data.core.anno.JoinSession;

@JoinSession("sqlite")
@JoinQuery(primary = "id", value = "${localUserId}")
private LocalUserEntity localUser;
```

LocalUserEntity 与 localUserId 由业务提供。未指定时关联上下文保留创建时的来源组；后续 getter 即使进入其他会话栈，也使用原组。同步更新也按原组执行。

| 参数 | 当前范围 |
| --- | --- |
| order | 普通关联排序；跨批 Java 合并与数据库 collation 不一定一致 |
| batchSize | 普通 IN 的键数上限 |
| wheres | 按父对象构造复杂条件，可能逐对象查 |
| size | 正值只在 wheres/model 分支分页，不作用于普通 primary/value 分支 |
| model | 当前进入 count 分支，不是替代集合泛型的通用参数 |

<a id="ai-relations-auto-update-修改跟踪的限制"></a>
#### 修改跟踪的限制

- 目标必须是可更新实体，有完整非 null 主键；创建/提交校验主键，禁止代理改主键。
- 只捕获真正持久化属性的单参数 setter；普通方法、直接写字段、修改原对象不自动同步。
- null 跳过：setX(null) 不清列，并取消此前该字段的待同步值。
- 集合 add、Map.put、嵌套对象原地变化不自动跟踪，需要调用持久化属性 setter 或显式更新。
- 未调用的 setter 不产生部分更新，未修改的 0/false/初始化值不会被全部覆盖到数据库；设回原值不会产生更新。
- setter 捕获对象引用，不是深快照；setter 后原地修改同一对象可能改变最终编码值。
- 支持的 Integer/int、Long/long 版本字段按原始版本条件递增；写入数不匹配视为乐观锁失败，不承诺全部 Wrapper 都具备相同版本机制。
- 代理绑定原始线程与统一业务事务上下文，结束后不能继续 setter 修改。缓存保存未增强数据，读取时复制并创建当前查询代理，不能复用旧事务代理。

同步写回统一发生在框架物理提交前，不依赖 Spring 的提交回调。`@Transactional` 只适配到同一路由事务，目前 `readOnly=true` 会在进入业务方法前被拒绝；普通只读查询无需声明该属性。高级传播与分布式一致性仍按 [ORM 开发](#ai-relations-transactions-事务使用)的边界理解。

<a id="ai-relations-auto-update-常见问题"></a>
### 常见问题

| 问题 | 检查 |
| --- | --- |
| 关联没有数据 | ${...}、源属性、泛型、键类型、目标表与会话 |
| 懒字段一直为 null | 是否经过代理入口、配置路由并处于框架业务事务中，是否访问 getter |
| 提示原始事务不一致 | 是否跨线程、事务外读取或把旧代理带进新事务 |
| 列表查询仍很多 | 是否同批入口，是否使用复杂 wheres/model 分支 |
| setter 后没更新 | 是否同步代理、原始事务、非 null 值与可靠主键 |
| 缓存命中复制失败 | 模型是否满足深克隆边界，是否包含流/连接等资源 |

实现职责与验证范围在 [内部维护](internal/README.md)，不要把历史测试记录解释成当前全部业务示例已运行。

---

下一步：返回[关联与事务主题目录](relations/README.md)按需选择相关专题。

---

<a id="ai-write-sync-incremental"></a>
<!-- source: doc/write-sync/incremental.md -->
<a id="ai-write-sync-incremental-增量同步"></a>
## 增量同步

[文档首页](README.md) / [批量与同步](write-sync/README.md)

轻量异步同步、实体规则、状态恢复及一致性限制。

补齐历史数据请阅读[人工全量与主键续传](#ai-write-sync-full)，按要求业务停写后操作。

<a id="ai-write-sync-incremental-本页导航"></a>
### 本页导航

- [数据源增量同步](#ai-write-sync-incremental-数据源增量同步)
- [实体通配符](#ai-write-sync-incremental-实体通配符)
- [执行语义](#ai-write-sync-incremental-执行语义)
- [状态与人工恢复](#ai-write-sync-incremental-状态与人工恢复)
- [一致性与第一版边界](#ai-write-sync-incremental-一致性与第一版边界)

<a id="ai-write-sync-incremental-数据源增量同步"></a>
### 数据源增量同步

`data-sync` 是可选模块。增量模式把经过框架 RouteSession 的写请求，在源事务提交成功后异步重放到目标组；复用 `INode`，不把 MySQL SQL 原文发送给 PostgreSQL。另提供 MySQL/PostgreSQL 全量 API，按主键分页复制，并在目标库保存检查点。

当前采用**轻量同步：日常增量正常运行，全量只在人工维护时调用**。启动只校验数据源组并启动增量消费，不扫描实体或执行全量。内部暂停的是增量消费者，不是业务接口或数据库写权限；全量前必须由业务停写，不能把暂停消费当作不停写同步方案。

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>data-sync</artifactId>
    <version>3.0</version>
</dependency>
```

先按[多数据源注册](#ai-datasources-routing)配置 MySQL、PostgreSQL 两个数据源。`source` / `target` 是框架注册的 **group**，不是 Spring DataSource Bean 名；规则内未注册组会阻止同步模块启动。业务表需通过原有 Schema 配置或迁移脚本准备；全量 API 只自动创建自身的进度表。

```yaml
yulinlin:
  sync:
    enabled: true                  # 默认 false；不引入模块或关闭时不注册同步过滤器
    capacity: 10000                # 每条规则最多保留的写节点数，不是字节数
    full-batch-size: 1000           # 全量 API 每批读取/提交条数，1～10000；与增量 capacity 无关
    rules:
      - name: video-search         # 可省略，默认 mysql->postgresql
        source: mysql
        target: postgresql
        entities:
          - com.example.video.VideoEntity
          - com.example.video.CommentEntity
```

<a id="ai-write-sync-incremental-实体通配符"></a>
#### 实体通配符

`entities` 按写请求 `fromClass.getName()` 匹配并按类缓存结果；增量模式不扫描实体包。表达式是 Java 完整类名，不是表名：

| 表达式 | 含义 |
| --- | --- |
| `com.example.video.VideoEntity` | 指定类 |
| `com.example.video.*` | 当前包内的类，不跨包 |
| `com.example.video.**` | 当前包及子包内的类 |
| `com.example.*.entity.**` | 中间一级包通配，entity 下递归 |
| `com.example.video.*Entity` | 当前包下以 Entity 结尾的类 |

`**` 必须独占一个包段；多个表达式命中同一类只生成一个规则任务。不同规则可以分别转发到不同目标。规则名称不能重复，同一 source/target 应合并在一条规则内；entities 为空、源目标相同、capacity 非正数均启动报错。实体来自继承父类、DTO 或业务投影时，匹配的仍是本次请求的实际 fromClass，不会自动改成其父类。

<a id="ai-write-sync-incremental-执行语义"></a>
#### 执行语义

1. 普通写入保持 Model/Request 用法；命中同步规则的 `.batch()` 请求必须放进显式 `route.transaction(...)`，否则在写入前拒绝。独立批次部分成功时无法准确重放整批，因此同步源不使用这一模式。
2. RouteSession 的 `before` 已确定最终源组、表名和节点；实际写后过滤器生成独立快照，不保留业务 root。事务或嵌套保存点回滚会丢弃所属范围的提交回调。
3. 最外层提交成功后立即尝试入队，不等待凑批。每条规则只有一个顺序消费者，不同规则可并发。
4. 目标通过 `RouteSession.replayWrite` 直接重放已准备节点：保留源 ID/字段值，跳过业务 beforeWrite/afterWrite 过滤器，不再次补 ID/默认时间，不递归产生同步任务。目标事务、缓存失效和 SQL 日志仍然生效。

目标的租户隔离、改表名等业务过滤器也不会执行，因此只向明确授权、结构映射兼容的目标组同步。两个数据源应使用相容的字段映射与命名规则，不能借目标过滤器重新改写源表名。目标缓存失效默认跟随其配置，请求显式 clearCache 值会保留。

| 写入类型 | 第一版行为 |
| --- | --- |
| 插入 | 重放相同 ID/值，不是 upsert；目标有重复主键时正常报错并暂停 |
| 任意条件更新/删除 | 重放相同条件与字段节点，包括 inc/dec；影响行数为 0 也可以重放 |
| 批量操作 | 源端须有显式事务；一个任务携带该请求的节点集合，目标 JDBC 单连接提交，不继承独立 batch 提示；容量按节点数计 |
| `.queue()` | 排队时不捕获，后台实际执行、事务提交后才入同步队列 |
| EntityCounter | 捕获聚合后实际执行的写请求，不捕获每一次 submit |
| 懒同步代理 | 代理在提交阶段实际刷出的框架写请求也登记同步任务 |
| 自定义 SQL / fromClass=null 或 Object.class | 不自动同步 |
| 混入原始 Expression、第三方自定义节点 | 不静默复制：快照失败，规则暂停并报告可能缺口 |

节点结构由模块独立复制，普通字段值复用 lang 深克隆；无需实体实现 Serializable。日期、集合、Map、原子数字等沿用深克隆能力。无法深克隆的自定义值（例如当前不支持的 record 或没有适用构造器的 Bean）会报告失败，不会共享可变引用冒充快照。同步目标不执行对象生命周期钩子，节点中的源字段值才是同步内容。

<a id="ai-write-sync-incremental-状态与人工恢复"></a>
#### 状态与人工恢复

通过注入 `com.yulinlin.sync.SyncManager` 查看状态，不提供管理页面或 HTTP 管理端点：

```java
// 方法体片段，syncManager 由 Spring 注入。
List<SyncStatus> statuses = syncManager.statuses();
```

状态包含规则、源/目标、STARTING/RUNNING/FULL_SYNC/PAUSED/CLOSED、待处理任务数/节点数、完成任务数、拒绝请求数、失败任务 ID、最近错误及 `requiresRepair`。RUNNING 表示规则启用，不代表此刻正在执行 SQL；没有任务时不会创建轮询线程。该接口展示增量规则，不列出进度表中的全部全量任务。

- 目标执行失败或任务确认失败：保留队列头，暂停规则，不自动重试、不让后续任务越过。其他规则不受影响。
- 暂停期间仍可接收新任务，达到容量后拒绝并记录缺口。执行中和失败头任务也占容量；单个请求超过容量同样拒绝。
- 源提交后的队列满、存储失败不会回滚源事务，也不使业务“自动重试插入”；模块输出中文 ERROR 并更新状态。快照失败也会暂停并标记可能缺口，即便之后源事务回滚，该告警也不会自动解除。
- `requiresRepair=false` **不表示目标一定没提交**。执行报错也可能需要人工确认，尤其是 inc/dec 和提交结果不确定的情况。

人工确认数据已修复、重试不会重复执行后才调用：

```java
syncManager.resumeAfterRepair("video-search", false); // 保留并重试头任务
// 二选一：确认失败头任务已在目标提交，或已经人工补齐其影响：
syncManager.resumeAfterRepair("video-search", true);  // 丢弃该失败头任务，继续后续任务
```

`true` 只允许存在失败任务 ID 时使用，不会把“队列满”的正常头任务随意丢弃。调用表示用户已经核对并修复全部缺口，不是自动修复或自动对账。暂停不自动冻结源库；修复期间宜暂停相关源写入。

<a id="ai-write-sync-incremental-一致性与第一版边界"></a>
#### 一致性与第一版边界

- 这叫**请求级单向增量同步**，不是 CDC/数据库复制。只捕获 RouteSession 写入，不捕获数据库客户端、触发器、原生 JDBC 或其他应用直接改库。
- 增量本身不补历史；可在停写窗口用全量 API 准备初始数据。相同条件在不同库可能命中不同记录，受初始数据、同步延迟、比较规则、排序和时间表达式影响。
- 每条规则仅保证任务入队顺序，不保证源端并发事务内部的执行顺序。一个源事务中的多次请求是多个目标事务，不保证跨请求原子性；目标再次被其他业务修改也可能产生差异。
- 内置存储是进程内有界队列；源提交到入队之间、进程崩溃和关闭时都可能丢任务，没有持久化历史、exactly-once 或跨库回滚保证。capacity 限制节点数，不限制单个字段字节数，也不覆盖提交前事务持有的快照。
- 关闭只停止接收/调度，不强行打断正在执行的目标事务；剩余内存任务记录警告，不承诺排空。重新启动不会自动恢复失败状态与积压，需人工对账。
- 不做双向冲突处理，也不做级联转发：A→B 的重放不会触发 B→C。需要多个目标时直接配置 A→B、A→C。
- 全量是按实体主键复制/覆盖，不删除目标额外记录，不是完整数据库备份；只提供人工 API，不提供启动自动全量、创建时间筛选、在线一致性快照或自动对账。全量检查点不等于增量队列具备持久化可靠性。

模块回归位于 data-sync/src/test/java；[事务范围测试](../data-sync/src/test/java/com/yulinlin/sync/SyncTransactionScopeTest.java)覆盖嵌套回滚、提交后入队、独立写入及查询/写入拦截分离。内存回归不等于真实 MySQL/PostgreSQL 服务端组合验证。

---

下一步：返回[批量与同步主题目录](write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-full"></a>
<!-- source: doc/write-sync/full.md -->
<a id="ai-write-sync-full-人工全量同步与续传"></a>
## 人工全量同步与续传

[文档首页](README.md) / [批量与同步](write-sync/README.md)

全量由人工调用，基于主键进度续传；操作前必须业务停写。

前置配置与失败恢复见[增量同步](#ai-write-sync-incremental)。这里是人工全量，不是业务持续写入期间的无缝快照同步。

<a id="ai-write-sync-full-本页导航"></a>
### 本页导航

- [全量 API：自动读取主键进度](#ai-write-sync-full-全量-api自动读取主键进度)
- [人工全量流程：业务停写，内部暂停增量](#ai-write-sync-full-人工全量流程业务停写内部暂停增量)

<a id="ai-write-sync-full-全量-api自动读取主键进度"></a>
### 全量 API：自动读取主键进度

完成下面的停写、排空步骤后，注入 `com.yulinlin.sync.DataSyncClient` 调用；无需自己查询最后一条记录或记录主键。人工 API 不要求实体命中增量 `entities`，调用方显式传入实体类，并自行确认权限和迁移范围：

```java
import com.yulinlin.sync.DataSyncClient;
import com.yulinlin.sync.SyncResult;
import org.springframework.stereotype.Service;

@Service
public class VideoSyncService {
    private final DataSyncClient dataSyncClient;

    public VideoSyncService(DataSyncClient dataSyncClient) {
        this.dataSyncClient = dataSyncClient;
    }

    // 前提：已停写、在途事务结束、相关增量队列排空。
    // 不加 @Transactional；人工触发后台维护任务，方法阻塞到完成或失败。
    public SyncResult syncVideos() {
        return dataSyncClient.sync("mysql", "postgresql", VideoEntity.class);
    }

    // 明确开启新一轮：从头复制，但不清空目标表。
    public SyncResult restartVideos() {
        return dataSyncClient.restart("mysql", "postgresql", VideoEntity.class);
    }
}
```

仅用人工 API 时可以不配置增量规则：

```yaml
yulinlin:
  sync:
    enabled: true
    full-batch-size: 1000
    rules: []
```

| 调用 / 状态 | 行为 |
| --- | --- |
| 首次 `sync(source, target, class)` | 主键升序，从第一批开始 |
| 中断或失败后再次 `sync(...)` | 保持停写且源数据未变化时，从 `主键 > 最后成功主键` 继续，不使用 OFFSET；若已恢复写入，先核对是否需 `restart` |
| 已完成后再次 `sync(...)` | 返回已有完成结果，本次复制数为 0；不会自动追加源库新增数据 |
| `restart(...)` | 新任务 ID、清零该任务进度，从头按主键新增或覆盖；不删除目标额外数据 |
| 映射、主键结构或实际连接指纹变化 | 拒绝沿用旧进度，核对后使用 `restart` |
| 检测到全量期间源写入 | 暂停相关增量规则，全量进度标记 `RESTART_REQUIRED`；停写、人工修复并排空规则后 `restart`，不能直接续传 |

`SyncResult` 返回 `taskId/source/target/entity/status/lastPrimaryKey/completedRows/rowsThisRun/batchesThisRun/elapsedMillis`。`completedRows` 是本轮累计复制的源行数，`rowsThisRun` 是这次调用确认提交的源行数，不是数据库 UPDATE 的 changed-rows；覆盖相同值也计入复制数。失败会抛异常，并保留可恢复的检查点。

**主键与字段要求：**

- 使用完整单表 `@JoinTable` 实体，主键声明 `@JoinMeta(primaryKey = true)`，且与两端实际单列主键一致；不要求实体 `autoSchema=true`。
- 主键支持 `String`、byte/short/int/long 及其包装类、`BigInteger`；不支持复合主键、浮点主键、UUID Java 类型。主键不能为空，需保持稳定；字符串按源数据库排序，不执行数字“+1”。
- 复制实体声明的持久化字段，包括 `null`、`update=false`、ID 和时间；跳过 `exist=false`、计算字段、关联加载字段。使用源 CoderManager 解码、目标 CoderManager 编码，复用对应 Session 的值读取/绑定策略。
- 拒绝聚合投影和 JoinTableList 联表实体。不经过业务过滤器、代理、自动补时间或增量回放；不能依赖租户过滤器限制迁移范围，也不支持动态分表。应由有权限的维护代码调用，模块不公开 HTTP 管理接口。
- 仅支持 MySQL/PostgreSQL。目标 MySQL 业务表与进度表必须是 InnoDB；触发器、生成列、自增序列、额外唯一约束、字段范围和排序规则需人工确认。复制显式主键不会自动调整 PostgreSQL sequence；序列型主键后续插入前应自行校准。

**进度、事务和日志：**

进度存入目标连接默认库/schema 的 `yulinlin_sync_progress`，任务按源 group + 目标 group + 实体类区分；每个任务只保存最新一轮进度，不保存所有历史轮次。需要该表的建表和读写权限，业务表需 SELECT/INSERT/UPDATE 权限。每批数据和检查点使用同一目标连接提交，失败回滚本批；已提交批次不回滚。目标按主键区分 INSERT/UPDATE，不使用 MySQL 任意唯一键冲突覆盖。每批提交后主动清理目标实体缓存。

运行全量时持有源、目标各一个维护连接；目标事务按批提交，不使用多连接批处理。相同任务通过目标库会话锁防止重复运行。进程异常退出后可续传，连接断开后的锁释放以数据库为准；持久化 RUNNING 不代表仍有工作线程。不要同时用不同 group 别名/不同实体启动对同一物理表的全量任务。

日志示例（数值仅示意）：

```text
全量同步开始 源=mysql 目标=postgresql 实体=com.example.VideoEntity 任务=... 每批=1000 恢复主键=2000 累计完成=2000
全量同步进度 源=mysql 目标=postgresql 实体=com.example.VideoEntity 本批=1000 本次完成=1000 累计完成=3000 最后成功主键=3000 本批耗时=120ms
全量同步完成 源=mysql 目标=postgresql 实体=com.example.VideoEntity 本次完成=1000 累计完成=3000 批次=1 总耗时=135ms
```

不预先 COUNT 全表，所以不提供百分比。异常日志提示排查和续传；提交确认异常时，以目标进度表实际值为准，不用旧内存游标覆盖已提交进度。

<a id="ai-write-sync-full-人工全量流程业务停写内部暂停增量"></a>
### 人工全量流程：业务停写，内部暂停增量

按下面的顺序操作，无需业务再写一套暂停/恢复增量消费者的代码：

1. **业务停写**：关闭相关源/目标业务写入口，覆盖所有应用实例、定时任务及其他程序的写入。先停止产生新任务，再让 EntityCounter、`.queue()` 和在途事务处理完；不能只暂停 HTTP 接口。
2. **排空增量**：保持增量消费正常运行，等待提交后的同步任务完成。用 `syncManager.statuses()` 核对写向本次目标组的规则无积压、无错误。不要先关闭整个同步模块，否则不能排空。
3. **人工调用**：在业务事务之外调用 `sync(source, target, class)`，需要重新覆盖全部历史数据时调用 `restart(...)`。API 会再次检查规则是否空闲；尚在执行、积压、已暂停或被其他全量占用时直接报错，不自动等待、不丢弃任务。状态计数只是观察入口，最终以 API 检查为准。
4. **内部暂停**：检查通过后，本进程所有写向该目标 group 的增量规则进入维护保护，不再调度消费；不只是当前实体或当前源组。随后逐批复制，业务行与检查点同批提交。
5. **完成并恢复**：API 正常返回时释放内部维护保护，未处于错误暂停状态的规则恢复正常调度。核对结果、日志和规则状态后，再由业务恢复写入。正常全量完成不需要调用 `resumeAfterRepair`。

**内部暂停不等于业务停写。** 不会拦截用户请求、不撤销源事务，也不会停止其他应用实例、原生 SQL 或数据库客户端的修改。若其他源组的规则也写向这个目标 group，同样需要协调它们的停写。目标读取未被禁止，但全量按批提交，期间可能看到部分新、部分旧的数据，不能把它当作整表原子切换。

| 情况 | 内部处理 | 业务操作 |
| --- | --- | --- |
| 全量正常完成 | 释放维护保护，正常规则恢复调度 | 核对后恢复写入 |
| 普通读取/写入失败，没有源写入冲突 | 回滚未提交批次，保留已提交进度；退出时释放维护保护，正常规则可再次调度 | 保持停写，排查后续传；不能因为消费者已恢复就认定全量成功 |
| 全量期间检测到匹配规则的源写入或提交 | 标记冲突、暂停相关增量规则；全量任务处理中检测到冲突会中止并记录需要重做 | 保持停写，人工核对、修复和处理积压，再 `restart`；不要盲目重放 inc/dec |
| 进程退出 | 全量检查点已落在目标库；内存增量任务和运行状态不保证保留 | 重启后先确认数据及缺口，不把“队列空了”当作已同步成功 |

失败恢复期间也需保持停写；如果期间已恢复写入，旧游标之前的数据可能变化，需要核对并重新全量。全量不会删除目标额外记录，漏同步的删除仍需人工清理。正常匹配规则之外、其他进程或原生 SQL 的修改可能检测不到，因此这**不是不停机快照与 CDC 无缝衔接**。

启动自动全量及其扩展入口已移除；升级时删除旧配置中的 `rules[].full`，不再填写 true/false。`full-batch-size` 仍保留，用于人工全量 API 每批读取/提交数量，不是自动全量开关。

---

下一步：返回[批量与同步主题目录](write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-batch"></a>
<!-- source: doc/write-sync/batch.md -->
<a id="ai-write-sync-batch-批量与多连接写入"></a>
## 批量与多连接写入

[文档首页](README.md) / [批量与同步](write-sync/README.md)

批次大小、连接并发和事务提交是不同概念。

<a id="ai-write-sync-batch-本页导航"></a>
### 本页导航

- [批量与多连接写入](#ai-write-sync-batch-批量与多连接写入-1)

<a id="ai-write-sync-batch-批量与多连接写入-1"></a>
### 批量与多连接写入

方法体片段，usersToInsert 为已准备好的 DemoUser 集合：

```java
ModelInsertWrapper.newInstance("mysql", usersToInsert).execute();         // 普通 JDBC batch
ModelInsertWrapper.newInstance("mysql", usersToInsert).batch().execute(); // 申请多连接路径
```

```yaml
yulinlin:
  mysql:
    parallel-connections: 4
    execute-batch-size: 256
  postgresql:
    parallel-connections: 2
    execute-batch-size: 128
  h2:
    parallel-connections: 4
    execute-batch-size: 256
  sqlite:
    execute-batch-size: 256
```

这些数都必须是正整数，并按数据库模块独立生效。MySQL、PostgreSQL 与 H2 默认最多 4 个连接；调用 `.batch()` 时，把整批数据均匀分成最多 4 个大组，一组一个任务/连接。同 SQL 复用 PreparedStatement，每满配置行数执行一次 executeBatch，尾批也执行。SQLite 固定单写连接，但仍可独立设置 execute-batch-size。

只有事务外 batch、执行器和 supportsParallelWrites 等条件满足才并发；SQLite 或有效并发数为 1 时不拆组。Hikari 池限制有效并发数，其他连接池应按容量设置 parallel-connections。这个值是单次请求的连接并发上限，不是应用全局上限，也不保证线性提速。

事务外 batch 使用独立自动提交连接，等待全部已派发任务完成后返回。任一任务失败则抛出首个异常，其余放 suppressed；已成功写入保留，相关缓存仍会失效。不能在任务还运行时归还连接，也不能把整体抛错理解成全部回滚。解析仍持有完整集合，不是流式导入。SUCCESS_NO_INFO 按成功命令计数，不保证精确行数。

需要整批原子性时使用显式事务：

```java
SessionUtil.route().transaction(() -> {
    ModelInsertWrapper.newInstance("mysql", usersToInsert).batch().execute();
    return null;
});
```

事务内自动固定单连接，batch 不拆线程，但 execute-batch-size 仍控制 JDBC 发送批次。全部 SQL 成功后外层提交；异常逃出范围则回滚。普通非 batch 写请求在没有外层事务时也会自动包单连接事务。仅设置 parallel-connections: 1 不会改变事务外 batch 的独立自动提交语义。

启用 data-sync 增量同步的源实体，batch 必须像上例一样包进显式事务；框架会在 before 阶段拒绝不满足条件的请求，避免部分成功后错误重放整批。

---

下一步：返回[批量与同步主题目录](write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-counter"></a>
<!-- source: doc/write-sync/counter.md -->
<a id="ai-write-sync-counter-entitycounter-聚合插入与更新"></a>
## EntityCounter 聚合插入与更新

[文档首页](README.md) / [批量与同步](write-sync/README.md)

点击量自增、模型增量和按非数字维度聚合插入。

<a id="ai-write-sync-counter-本页导航"></a>
### 本页导航

- [实体计数器](#ai-write-sync-counter-实体计数器)
- [通过模型提交更新增量](#ai-write-sync-counter-通过模型提交更新增量)
- [按维度聚合插入统计数据](#ai-write-sync-counter-按维度聚合插入统计数据)

<a id="ai-write-sync-counter-实体计数器"></a>
### 实体计数器

`common` 的 `EntityCounter` 面向播放量、点击量、热度等数值累加。`update(...)` 表示按主键更新已有记录，`insert(entity)` 表示按维度聚合插入新记录；`execute()` 立即执行，`submit()` 交给后台聚合。旧 `newInstance(...)` 已移除，调用方统一改为 `update(...)`。一次更新 Builder 只描述一行，但同一行可以同时修改多个字段：

```java
import com.yulinlin.common.model.EntityCounter;

EntityCounter.update("mysql", VideoEntity.class, videoId)
        .inc(VideoEntity::getViewCount, 1)
        .inc(VideoEntity::getHotValue, 5)
        .dec(VideoEntity::getRemainingQuota, 1)
        .submit();
```

多行由业务代码正常循环，不提供容易混淆的链式 `.id(...)` 批量语法：

```java
for (VideoStat stat : stats) {
    EntityCounter.update("mysql", VideoEntity.class, stat.videoId())
            .inc(VideoEntity::getViewCount, stat.views())
            .inc(VideoEntity::getHotValue, stat.hotValue())
            .submit();
}
```

不传数据源时复用 RouteSession 的默认路由规则；单组自动选择，多组使用 `yulinlin.datasource.default-group`，实体上的 `@JoinSession` 仍可参与路由：

```java
EntityCounter.update(VideoEntity.class, videoId)
        .inc(VideoEntity::getViewCount)
        .submit();
```

终结方法有两种，Builder 终结后不能再次执行或提交：

| 方法 | 行为 | 返回值 | 事务 |
| --- | --- | --- | --- |
| `execute()` | 立即生成 `column = column + ?` 原子更新 | 数据库影响行数 | 加入当前路由事务，包括适配后的 `@Transactional` |
| `submit()` | 合并进进程内计数区，定时或达到阈值后批量写入 | `void` | 必须在事务外调用；后台每个数据源/实体分组使用独立单连接 JDBC 事务 |

聚合键是“调用线程解析出的数据源组 + 实体类型 + 主键”，字段增量保存在该行下面。默认选库和显式指定相同组时可以合并，模型更新与链式更新也共用聚合区。因此相同视频的一百次 `viewCount + 1` 最终可以变成一次 `view_count = view_count + 100`；同一行的 `viewCount`、`hotValue` 等字段也会进入一条 UPDATE。刷新时再按数据源和实体合成批量请求，底层继续使用现有 SQL 解析、JDBC batch、缓存失效和日志能力。

后台更新和插入都不自动开启多连接 batch；其性能来自内存合并增量、减少 SQL 条数以及 JDBC 批处理。一个 JDBC 分组中普通 SQL 执行失败会回滚该组，之后再恢复增量或保留插入批次重试，避免独立多连接部分成功后整组重试导致重复累加。不同分组仍独立提交，整个 flush 不构成跨组事务。

```yaml
yulinlin:
  data:
    counter:
      flush-interval: 1m
      flush-size: 1024
      clear-cache: false
```

`flush-size` 统计待刷新的更新行、插入维度组及待重试插入行总数，不是调用次数；达到阈值立即异步刷新。刷新采用稳定快照，新提交进入下一轮；更新分组失败时把增量合回活动区，插入分组失败则保留原批次等待重试。Spring 正常关闭会尝试最后刷新。可以注入 `EntityCounterManager` 调用 `flush()` 手动刷新或用 `pendingRows()` 查看待处理行数（不包括正在执行的首次刷新快照）。手动 flush 必须在 ORM 业务事务外调用，否则在取走缓冲区之前拒绝，避免计数被加入外层事务后随业务回滚而丢失。

单连接事务不提供 exactly-once：连接断开导致提交结果不确定、提交后通知异常、非事务存储等情况下，重试仍可能重复。进程异常退出也可能丢失未落库增量；资金等关键账务不能直接依赖这个内存聚合器。

上述按主键更新模式要求字段是可更新的数值属性，实体必须有且只有框架可识别的主键；`@JoinField(exist=false)`、`@JoinField(update=false)` 和主键字段不能作为更新计数器。`inc(field, x)` 表示加上 x，`dec(field, x)` 表示减去 x，两者都支持正负整数、小数，零不变；`dec(field, -0.5)` 等价于 `inc(field, 0.5)`。不传数量默认 1。

数量支持 `Byte/Short/Integer/Long/Float/Double`、`BigInteger/BigDecimal`、`AtomicInteger/AtomicLong/LongAdder/DoubleAdder`，不接受 null、NaN、无穷大或未支持的自定义 Number 类型。链式调用时立即读取数字快照，之后修改原子类不会改变已记录增量。内部统一使用 BigDecimal 精确聚合，不再受 long 范围限制；正负增量抵消为零时不生成该字段更新。浮点数已有的运算误差不会自动修复，精确小数建议 `new BigDecimal("0.1")`。最终写入仍受数据库列类型、范围和精度约束，不会自动修改表结构。

```java
EntityCounter.update("mysql", VideoEntity.class, videoId)
        .inc(VideoEntity::getHeat, new BigDecimal("0.75"))
        .dec(VideoEntity::getHeat, new BigDecimal("-0.25"))
        .submit(); // 本次净增 1；改用 execute() 可立即执行
```

默认 `clear-cache=false`，避免浏览量高频更新反复清理查询缓存；业务确实要立即影响缓存查询时可单次调用 `.clearCache(true)`，或修改全局默认值。

这是内存聚合，进程异常退出可能丢失最近一个刷新周期的数据，不用于余额、库存和必须审计的数据；这些场景使用 `execute()`，或接入具有持久化确认能力的 Redis/MQ。数据库最终执行仍是原子加减，多实例同时刷新不会互相覆盖，但每个实例各自持有尚未刷新的本地增量。

<a id="ai-write-sync-counter-通过模型提交更新增量"></a>
#### 通过模型提交更新增量

只需要设置主键和本次的数字增量，不必逐个调用 `inc/dec`；原来的链式 API 仍保留。

```java
VideoEntity delta = new VideoEntity();
delta.setId(videoId);
delta.setViewCount(10L);       // 数据库原值 + 10，不是设置为 10
delta.setHotValue(5L);        // 同一行的另一个计数
delta.setRemainingQuota(-1L); // 数据库原值 - 1

EntityCounter.update("mysql", delta).submit();
// 替代选择：EntityCounter.update(delta).submit(); // 默认选库
// 替代选择：int affected = EntityCounter.update(delta).clearCache(true).execute();
```

字段规则：

| 字段 | 模型更新行为 |
| --- | --- |
| `@JoinMeta(primaryKey=true)` | 必须恰好一个且值非空，仅生成主键条件；即使是数字也不参与累加，允许 `update=false` |
| 可更新数字字段 | 正值增加、负值减少，null 和 0 忽略；支持多个字段 |
| 字符串、时间、枚举、布尔等非数字字段 | 忽略，不作为条件或覆盖赋值 |
| `@JoinField(exist=false/update=false)`、静态、transient、合成字段 | 不参与增量更新 |

支持 byte/short/int/long/float/double 及包装类、BigInteger、BigDecimal、AtomicInteger、AtomicLong、LongAdder、DoubleAdder。原子类读取当前值或 sum，不修改/清零调用对象；NaN、无穷和不支持的 Number 子类拒绝提交。数字增量在内存中用 BigDecimal 合并，避免大整数或小数被转成 long 截断；不承诺数据库浮点列的十进制精度。

注意：

- 必须使用新建的“增量模型”，不要将查回的完整实体直接传入，否则所有非零可更新数字（包括状态码、排序值、默认值）都会成为增量。此接口不是普通 `update(entity)`。
- 在 `execute/submit` 时读取快照，随后修改实体或原子类不会改变已提交数据；同一对象重复提交仍会重复累计。不要并发修改同一个模型来期待多字段整体原子快照。
- 仅生成数字加减和主键条件，不调用实体 `updateBefore`，不自动更新时间或执行版本号乐观锁逻辑。无需通过无参构造器复制实体。
- 所有增量为空/零时 `execute()` 返回 0，`submit()` 不入队；同一窗口相反增量抵消后不执行 SQL。主键不存在则更新 0 行，不会自动插入。
- SQL 更新字段必须是支持算术运算的数据库数字列。BigDecimal/BigInteger 自动建表仍沿用原存储规则；如果列为 TEXT/VARCHAR，尤其 PostgreSQL，需要业务先迁移为合适的 NUMERIC 列，本功能不自动改列。最终数值范围/精度由数据库决定；列值为 NULL 时也不自动补零。
- 模型和链式计数更新共享刷新间隔、阈值、缓存策略和失败恢复机制；`execute()` 可加入当前事务，`submit()` 必须在事务外调用。进程内聚合不是可靠消息队列。

<a id="ai-write-sync-counter-按维度聚合插入统计数据"></a>
#### 按维度聚合插入统计数据

`EntityCounter.insert(entity)` 不要求数据库中已有记录。它读取提交对象：全部非空数字字段分别求和，全部非空非数字字段的 `toString()` 作为维度；时间也作为维度，不截断为分钟。`null` 忽略，`0` 仍是有效数字，`false` 是维度。`@JoinWhere` 只影响查询条件，不控制这里的分组。

```java
import com.yulinlin.common.domain.SuperEntity;
import com.yulinlin.common.model.EntityCounter;
import com.yulinlin.data.core.anno.JoinTable;
import lombok.Data;
import java.util.concurrent.atomic.DoubleAdder;

@Data
@JoinTable("sta_metrics")
public class StaMetricsEntity extends SuperEntity<StaMetricsEntity> {
    private String name;
    private String channel;
    private String deviceType;
    private String osName;
    private DoubleAdder metrics = new DoubleAdder();
}
```

业务每次构造一份新增贡献即可：

```java
StaMetricsEntity stat = new StaMetricsEntity();
stat.setName("播放量");
stat.setChannel("渠道A");
stat.setDeviceType("web");
stat.setOsName("Windows");
stat.getMetrics().add(1.5);

EntityCounter.insert("mysql", stat).submit();       // 默认一分钟聚合插入
// 不指定数据源：EntityCounter.insert(stat).submit();
// 立即插入：int affected = EntityCounter.insert(stat).execute();
// 单次覆盖缓存策略：EntityCounter.insert(stat).clearCache(true).submit();
```

三个入口示例是替代选择，不应把同一份贡献重复提交。`submit()` 返回 void，不代表已落库；活动事务中拒绝 submit，`execute()` 则立即插入并加入当前事务。Builder 只能终结一次。

分组键为“调用线程解析出的数据源组 + 实体类型 + 非数字字段名/字符串值集合”，不是简单拼接字符串。相同维度的 `metrics=1.5` 和 `metrics=2.5` 合成一条 `metrics=4.0` 的新记录；维度不同则分别插入。下一轮继续生成新记录，不查询旧记录、不做 upsert。省略数据源时复用实体 `@JoinSession`、当前注解选库作用域和默认组规则，提交时固定组名，避免后台线程丢失调用方选库上下文；路由过滤器仍在实际执行时运行。

| 数字类型 | 插入聚合规则 |
| --- | --- |
| byte/Byte、short/Short、int/Integer、long/Long | 同名字段相加，超过原类型范围时拒绝本次提交，不部分更新其他字段 |
| float/Float、double/Double | 同名字段相加，拒绝 NaN/无穷及结果溢出；不承诺十进制精度 |
| BigInteger、BigDecimal | 内存中精确相加，不转成 double；数据库列容量仍由表结构决定 |
| AtomicInteger、AtomicLong | 提交时读取数值快照，累加后仍按原字段类型还原 |
| LongAdder、DoubleAdder | 提交时读取 sum 快照，不保留或清零调用者的累加器 |

一行可以有多个数值字段，数字的正负值和零都允许。内部用不可变精确值求和，浮点字段在还原时转回原类型。`Boolean/boolean/AtomicBoolean` 是维度；AtomicReference、原子数组、LongAccumulator/DoubleAccumulator 以及其他自定义 Number 暂不支持，直接报错，不静默取 long 导致截断。声明为 Number/Object 的字段如果实际数字类型在提交间变化，也会拒绝合并；推荐声明具体数字类型。

补充约束：

- 实体须有 `@JoinTable`、可用的无参构造器和可写字段。静态、transient、合成字段与 `@JoinField(exist=false)` 不参与；`update=false` 不影响插入。
- null 不是通配符：`channel=null` 与 `channel=A` 不同组；数字字段的 null 不增加维度，也不贡献数值。
- `submit/execute` 时复制维度值并读取数字快照，之后修改原实体不影响已提交数据。复杂维度对象需支持框架 deepClone；推荐字符串、枚举、布尔和时间等简单类型，并保证 toString 稳定。同一对象重复提交会重复累计；不要并发修改它的多个字段来期待整体原子快照，Adder.sum 本身也不保证并发下的严格原子快照。
- 不预填主键、创建时间。它们为 null 时不进入分组，真正构造插入请求时由 `insertBefore` 补齐。如果业务已经赋值，非数字 ID/时间也会成为维度，数字 ID 则与其他数字一样累加；框架不特殊排除，所以统计模型不应提前设置数字主键。
- 维度以对象实际 toString 为准。例如 DateTime 默认字符串到秒，LocalDateTime 可含小数秒；不同字符串必定分组，不自动统一精度、时区或大小写。
- 刷新间隔复用上面的 `yulinlin.data.counter` 配置，默认 1m，达到 1024 个待处理组可提前刷新。它不是自然分钟窗口；需要分钟报表时，业务自行设置统一分钟字符串维度。
- 每个数据源/实体的插入分组使用 JDBC 批处理，但不主动拆多连接；仍通过标准 RouteSession、编解码器、日志和缓存失效路径执行。与按主键更新模式的聚合区隔离，不混成同一种请求。
- 失败插入保留已构造的请求和生成主键，下一轮重试，不和新窗口重新求和；不会重新生成 ID 重复插入。但不保证 exactly-once：提交结果不确定、过滤器或回调异常、缺少唯一约束等仍需业务处理。失败组不会因其他组成功而丢弃；持续失败会积压，flush-size 不是容量上限。

MySQL/PostgreSQL/H2/SQLite 自动建表已把原子数字和 Adder 映射为对应数字类型，AtomicBoolean 对应布尔存储；Byte/Short、AtomicInteger/AtomicLong/AtomicBoolean 的标量编解码也已注册。旧表如果把这些字段建成了 TEXT，不自动做破坏性改列，请按业务数据手动迁移。BigDecimal/BigInteger 延续各数据库模块原有存储规则。

---

下一步：返回[批量与同步主题目录](write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-queue"></a>
<!-- source: doc/write-sync/queue.md -->
<a id="ai-write-sync-queue-延迟写队列"></a>
## 延迟写队列

[文档首页](README.md) / [批量与同步](write-sync/README.md)

请求快照、分组、定时或阈值刷新及失败边界。

<a id="ai-write-sync-queue-本页导航"></a>
### 本页导航

- [延迟写队列](#ai-write-sync-queue-延迟写队列-1)

<a id="ai-write-sync-queue-延迟写队列-1"></a>
### 延迟写队列

适合任意插入、更新和删除的延后批量执行。它只合并请求节点，不会把相同主键的重复数值增量先求和；播放量、点击量、热度等高频计数优先使用 [EntityCounter.submit()](#ai-write-sync-counter)。三种普通写操作使用同一个入口：

```java
ModelInsertWrapper.newInstance("mysql", users).queue().execute();
ModelUpdateWrapper.newInstance("mysql", user).queue().execute();
ModelDeleteWrapper.newInstance("mysql", User.class)
        .eq(User::getId, id)
        .queue()
        .execute();
```

`execute()` 在节点成功进入内存队列后立即返回 `0`，不代表数据库影响了零行，也不返回自增主键。Wrapper 创建时已经把对象当时的字段值生成到 `INode`；入队后重新给实体字段赋值不会改变这次写入，Node 中原本保存的 List、Map、Date 等可变值引用则不要再原地修改。普通请求不调用 `.queue()`，仍按原方式立即执行。

```yaml
yulinlin:
  data:
    queue:
      flush-interval: 1m
      flush-size: 1024
      concurrency: 4
      retry-count: 3
```

`flush-size` 按当前活动队列的 Node 总数计算，不按 Wrapper 调用次数，也不按单个分组计算。总数达到阈值时会立即异步刷新当前整个队列快照，不必等待 `flush-interval`；例如多个分组各有数百个 Node，合计达到默认的 `1024` 也会立即刷新。刷新快照再按实际 `EntitySession` 实例、请求类型和 `fromClass` 统一分组；该阈值不拆分请求，也不改变事务边界。

不同 EntitySession 最多按 concurrency 并发刷新，同一 Session 内分组依次执行。单组显式 batch 在事务外按 parallel-connections 使用独立连接，部分失败不能撤销成功写入，后续重试可能重复执行，必须使用业务幂等；需要原子性的队列请求不要启用 batch。普通组独立事务。cache 清理在成功提交后执行；独立 batch 部分失败也清理。clearCache 合并规则仍是显式 true 优先，全部 false 才关闭。

这是进程内队列，应用异常退出可能丢失尚未刷新数据，不替代消息队列。队列没有硬容量上限；如果持续生产速度高于数据库写入速度，待执行和待重试 Node 会继续占用内存，应在业务入口限流并监控积压。`.queue()` 面向零散小写入的定时聚合，不是大数据导入器；大集合直接在业务异步任务中调用 `.batch().execute()`。`.queue()` 必须在事务外调用，因为延迟任务不能加入调用线程的原事务；依赖严格先后关系、自增 ID、实时影响行数或强一致读取的写操作继续同步执行。应用正常关闭时框架会尝试最后刷新一次；数据库失败按 `retry-count` 在后续刷新中重试，超过次数后记录错误并丢弃。

队列不会为每个入队对象打印日志。开启 `com.yulinlin.data.core.queue.WriteQueueManager=DEBUG` 后，每个非空刷新快照输出一条摘要，包括触发方式、Session/分组/Node 数、影响行数、耗时和剩余积压；失败、重试和最终丢弃仍分别使用 WARN/ERROR。

---

下一步：返回[批量与同步主题目录](write-sync/README.md)按需选择相关专题。

---

<a id="ai-cache-config"></a>
<!-- source: doc/cache/config.md -->
<a id="ai-cache-config-缓存选择与公共配置"></a>
## 缓存选择与公共配置

[文档首页](README.md) / [缓存](cache/README.md)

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
- 只有一个已注册实现：无需配置 default，兼容原有用法。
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

Session 的缓存由对应工厂在 `create(...)` 内初始化，`RouteSession.registerSession` 只登记已配置完成的节点，不再注入或覆盖缓存。JDBC、Elasticsearch 工厂与 RouteSession 使用容器中的同一个 QueryCache：Session 负责查询缓存，路由负责协调写后失效；没有 Provider 时统一使用 NoOpQueryCache。

第三方数据源继承 `AbstractSession` 时，由工厂调用其 `setQueryCache`；该初始化方法不属于 `EntitySession` 执行接口。直接实现 `EntitySession` 时，由自有工厂完成缓存集成，不要求额外实现缓存 setter。工厂和路由必须复用同一个缓存 Bean，不要各自创建 Provider，否则查询与失效可能操作不同的缓存。

---

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-caffeine"></a>
<!-- source: doc/cache/caffeine.md -->
<a id="ai-cache-caffeine-caffeine-内存缓存"></a>
## Caffeine 内存缓存

[文档首页](README.md) / [缓存](cache/README.md)

引入依赖、容量、淘汰和统计配置。

<a id="ai-cache-caffeine-本页导航"></a>
### 本页导航

- [Caffeine 内存缓存](#ai-cache-caffeine-caffeine-内存缓存-1)

<a id="ai-cache-caffeine-caffeine-内存缓存-1"></a>
### Caffeine 内存缓存

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>cache-caffeine</artifactId>
    <version>3.0</version>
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

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-ehcache"></a>
<!-- source: doc/cache/ehcache.md -->
<a id="ai-cache-ehcache-ehcache-持久化缓存"></a>
## Ehcache 持久化缓存

[文档首页](README.md) / [缓存](cache/README.md)

内存与磁盘容量、持久化及配置边界。

<a id="ai-cache-ehcache-本页导航"></a>
### 本页导航

- [Ehcache 持久化缓存](#ai-cache-ehcache-ehcache-持久化缓存-1)

<a id="ai-cache-ehcache-ehcache-持久化缓存-1"></a>
### Ehcache 持久化缓存

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>cache-ehcache</artifactId>
    <version>3.0</version>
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

Ehcache 的业务 Value 统一保存为带序列化格式和 TTL 的原始 `byte[]`，Heap、Off-Heap、Disk 不再额外保存一个 Java 包装对象。格式信息随条目保存，因此切换 `json`、`smile` 或 `kryo` 后仍可读取尚未过期的其他格式条目。

需要监控时先配置 `record-statistics: true`，再直接注入具体实现读取和重置统计：

```java
@Resource
private EhcacheQueryCache ehcacheQueryCache;

EhcacheQueryCache.Stats stats = ehcacheQueryCache.stats();
ehcacheQueryCache.resetStatistics();
```

---

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-redis"></a>
<!-- source: doc/cache/redis.md -->
<a id="ai-cache-redis-redis-与可选本地缓存"></a>
## Redis 与可选本地缓存

[文档首页](README.md) / [缓存](cache/README.md)

Redis 连接、L1 开关、同步与异步写入。

<a id="ai-cache-redis-本页导航"></a>
### 本页导航

- [Redis 共享缓存与可选 Caffeine L1](#ai-cache-redis-redis-共享缓存与可选-caffeine-l1)

<a id="ai-cache-redis-redis-共享缓存与可选-caffeine-l1"></a>
### Redis 共享缓存与可选 Caffeine L1

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>cache-redis</artifactId>
    <version>3.0</version>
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

按主键行失效在 Redis 中的数据结构（`<key-prefix>:meta:partition:{表}` 开头）：`:rs` 元数据 hash，`:rv:...` 条件值版本，`:b:<行>` 行绑定集合，`:m:<行>` 行修改序号。升级到这一版本时，同一个 `key-prefix` 下的所有实例需要一起升级；滚动升级期间新旧实例混跑时，旧实例的写入不会让新实例的行级条目失效。不能一起升级时，为新版本换一个 `key-prefix`。

L1 与 Redis 使用同一个解析后的 TTL，但 Redis 命中后重新放入 L1 会从当前时间重新计算该 TTL，因此 L1 最晚可能比 Redis 条目多存活一个 TTL。这只影响按 TTL 自然过期的数据（例如绕过 ORM 直接改库的数据）；经 ORM 写入触发的失效会通过版本号立即生效。需要严格以 Redis 过期时间为准时关闭 L1。

Redis 中保存的是 Smile/JSON/Kryo 原始字节，不做 Base64。缓存值带有版本、序列化格式和 TTL 信封，因此修改 `serializer` 后仍能读取未过期的旧格式条目。使用 `smile` 或 `json` 时，实体和业务缓存对象必须符合 Jackson 反序列化要求。

---

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-serialization"></a>
<!-- source: doc/cache/serialization.md -->
<a id="ai-cache-serialization-缓存序列化"></a>
## 缓存序列化

[文档首页](README.md) / [缓存](cache/README.md)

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

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-query"></a>
<!-- source: doc/cache/query.md -->
<a id="ai-cache-query-orm-查询缓存"></a>
## ORM 查询缓存

[文档首页](README.md) / [缓存](cache/README.md)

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

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-client"></a>
<!-- source: doc/cache/client.md -->
<a id="ai-cache-client-cacheclient-业务缓存"></a>
## CacheClient 业务缓存

[文档首页](README.md) / [缓存](cache/README.md)

选择缓存对象，读写、回源、批量和清理。

<a id="ai-cache-client-本页导航"></a>
### 本页导航

- [业务缓存：CacheClient 管理，Cache 操作](#ai-cache-client-业务缓存cacheclient-管理cache-操作)

<a id="ai-cache-client-业务缓存cacheclient-管理cache-操作"></a>
### 业务缓存：CacheClient 管理，Cache 操作

框架始终暴露一个可注入的 `CacheClient` Bean，仅负责选择、查看缓存。通过它获取 `Cache` 对象后进行业务数据读写。两个接口位于 `com.yulinlin.data.core.cache`，不要与 Spring 的同名 Cache 接口混用。业务缓存与 ORM 使用独立的 Key 和版本域，数据库写操作不会误删验证码、接口结果等业务缓存。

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

API 迁移：旧 `cacheClient.get/set/...` 改成 `cacheClient.getCache().get/set/...`；旧 `named(name)` 改成 `getCache(name)`；旧命名空间 `invalidate(namespace)` 改成缓存对象上的 `clear(namespace)`。不再保留管理对象上的数据操作方法，避免职责混淆。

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

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-cache-invalidation"></a>
<!-- source: doc/cache/invalidation.md -->
<a id="ai-cache-invalidation-缓存-key失效与一致性"></a>
## 缓存 Key、失效与一致性

[文档首页](README.md) / [缓存](cache/README.md)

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

- 查询必须是单表、非行锁，并且有效条件只有一个 `Eq`；框架工厂产生的空 `And/Or` 包装会被忽略。同一张表可以同时有多个字段的条件缓存，不再因为出现第二个字段而整表降级。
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

下一步：返回[缓存主题目录](cache/README.md)按需选择相关专题。

---

<a id="ai-security-modules"></a>
<!-- source: doc/security/modules.md -->
<a id="ai-security-modules-安全模块选型"></a>
## 安全模块选型

[文档首页](README.md) / [接口安全](security/README.md)

按业务需要选择模块，登录和鉴权统一使用框架公开 API。

<a id="ai-security-modules-本页导航"></a>
### 本页导航

- [引入模块](#ai-security-modules-引入模块)
- [JWT 与 Sa-Token 如何选择](#ai-security-modules-jwt-与-sa-token-如何选择)

<a id="ai-security-modules-引入模块"></a>
### 引入模块

一个项目只选一种登录实现，不混用 `security-jwt`、`security-sa-token`。这些模块已经包含公共 `security` 的能力。

统一业务接口不等于屏蔽原生框架能力。配置归属、冲突规则及可复制的 YAML/Bean 案例见[原生配置与统一策略](#ai-security-native-config)。

同时启用多个内置实现，或注册多个 `ISecurityManager`，启动直接失败，不能用 `@Primary` 绕过。会话管理器 `LoginSessionManager` 也只允许一个。

| 业务需要 | 引入的制品 | 接入要求 |
| --- | --- | --- |
| 仅加密、限流或权限注解 | `security` | 不要求实现登录；未登录用户不能访问受保护方法 |
| 无状态 Token 登录 | `security-jwt` | 配置签名密钥，提供 UserStore 和所需 LoginAuthenticator |
| 有状态 Token 登录 | `security-sa-token` | 提供 UserStore 和所需 LoginAuthenticator |
| 完全自定义登录实现（含已有 Spring Security、OAuth2 / SSO） | `security` | 提供 ISecurityManager，按需提供 LoginInterceptor，见[自定义安全实现](#ai-security-extension) |

仅使用公共能力时：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>security</artifactId>
    <version>3.0</version>
</dependency>
```

需要登录时，将 artifactId 换成对应模块即可。公共安全能力不要求引入 ORM 或数据库驱动。

公开使用规则：

- 登录统一调用 `SecurityUtil.login(LoginRequest)`，也可注入 `ISecurityManager`。
- 密码、密钥、自定义认证分别提供 `LoginAuthenticator<T>` Bean；`UserStore` 按用户 ID 加载用户。
- 可信业务按 ID 登录使用 `UserIdLogin`，不能直接接受客户端任意用户 ID。
- [登录防爆破](#ai-security-login-guard)默认开启，失败过多临时锁定并抛出 `LoginLockedException`；自定义登录参数重写 `principal()` 才能按账号计数。
- 限流、黑名单和登录防爆破共用 `IpResolver`；部署在 Nginx 或网关之后必须配置 `yulinlin.security.limit.trusted-proxies`，见[自定义 IP 获取](#ai-security-rate-limit-自定义-ip-获取)。
- 自定义 `LoginInterceptor` Bean 会自动替换默认拦截器，不需要额外启用开关或重复注册。
- 没有自定义 CryptoCodec 且不配置设备密钥时，不处理接口加解密；登录、权限和限流仍可单独使用。自定义实现不要求 AES 密钥，详见[加密扩展](#ai-security-crypto-codec)。
- 存在 Codec 时无注解接口也参与全局加解密；ApiCrypto(false) 仅使该接口兼容请求、返回明文。要完全跳过，配置 exclude-paths，见[规则表](#ai-security-crypto-接口注解)。

<a id="ai-security-modules-jwt-与-sa-token-如何选择"></a>
### JWT 与 Sa-Token 如何选择

| 能力 | security-jwt | security-sa-token |
| --- | --- | --- |
| 登录状态 | 无状态，不保存登录记录 | 有状态，保存登录记录 |
| 登录调用 | `login(PasswordLogin / ApiKeyLogin / UserIdLogin / 自定义参数)` | 相同 |
| 登录结果 | Token、有效期、用户信息、authType | 相同；不设置固定到期时间时 expiresAt 可为空 |
| 注销 | 清理当前身份，客户端删除 Token；旧 Token 本身不会因此失效 | 注销当前 Token，后续不能继续使用该 Token |
| 应用重启 | 密钥和校验配置不变、用户有效且 Token 未过期时仍可用 | 默认内存登录记录不跨重启保留；重启恢复需要持久化方案 |
| 停用或删除用户 | UserStore 拒绝加载后阻止后续访问 | 相同 |
| 修改密码或业务密钥 | 不自动撤销已签发 Token | 不自动注销既有登录 |
| 刷新资料 | `refresh()`，不重新签发 Token | `refresh()`，不等于重新登录 |
| 多实例部署 | 各实例使用一致的签名配置和用户数据 | 各实例需要共享有效的登录状态 |

只需要简单 Token 登录可选 JWT；需要注销、踢人、会话查询及数量限制可选有状态登录。Sa-Token 默认开启[统一会话管理](#ai-security-user-会话管理与数量限制)，数量默认不限，可通过 `session.enabled=false` 关闭；JWT 保持无状态，默认不参与，显式开启才报不支持。

JWT 用户重新启用后，其尚未过期的旧 Token 可能继续使用。删除用户后不要复用旧 userId。需要更严格的凭证撤销规则，使用有状态方案或[自定义管理器](#ai-security-extension-自定义有状态登录)。

---

下一步：[用户模型与登录接口](#ai-security-user)。

---

<a id="ai-security-native-config"></a>
<!-- source: doc/security/native-config.md -->
<a id="ai-security-native-config-原生配置与统一策略"></a>
## 原生配置与统一策略

[文档首页](README.md) / [接口安全](security/README.md)

统一业务接口和少量跨实现策略，不重新包装第三方框架的全部配置。项目只选择 `security-sa-token`、`security-jwt` 中的一种，或自定义 `ISecurityManager`。

<a id="ai-security-native-config-本页导航"></a>
### 本页导航

- [配置归属](#ai-security-native-config-配置归属)
- [Sa-Token 请求头登录案例](#ai-security-native-config-sa-token-请求头登录案例)
- [冲突与关闭行为](#ai-security-native-config-冲突与关闭行为)
- [扩展点与验证边界](#ai-security-native-config-扩展点与验证边界)

<a id="ai-security-native-config-配置归属"></a>
### 配置归属

| 内容 | 配置或扩展入口 |
| --- | --- |
| 是否提供统一会话管理、登录会话数量上限、查询分页 | `yulinlin.security.session.*` |
| 默认 Token 请求头与前缀 | `yulinlin.security.auth.token-header` / `token-prefix`；详见[适用范围](#ai-security-context-配置-token-请求头) |
| Sa-Token 有效期、活跃超时、Token 头、Cookie、超限注销方式 | `sa-token.*`、原生 `SaTokenConfig` / `StpLogic` / `SaTokenDao` |
| 当前 JWT 的密钥、签发者、固定有效期 | `yulinlin.security.jwt.*`；完整替换协议使用 `JwtTokenCodec` |

不增加 `yulinlin.security.sa-token.*` 或通用 `csrf-enabled` 去代理原生框架。原生配置保留各自语义，不保证不同框架的超时、会话排序或分布式能力相同。

<a id="ai-security-native-config-sa-token-请求头登录案例"></a>
### Sa-Token 请求头登录案例

引入 `com.yulinlin:security-sa-token:3.0`，先提供 [UserStore 和所需 LoginAuthenticator](#ai-security-user)。示例让同一账号最多保留 3 个登录会话：

```yaml
yulinlin:
  security:
    session:
      enabled: true          # 默认开启，可以省略
      max-sessions: 3        # 默认 -1，不限；不是去重后的物理设备数量
      query:
        default-page-size: 20
        max-page-size: 100

sa-token:
  token-name: Authorization
  token-prefix: Bearer
  is-read-header: true
  is-read-cookie: false
  is-read-body: false
  is-concurrent: true
  is-share: false
  timeout: 86400             # 秒：Token 最长 24 小时
  active-timeout: 1800       # 秒：30 分钟没有有效鉴权活动后不可继续访问
  auto-renew: true           # 更新活跃时间，不延长上面的绝对有效期
  overflow-logout-mode: KICKOUT # 原生选项：超限移除最早会话时标记为踢下线
```

数量只维护 `max-sessions`，不再设置 `sa-token.max-login-count`。第四个会话登录时按原生策略处理最早会话；不承诺跨节点并发登录的严格原子上限。

登录仍使用 `SecurityUtil.login(new PasswordLogin(username, password, "web"))`，前端读取业务登录接口返回的 Token，后续只发送一份凭证：

```http
GET /api/user/profile
Authorization: Bearer <token>
```

统一登录不会额外写认证 Cookie。关闭原生 Cookie/参数读取后采用 Header Token，仍需严格设置 CORS、防范 XSS；不要把前后端分离等同于自动安全。如果改为 Cookie 认证，必须同时实现 Cookie 下发、CSRF Token 下发与校验等完整协议，不能只把 `is-read-cookie` 改成 true。

可继续通过原生 Java 配置定制；Sa-Token 官方配置 Bean 不自动退让，业务自定义配置通常通过 `@Primary` 选择。这里使用 `@ConfigurationProperties` 保留 YAML 绑定：

```java
@Bean
@Primary
@ConfigurationProperties(prefix = "sa-token")
SaTokenConfig customSaTokenConfig(SessionManagementProperties sessions) {
    return new SaTokenConfig()
            .setMaxLoginCount(sessions.getMaxSessions())
            .setIsConcurrent(true)
            .setIsShare(false)
            .setTimeout(86400);
}
```

类型分别是 `cn.dev33.satoken.config.SaTokenConfig`、`com.yulinlin.security.session.SessionManagementProperties`。自定义 Bean 或 `StpLogic` 独立配置时，必须显式让 `maxLoginCount` 与统一上限一致；即使业务值恰好等于 Sa-Token 默认的 12，也不会猜测它是“未配置”后覆盖。只有官方自动装配且未配置的默认值可以由统一上限替换。

分布式直接使用 Sa-Token 官方 Redis 插件和连接配置，不另建一套会话存储，详见 [Sa-Token 接入](#ai-security-sa-token-会话管理和分布式)。原生配置说明见 [Sa-Token 文档](https://sa-token.com/use/config.html)。

<a id="ai-security-native-config-冲突与关闭行为"></a>
### 冲突与关闭行为

| 情况 | 启动行为 |
| --- | --- |
| 同时启用两个内置登录实现 | 报错，不能用 `@Primary` 混用 |
| Sa-Token YAML 原生上限与统一上限不同 | 报错；相同值允许，但推荐只配统一值 |
| Sa-Token 最终 Java Bean / StpLogic 上限与统一值不同 | 报错，不静默覆盖 |
| Sa-Token 开启统一管理但 `is-concurrent=false` | 报错 |
| Sa-Token 统一登录入口配置 `is-share=true` | 报错；独立 Token 是统一登录的不变量，关闭管理也不放开共享 Token |
| JWT 显式 `session.enabled=true` | 报错；默认不参与统一管理 |

要完全交由原生框架管理数量，可配置：

```yaml
yulinlin:
  security:
    session:
      enabled: false
```

关闭后不提供默认 `LoginSessionManager`，不接管数量上限，仍保留认证、会话原生过期和业务安全配置。Sa-Token 可自行使用原生上限、互斥登录；统一登录仍不允许共享 Token，需要该语义时自定义 `ISecurityManager`。

JWT 继续使用 [JWT 配置](#ai-security-jwt) 和 [JwtTokenCodec](#ai-security-token-codec)。自定义 Codec 时默认 Codec 退让，不强制提供它的签名密钥；不会额外创建有状态会话。

<a id="ai-security-native-config-扩展点与验证边界"></a>
### 扩展点与验证边界

- `LoginSessionManager` 只替换查询、计数和踢人；不会替换实际认证存储或取消统一数量策略。
- 自定义 `ISecurityManager` 时对应内置适配器整体退让；业务负责完整认证生命周期。
- Sa-Token 仍支持官方 DAO、监听器和策略扩展。
- 启动检查覆盖配置属性和最终 Sa-Token 配置。不要在运行时、单次原生登录参数或自定义 ObjectPostProcessor 中重新覆盖已归属统一策略的字段；任意用户代码的行为不可能由启动检查穷尽证明。

业务调用 `LoginSessionManager.countSessions(userId)`、`kickoutSession(userId, sessionId, reason)`、`kickoutAll(userId, reason)` 不需要知道底层实现。对外 `sessionId` 是管理标识，不是登录凭证。管理接口的授权和审计由业务负责；能力差异和全局列表支持以 `capabilities()` 为准。

---

下一步：[统一会话管理](#ai-security-user-会话管理与数量限制)、[自定义安全实现](#ai-security-extension)。

---

<a id="ai-security-crypto"></a>
<!-- source: doc/security/crypto.md -->
<a id="ai-security-crypto-接口加密与前端对接"></a>
## 接口加密与前端对接

[文档首页](README.md) / [接口安全](security/README.md)

完整配置、多设备、CBC/GCM、明密文兼容和安全边界。

<a id="ai-security-crypto-本页导航"></a>
### 本页导航

- [是否接管接口加解密](#ai-security-crypto-是否接管接口加解密)
- [完整主配置](#ai-security-crypto-完整主配置)
- [配置项与默认值](#ai-security-crypto-配置项与默认值)
- [接口注解](#ai-security-crypto-接口注解)
- [响应加密规则](#ai-security-crypto-响应加密规则)
- [默认 CBC 前端对接](#ai-security-crypto-默认-cbc-前端对接)
- [多设备选择](#ai-security-crypto-多设备选择)
- [明文排除路径](#ai-security-crypto-明文排除路径)
- [可选 AES-GCM](#ai-security-crypto-可选-aes-gcm)
- [手动使用](#ai-security-crypto-手动使用)
- [安全边界与限制](#ai-security-crypto-安全边界与限制)

<a id="ai-security-crypto-是否接管接口加解密"></a>
### 是否接管接口加解密

**没有自定义 CryptoCodec，也没有配置设备密钥时，框架不做接口加密解密。** JWT 签名密钥不属于设备密钥。提供自定义 CryptoCodec Bean 后，不要求配置 AES 密钥，完整示例见[自定义接口加解密](#ai-security-crypto-codec)。

- 自定义 CryptoCodec 优先，默认 AES 不与其叠加。下列设备密钥规则适用于没有自定义 Codec 的默认接入。
- `devices` 未配置、为空，或所有设备的 `key` 都为 null / 空白：不启用默认 AES。
- 没有 Codec 时，即使标注 `@ApiCrypto`，框架也不会读取、解密或改写正文，不附加加密响应头；请求和响应按正常接口协议处理，业务可自行实现加解密。
- 不接管不等于“任意密文都能直接进入 Controller”。业务未提供解密逻辑时，JSON 转换器仍可能拒绝密文。正常 HTTP 大小限制仍由 Web 容器和业务配置负责。
- 配置了任意一个非空设备密钥，就注册默认 AES Codec；此时 `devices.unknown`、所有已声明设备的 key、CBC IV 和算法配置必须合法，错误配置启动时报错。
- `advice-enabled` 默认 `true`。设置为 `false` 时，只停用 `CryptoRequestBodyAdvice` 和 `CryptoResponseBodyAdvice`，请求和响应不再由这两个 Advice 处理；默认或自定义 CryptoCodec 仍保留，可注入并手动调用，设备配置校验也不会跳过。
- Advice 启用且存在默认或自定义 Codec 时，无注解的业务接口也参与：全局 `enabled=true` 要求密文请求、加密响应；`@ApiCrypto(false)` 是允许明文请求、返回明文的例外。
- Advice 启用且存在默认或自定义 Codec 时，`enabled=false` 仍为兼容模式：请求可明文或密文，响应明文；它不是完全关闭。
- 登录、权限、限流不受设备密钥有无影响。业务手工创建的加密组件由业务自己管理；这里控制的是框架自动配置。配置在启动时判断，修改后需重启。

没有自定义 Codec 且密钥全部缺失时按“不接管”处理，部署时应核对环境变量和配置来源；需要强制加密的项目应确保 Codec 已接入，不能只依赖 `@ApiCrypto` 注解。

<a id="ai-security-crypto-完整主配置"></a>
### 完整主配置

下面为默认 AES 的完整多设备配置，展示设备请求头、未知设备兜底、明文路径、请求大小以及 Web、Android、iOS 独立密钥。自定义 CryptoCodec 无需填写 devices，其他公共配置仍生效：

```yaml
yulinlin:
  security:
    crypto:
      # MVC 自动加解密总开关；false 只停用两个 Advice，保留 CryptoCodec
      advice-enabled: true

      # 无注解接口也参与；true：全局严格加密；false：兼容解密、响应明文
      enabled: true

      # 客户端通过该请求头选择设备密钥
      device-header: Device-Type

      # 请求和响应都跳过加解密
      # 自定义该列表会替换默认值，因此需要保留 /monitor/**
      exclude-paths:
        - /monitor/**
        - /actuator/health
        - /public/**
        - /upload/**
        - /download/**

      # 同时限制收到的密文和解密后的 JSON
      max-request-size: 1MB

      devices:
        web:
          algorithm: AES/CBC/PKCS5Padding
          key: ${YULINLIN_SECURITY_WEB_KEY}
          iv: ${YULINLIN_SECURITY_WEB_IV}

        android:
          algorithm: AES/CBC/PKCS5Padding
          key: ${YULINLIN_SECURITY_ANDROID_KEY}
          iv: ${YULINLIN_SECURITY_ANDROID_IV}

        ios:
          algorithm: AES/CBC/PKCS5Padding
          key: ${YULINLIN_SECURITY_IOS_KEY}
          iv: ${YULINLIN_SECURITY_IOS_IV}

        # 固定保留名：请求头缺失、为空或未匹配任何设备时统一使用
        unknown:
          algorithm: AES/CBC/PKCS5Padding
          key: ${YULINLIN_SECURITY_UNKNOWN_KEY}
          iv: ${YULINLIN_SECURITY_UNKNOWN_IV}

    limit:
      enabled: true
      # 本机最多保留多少个“接口 + IP/设备 ID”计数器
      maximum-size: 50000
      device-id-header: Device-Id
```

环境变量示例：

```properties
YULINLIN_SECURITY_WEB_KEY=MIGfMA0GCSqGSIb3
YULINLIN_SECURITY_WEB_IV=5efd3f6060e20765

YULINLIN_SECURITY_ANDROID_KEY=1234567890abcdef
YULINLIN_SECURITY_ANDROID_IV=abcdef1234567890

YULINLIN_SECURITY_IOS_KEY=fedcba0987654321
YULINLIN_SECURITY_IOS_IV=0123456789abcdef

YULINLIN_SECURITY_UNKNOWN_KEY=abcdef1234567890
YULINLIN_SECURITY_UNKNOWN_IV=1234567890abcdef
```

示例值仅用于说明长度。生产密钥必须由环境变量或密钥管理系统提供，不能提交到仓库。

<a id="ai-security-crypto-配置项与默认值"></a>
### 配置项与默认值

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `advice-enabled` | `true` | 是否注册请求解密和响应加密 Advice；false 不影响 Codec、鉴权或限流，修改后需重启 |
| `enabled` | `true` | Advice 启用且存在 Codec 时全局参与，包括无注解接口；true 严格加密，false 兼容解密、响应明文；无 Codec 不接管 |
| `device-header` | `Device-Type` | 客户端设备类型请求头；同时回写到加密响应 |
| `exclude-paths` | `/monitor/**` | 同时跳过请求解密和响应加密的路径模式，如 `/public/**` |
| `max-request-size` | `1MB` | 密文与解密后正文的大小上限 |
| `devices.<name>.algorithm` | `AES/CBC/PKCS5Padding` | 当前设备的 AES 算法 |
| `devices.<name>.key` | 无 | 必填；CBC 接受 16、24 或 32 字节 |
| `devices.<name>.iv` | 无 | CBC 必填且必须是 16 字节 |
| `devices.<name>.key-encoding` | `UTF8` | 默认字符密钥不需要填写；GCM 示例使用 `BASE64` |
| `devices.<name>.iv-encoding` | `UTF8` | 默认字符 IV 不需要填写 |

默认 AES 配置中的设备名会去除首尾空白并转换为小写，只允许小写字母、数字、下划线和短横线，最大长度为 32。HTTP 请求未携带设备头、设备头为空、格式异常或设备名未配置时，统一使用保留设备 `devices.unknown`。默认 AES 配置任意设备密钥后，`devices.unknown` 也是必填项。algorithm、key、iv 只在各设备下配置，不设置外层默认设备或密钥。自定义 Codec 自行选择设备密钥，详见[扩展协议](#ai-security-crypto-codec)。

CBC 参数必须满足：

```text
algorithm = AES/CBC/PKCS5Padding
key       = 16、24 或 32 字节
iv        = 16 字节
encoding  = UTF-8
cipher    = 标准 Base64
padding   = PKCS5/PKCS7
```

建议 key 和 IV 使用 ASCII 字符，避免中文 UTF-8 字符占多个字节。Java 的 `PKCS5Padding` 与常见 JavaScript AES 实现的 `Pkcs7` 在 AES 分组下兼容。

<a id="ai-security-crypto-接口注解"></a>
### 接口注解

以下加解密规则以 `advice-enabled=true` 为前提。配置设备密钥或提供自定义 CryptoCodec 后，全局 `enabled` 决定默认行为，**无注解接口也参与加解密**。不需要每个 Controller 都标注 `@ApiCrypto`；注解用于声明例外，可放在类或具体方法上，方法配置优先于类配置：

| 全局配置 | 接口注解 | 请求 | 响应 |
| --- | --- | --- | --- |
| `advice-enabled=false` | 任意注解或无注解 | 框架 Advice 不处理 | 框架 Advice 不处理 |
| 无自定义 Codec，也无设备密钥 | 任意注解或无注解 | 框架不处理 | 框架不处理 |
| 有 Codec，`enabled=true` | 无注解 / `@ApiCrypto` / `@ApiCrypto(true)` | 要求整个 JSON 加密后的文本密文，默认 AES 为 Base64 | 加密 |
| 有 Codec，`enabled=true` | `@ApiCrypto(false)` | 普通 JSON 原样读取；非 JSON body 仍尝试解密 | 明文 |
| 有 Codec，`enabled=false` | 任意注解或无注解 | 普通 JSON 或整个 body 密文都支持 | 明文 |
| 任意值 | 命中 `exclude-paths` | security 完全不处理 | 明文 |

Advice 启用且存在 Codec 时，`enabled=false` 是兼容模式，仍能解密尚未升级的旧客户端请求；此时 `@ApiCrypto(true)` 不再拒绝明文请求，响应也不会加密。要保留 Codec 但完全停用框架的 MVC 自动加解密，设置 `advice-enabled=false`；只排除部分接口时使用 `exclude-paths`。`@ApiCrypto(true)` 不能重新开启已停用的 Advice，业务自行注册的处理逻辑仍由业务管理。

```yaml
yulinlin:
  security:
    crypto:
      advice-enabled: false
```

关闭后请同步调整客户端或由业务接管报文处理；框架不会再自动解开旧客户端发送的密文。该开关不改变 HTTPS、鉴权和限流配置。

类标注 `@ApiCrypto(false)` 时，该类未单独标注的方法也采用兼容请求、明文响应；方法可用 `@ApiCrypto(true)` 恢复全局严格行为，但不能覆盖全局 `enabled=false`。排除路径优先于所有注解。

**升级注意：去掉注解不再表示跳过处理。** 已配置密钥或自定义 Codec 的项目，开启全局加密后，原本无注解的接口也会要求密文并加密返回。迁移阶段可先设置 `enabled=false`，或对明确需要明文返回的接口添加 `@ApiCrypto(false)`；文件、监控及第三方回调等不走该协议的路径要加入排除列表。

业务 JSON 接口推荐统一使用 `@PostMapping + @RequestBody`。接口加密只处理 body，不加密 query 参数和 path 变量。

```java
package demo.api;

import com.yulinlin.security.annotation.ApiCrypto;
import com.yulinlin.starter.domain.R;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {

    // 无注解：跟随全局配置；enabled=true 时请求和返回都加密。
    @PostMapping("/api/user/detail")
    public R<UserVO> detail(@RequestBody UserDetailPo request) {
        return R.ok(userService.detail(request.getId()));
    }

    @ApiCrypto(false)
    @PostMapping("/api/user/public-detail")
    public R<UserVO> publicDetail(@RequestBody UserDetailPo request) {
        return R.ok(userService.detail(request.getId()));
    }
}
```

`@ApiCrypto(false)` 是兼容模式，不是完全关闭请求处理。body 使用 UTF-8：忽略首尾空白后，以 `{` 或 `[` 开头的内容按明文 JSON 处理；其他内容交给 Codec 解密，默认 AES 接收 Base64。因此兼容明文请求应使用 JSON 对象或数组。解密失败返回 400，不会再次降级为明文。

<a id="ai-security-crypto-响应加密规则"></a>
#### 响应加密规则

- 普通 Java 对象：整个对象序列化后加密，响应 JSON 是密文字符串，默认 AES 使用 Base64。
- `R<E>`：只加密非 null 的 `data`，保留 `code`、`msg`、`ok` 和 `timestamp`，并设置 `crypt=true`。
- 返回值或 `R.data` 是 `String` 时，直接加密该字符串的 UTF-8 字节，不先增加 JSON 双引号；其他类型仍先序列化为 JSON。
- `R.data == null`：不生成无意义密文，`crypt` 保持 `false`。
- `ResponseVo<E>`：仅保留废弃兼容，行为与 `R<E>` 相同。

因此客户端必须按接口约定选择解密方法：字符串使用 `decryptText()`，对象、集合、数字和布尔值使用 `decryptJson()`。密文自身不能可靠判断原始 Java 类型。

`R<E>` 加密响应示例：

```json
{
  "code": 200,
  "msg": "操作成功",
  "ok": true,
  "crypt": true,
  "data": "mFbzvANmZJZQj/3nB4zKpA==",
  "timestamp": 1792070400000
}
```

<a id="ai-security-crypto-默认-cbc-前端对接"></a>
### 默认 CBC 前端对接

请求仍使用 `Content-Type: application/json`。推荐 body 直接发送未经 JSON 双引号包裹的标准 Base64 密文；为兼容浏览器请求链路，服务端也接受 Axios 添加一层 JSON 双引号、`+` 被表单处理转换为空格，以及密文中混入回车、换行或制表符的情况：

```http
POST /api/user/detail HTTP/1.1
Content-Type: application/json
Device-Type: web

N4H0Qf4H0m4YqQPG4Q3XWg==
```

以下 Axios 实际报文也能兼容，服务端会先移除最外层双引号再进行 Base64 解码：

```text
"N4H0Qf4H0m4YqQPG4Q3XWg=="
```

默认 AES 的加密响应会返回实际设备和算法；自定义 Codec 不自动发送算法头：

```http
Device-Type: web
X-Yulinlin-Crypto: AES/CBC/PKCS5Padding
```

下面使用浏览器原生 Web Crypto API，与默认 CBC、UTF-8 key/IV 和标准 Base64 对齐。Web Crypto 的 AES-CBC 使用 PKCS7 填充，与服务端 `PKCS5Padding` 兼容：

```javascript
const encoder = new TextEncoder();
const decoder = new TextDecoder();

function bytesToBase64(bytes) {
  let binary = "";
  for (const value of new Uint8Array(bytes)) binary += String.fromCharCode(value);
  return btoa(binary);
}

function base64ToBytes(value) {
  return Uint8Array.from(atob(value), char => char.charCodeAt(0));
}

async function importCbcKey(keyText) {
  const bytes = encoder.encode(keyText);
  if (![16, 24, 32].includes(bytes.length)) throw new Error("AES key length is invalid");
  return crypto.subtle.importKey("raw", bytes, {name: "AES-CBC"}, false,
      ["encrypt", "decrypt"]);
}

function cbcIv(ivText) {
  const bytes = encoder.encode(ivText);
  if (bytes.length !== 16) throw new Error("AES-CBC IV must contain 16 bytes");
  return bytes;
}

async function encryptJson(value, keyText, ivText) {
  const key = await importCbcKey(keyText);
  const encrypted = await crypto.subtle.encrypt(
      {name: "AES-CBC", iv: cbcIv(ivText)},
      key,
      encoder.encode(JSON.stringify(value)));
  return bytesToBase64(encrypted);
}

async function decryptText(ciphertext, keyText, ivText) {
  const key = await importCbcKey(keyText);
  const plaintext = await crypto.subtle.decrypt(
      {name: "AES-CBC", iv: cbcIv(ivText)},
      key,
      base64ToBytes(ciphertext.trim()));
  return decoder.decode(plaintext);
}

async function decryptJson(ciphertext, keyText, ivText) {
  return JSON.parse(await decryptText(ciphertext, keyText, ivText));
}

const deviceType = "web";
const key = "MIGfMA0GCSqGSIb3";
const iv = "5efd3f6060e20765";
const body = await encryptJson({id: "U1001"}, key, iv);

const response = await fetch("/api/user/detail", {
  method: "POST",
  headers: {
    "Content-Type": "application/json",
    "Device-Type": deviceType
  },
  body
});

const responseBody = await response.json();
const result = responseBody?.crypt === true
    ? {...responseBody, data: await decryptJson(responseBody.data, key, iv)}
    : typeof responseBody === "string"
        ? await decryptText(responseBody, key, iv)
        : responseBody;
```

上例接口返回的是 `R<UserVO>`，所以 `data` 使用 `decryptJson()`；如果接口返回 `R<String>`，对应代码应改为：

```javascript
const result = responseBody?.crypt === true
    ? {...responseBody, data: await decryptText(responseBody.data, key, iv)}
    : responseBody;
```

跨域调用时，业务 CORS 配置必须允许请求头 `Device-Type`，并暴露响应头 `Device-Type` 和 `X-Yulinlin-Crypto`。密钥不得直接硬编码在公开源码中；上述浏览器代码只用于说明协议对接。

<a id="ai-security-crypto-多设备选择"></a>
### 多设备选择

默认 AES 由请求头决定当前使用哪组设备密钥；自定义实现按[公开协议](#ai-security-crypto-codec-保留的配置与行为)接收设备名：

```http
Device-Type: web
Device-Type: android
Device-Type: ios
```

| 请求头 | 最终设备 |
| --- | --- |
| 缺失或空值 | `unknown` |
| `web`、`android` 等已配置名称 | 对应设备 |
| 未配置的名称 | `unknown` |
| 不符合设备名格式的值 | `unknown` |

设备名匹配不区分大小写并忽略首尾空白。响应回写实际解析后的设备类型，客户端应优先读取响应 `Device-Type`，再选择对应密钥解密。设备请求头只负责选密钥，不是身份认证信息，不能仅凭该值判断调用方可信。

<a id="ai-security-crypto-明文排除路径"></a>
### 明文排除路径

`exclude-paths` 是服务端控制的完整排除列表，支持如下路径模式。命中后，即使接口存在 `@ApiCrypto(true)`，请求体也不解密，响应体也不加密：

```yaml
yulinlin:
  security:
    crypto:
      exclude-paths:
        - /monitor/**
        - /actuator/health
        - /public/**
```

默认列表只有 `/monitor/**`。配置新列表会替换默认列表，因此使用监控模块时必须继续保留它。不要提供由客户端控制的“跳过加密”请求头，否则业务接口可能被绕过。

文件上传、文件下载、视频流、SSE、WebSocket、静态资源、健康检查及不使用此加密协议的第三方回调，应将实际路径加入排除列表。无注解不再跳过处理；`@ApiCrypto(false)` 也不是文件接口的完整排除方式，因为它仍会尝试解密非 JSON 正文。

<a id="ai-security-crypto-可选-aes-gcm"></a>
### 可选 AES-GCM

支付、订单等需要密文完整性校验的设备可以显式切换到 GCM：

```yaml
yulinlin:
  security:
    crypto:
      devices:
        web:
          key: ${YULINLIN_SECURITY_WEB_KEY}
          iv: ${YULINLIN_SECURITY_WEB_IV}
        ios:
          algorithm: AES/GCM/NoPadding
          key-encoding: BASE64
          key: ${YULINLIN_SECURITY_IOS_KEY}
        unknown:
          key: ${YULINLIN_SECURITY_UNKNOWN_KEY}
          iv: ${YULINLIN_SECURITY_UNKNOWN_IV}
```

GCM 要求 Base64 解码后恰好为 32 字节的密钥，不允许配置固定 `iv`。框架每次生成 12 字节随机 IV，Base64 解码后的报文结构为：

```text
12字节随机IV + 密文 + 16字节认证标签
```

GCM 使用以下 UTF-8 内容作为 AAD，客户端必须完全一致：

```text
1\n<规范化设备类型>\nA256GCM
```

例如 web 设备的 AAD 是 `1\nweb\nA256GCM`。密文、设备名、IV、认证标签或密钥不匹配都会导致解密失败；这是 GCM 相比默认固定 IV CBC 的主要安全优势。

<a id="ai-security-crypto-手动使用"></a>
### 手动使用

只需要手动调用时可设置 `advice-enabled=false`；该开关不会移除或替换已注册的 Codec。

存在默认或自定义加密实现时，统一注入公开的 `CryptoCodec`，与接口加解密使用同一个 Bean：

```java
import com.yulinlin.security.crypto.CryptoCodec;
import com.yulinlin.security.crypto.CryptoContext;

public class SecureValueService {
    private final CryptoCodec cryptoCodec;

    public SecureValueService(CryptoCodec cryptoCodec) {
        this.cryptoCodec = cryptoCodec;
    }

    public String encrypt(String deviceType, String value) {
        return cryptoCodec.encrypt(CryptoContext.of(deviceType), value);
    }

    public String decrypt(String deviceType, String ciphertext) {
        return cryptoCodec.decrypt(CryptoContext.of(deviceType), ciphertext);
    }
}
```

手动调用时传入规范设备名，并自行控制大小、处理异常。`CryptoContext.of` 使用空请求头；需要协议头时可显式构造 CryptoContext。没有自定义 Codec 且未配置设备密钥时不能直接注入 CryptoCodec。自定义协议、Bean 示例和响应约定见[自定义接口加解密](#ai-security-crypto-codec)。

<a id="ai-security-crypto-安全边界与限制"></a>
### 安全边界与限制

- 当前只支持 Spring MVC，不支持 WebFlux。
- 生产环境仍必须使用 HTTPS；接口加密不能替代 TLS。
- CBC 使用固定 IV，不能可靠发现密文篡改；高敏感业务选择 GCM。
- 浏览器必须持有共享 AES 密钥，因此网页脚本、浏览器扩展和自动化浏览器最终都能读取它。该能力只能提高普通采集脚本的成本，不能单独承担防爬虫职责。
- AES 不是密码哈希，用户密码必须使用专用密码哈希算法保存。
- 接口加密只适合 JSON 请求和 JSON/字符串响应，不适合 multipart、文件流、视频流、SSE 或 WebSocket。
- 日志不得记录密钥、IV、解密后的敏感正文或完整密文。
- 当前没有实现时间戳、nonce 防重放和密钥轮换，业务不能假设已经具备这些能力。
- 当前限流状态只存于单个 Java 进程；多实例部署时每个实例独立计数，不提供分布式强一致限流。
- 设备 ID 可以伪造，IP 也可能由 NAT 共享；限流用于控制接口频率，不能单独判断用户一定是爬虫。

接入时应使用真实客户端核对设备密钥、请求格式、响应类型及明密文兼容约定。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-crypto-codec"></a>
<!-- source: doc/security/crypto-codec.md -->
<a id="ai-security-crypto-codec-自定义接口加解密"></a>
## 自定义接口加解密

[文档首页](README.md) / [接口安全](security/README.md)

提供一个 CryptoCodec Bean，即可替换接口加密和解密，无需修改 Controller，也无需配置框架的 AES 密钥。

<a id="ai-security-crypto-codec-公开接口"></a>
### 公开接口

```java
package com.yulinlin.security.crypto;

public interface CryptoCodec {
    String encrypt(CryptoContext context, String plaintext);
    String decrypt(CryptoContext context, String ciphertext);
}
```

encrypt 和 decrypt 都处理字符串。对象由框架先转 JSON；R 响应只处理 data，其他字段保持不变。Codec 不负责 JSON 序列化、登录、权限或响应包装。

CryptoContext 提供框架规范化后的 `deviceType()` 和原请求头的只读副本 `requestHeaders()`。自定义实现可以根据 `X-Key-Id`、租户、Token 或协议版本选择密钥，但不能修改 Web 请求头。响应加密阶段的 `requestHeaders()` 仍然是原请求头，不是响应头。

<a id="ai-security-crypto-codec-注册业务实现"></a>
### 注册业务实现

放在业务配置类中，下面 BusinessCryptoService 是业务自己的加解密服务，不是框架类：

```java
import com.yulinlin.security.crypto.CryptoCodec;
import com.yulinlin.security.crypto.CryptoContext;
import org.springframework.context.annotation.Bean;

@Bean
public CryptoCodec cryptoCodec(BusinessCryptoService service) {
    return new CryptoCodec() {
        @Override
        public String encrypt(CryptoContext context, String plaintext) {
            String keyId = context.requestHeaders().getFirst("X-Key-Id");
            return service.encrypt(context.deviceType(), keyId, plaintext);
        }

        @Override
        public String decrypt(CryptoContext context, String ciphertext) {
            String keyId = context.requestHeaders().getFirst("X-Key-Id");
            return service.decrypt(context.deviceType(), keyId, ciphertext);
        }
    };
}
```

业务服务负责安全算法、密钥管理和密文格式，不能把 Base64 编码当作加密。实现必须线程安全，失败抛 CryptoException，不返回原始明文兜底。

| 场景 | 选择 |
| --- | --- |
| 有自定义 CryptoCodec Bean | 使用自定义实现，不要求配置 devices、key 或 iv |
| 无自定义 Bean，有设备密钥 | 使用默认多设备 AES |
| 无自定义 Bean，也无设备密钥 | 请求和响应均不做加解密 |

通常只提供一个 CryptoCodec Bean；多个时必须用 @Primary 明确选择。设备密钥配置不会将自定义实现与默认实现叠加使用。

<a id="ai-security-crypto-codec-保留的配置与行为"></a>
### 保留的配置与行为

```yaml
yulinlin:
  security:
    crypto:
      advice-enabled: true # 默认开启；false 只停用两个 MVC Advice，保留 Codec
      enabled: true # 无注解接口也默认要求密文请求、加密响应
      device-header: Device-Type
      exclude-paths:
        - /monitor/**
      max-request-size: 1MB
```

`advice-enabled=false` 时不注册框架的请求解密和响应加密 Advice，保留自定义 CryptoCodec，可继续注入和手动调用；不影响鉴权、限流，修改配置后需重启。注解不能覆盖该开关，业务自行注册的处理逻辑仍由业务管理。

`advice-enabled=true` 时，自定义实现与默认 AES 使用相同的全局规则：无需注解，enabled=true 时默认要求密文请求、加密响应。@ApiCrypto(false) 是请求兼容明文/密文、响应明文的例外；方法设置优先于类设置。enabled=false 时，所有接口（无注解或任意注解）都兼容明密文请求、返回明文，不是禁用解密。排除路径始终请求和响应都不处理，文件、监控及不走该协议的回调接口应配置排除，详见[规则表](#ai-security-crypto-接口注解)。

`context.deviceType()` 已去除首尾空白并转换为小写，只接受 1～32 位字母、数字、下划线或短横线。请求头缺失、空白或格式非法时传入 unknown；其他合法设备名原样传给自定义实现，不根据 YAML 设备列表过滤。业务决定未知设备使用哪组密钥或拒绝请求，设备类型不是身份凭证。

<a id="ai-security-crypto-codec-密文协议约定"></a>
### 密文协议约定

- 本接口支持 UTF-8 文本密文，不接收二进制报文或 JSON 密文对象。
- 兼容模式把去除首尾空白后以 `{`、`[` 开头的正文当作明文 JSON；严格模式拒绝此类明文。其他正文才交给 decrypt，因此 encrypt 不能返回以 `{`、`[` 开头的内容。
- decrypt 接收到的是原始正文字符串，包括空白、换行、引号和加号；框架不会提前改成 Base64、去引号或将空格替换为加号。这些兼容规则由自己的协议决定。
- encrypt 必须返回非空且非纯空白的密文；decrypt 不得返回 null。解密失败返回 HTTP 400，不再降级成明文；加密失败不返回未加密数据。
- 收到的正文和解密结果都受 max-request-size 限制；自定义实现还应避免无界分配内存。
- 响应仍使用 JSON 字符串，R.data 为密文时 crypt=true。客户端按接口原始类型解密为字符串或 JSON。
- 自定义实现的响应回写规范化的设备名，不自动发送 X-Yulinlin-Crypto 算法头；该头只用于默认 AES 协议。自定义客户端按双方约定识别密文，不依赖 AES 专属响应头。

请求和响应使用同一个 Codec。只改变一个方向的格式时，也必须保证另一个方向与客户端协议兼容。

<a id="ai-security-crypto-codec-手动调用"></a>
### 手动调用

注入 CryptoCodec 即可，与接口自动加解密使用相同的 Bean：

```java
CryptoContext context = CryptoContext.of("web");
String encrypted = cryptoCodec.encrypt(context, json);
String decrypted = cryptoCodec.decrypt(context, encrypted);
```

手动调用时由调用方提供规范设备名、控制大小并处理异常；`CryptoContext.of` 使用空请求头。如果手动调用也需要协议头，可以显式构造 `new CryptoContext(deviceType, headers)`。手动调用不会自动应用 @ApiCrypto、路径排除、JSON 序列化或响应包装。

---

下一步：[默认加密配置与前端对接](#ai-security-crypto)。

---

<a id="ai-security-rate-limit"></a>
<!-- source: doc/security/rate-limit.md -->
<a id="ai-security-rate-limit-限流与-ip-黑名单"></a>
## 限流与 IP 黑名单

[文档首页](README.md) / [接口安全](security/README.md)

注解限流、业务黑名单和 Nginx 可信真实 IP。

<a id="ai-security-rate-limit-本页导航"></a>
### 本页导航

- [接口限流](#ai-security-rate-limit-接口限流)
- [IP 黑名单](#ai-security-rate-limit-ip-黑名单)
- [自定义 IP 获取](#ai-security-rate-limit-自定义-ip-获取)
- [Nginx 真实 IP](#ai-security-rate-limit-nginx-真实-ip)

<a id="ai-security-rate-limit-接口限流"></a>
### 接口限流

`@ApiLimit` 可以放在 Controller 类或方法上，方法配置覆盖类配置。默认同一客户端对同一接口每分钟最多调用 60 次，并按 IP 隔离：

```java
import com.yulinlin.security.annotation.ApiLimit;
import com.yulinlin.security.limit.LimitBy;

@RestController
public class VideoController {

    // 等价于 count=60、interval="1m"、by=LimitBy.IP
    @ApiLimit
    @PostMapping("/video/list")
    public R<?> list(@RequestBody VideoListPo request) {
        return R.ok(videoService.list(request));
    }

    // 设备 ID 缺失或非法时自动回退到真实 IP
    @ApiLimit(count = 20, interval = "10s", by = LimitBy.DEVICE)
    @PostMapping("/video/like")
    public R<?> like(@RequestBody VideoLikePo request) {
        return R.ok(videoService.like(request));
    }
}
```

只写 `@ApiLimit(count = 20)` 等价于 `count=20, interval="1m", by=LimitBy.IP`：同一 IP 对同一接口在本机一个 60 秒固定窗口内最多放行 20 次，第 21 次拒绝。窗口从该客户端的首次请求开始计时，满 interval 后下一次请求开启新窗口。

interval 支持 `500ms`、`10s`、`1m`、`1h` 等带单位的时长。没有 `@ApiLimit` 的接口不参与限流；`OPTIONS` 请求跳过限流计数，但仍先检查 IP 黑名单。

超限时拦截器抛出 `com.yulinlin.security.limit.ApiLimitException`，不写响应体、不提交响应，Controller 不会执行。异常继承 ResponseStatusException，默认 HTTP 429，携带 Retry-After 响应头。业务方可通过 @ExceptionHandler 自己决定提示文案、返回结构和状态码。异常提供 getCount()、getInterval()、getBy() 和 getRetryAfterSeconds()；重试时间为距离本窗口结束的秒数，向上取整且至少为 1。

引入 starter 且没有自定义处理器时，StarterExceptionHandler 保留 Retry-After 并返回默认 JSON：

```json
{
  "data": null,
  "code": 429,
  "crypt": false,
  "ok": false,
  "msg": "请求过于频繁，请稍后再试",
  "timestamp": 1792070400000
}
```

业务自定义示例（优先于 starter 的默认处理器）：

```java
import com.yulinlin.security.annotation.ApiCrypto;
import com.yulinlin.security.limit.ApiLimitException;
import com.yulinlin.security.limit.IpBlockedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class BusinessExceptionHandler {
    @ApiCrypto(false) // 使用全局加密时，明确让这份错误提示保持明文
    @ExceptionHandler(ApiLimitException.class)
    public ResponseEntity<Map<String, Object>> limited(ApiLimitException error) {
        return ResponseEntity.status(429)
                .headers(error.getHeaders())
                .body(Map.of(
                        "code", "VIDEO_REQUEST_TOO_FAST",
                        "message", "操作太频繁，请稍后再试",
                        "retryAfterSeconds", error.getRetryAfterSeconds()));
    }

    @ApiCrypto(false)
    @ExceptionHandler(IpBlockedException.class)
    public ResponseEntity<Map<String, Object>> blocked(IpBlockedException error) {
        // error.getIp() 可用于业务审计，不必返回给客户端。
        return ResponseEntity.status(403)
                .body(Map.of("code", "IP_BLOCKED", "message", "访问受限，请联系客服"));
    }
}
```

自定义处理器通过 headers(error.getHeaders()) 保留重试提示，也可按业务协议自行设置；不依赖 starter 时，同样可以使用上述处理器。不提供自定义处理器时由 Spring MVC 默认处理 HTTP 429，响应体采用应用自己的默认错误配置。

各接口按 IP 或设备 ID 独立计数，不活跃记录随 interval 到期淘汰。maximum-size 限制本机保留的计数器数量；达到容量上限而被提前淘汰的客户端再次访问时会重新计数。多实例各自计数，不提供全局统一额度。

<a id="ai-security-rate-limit-ip-黑名单"></a>
#### IP 黑名单

IP 黑名单由业务实现 `IpBlacklist` 接口，自行选择数据存储。接口接收 `IpResolver` 解析的完整客户端地址（默认只在连接来自可信代理时才采用转发头，见下文）：

```java
import com.yulinlin.security.limit.IpBlacklist;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SecurityConfiguration {

    @Bean
    public IpBlacklist ipBlacklist(IpBlacklistService service) {
        return service::isBlocked;
    }
}
```

一个简单的本地实现：

```java
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class IpBlacklistService {
    private final Set<String> blockedIps = ConcurrentHashMap.newKeySet();

    public boolean isBlocked(String ip) {
        return blockedIps.contains(ip);
    }

    public void block(String ip) {
        blockedIps.add(ip);
    }

    public void unblock(String ip) {
        blockedIps.remove(ip);
    }
}
```

没有业务 Bean 时，框架注册默认空实现并放行所有 IP。命中黑名单时拦截器抛出 `com.yulinlin.security.limit.IpBlockedException`，不写响应体、不设置状态码、不提交响应，也不进入 Controller 或消耗限流额度。异常继承 `ResponseStatusException`，默认 HTTP `403`，通过 `getIp()` 提供本次被拒绝的地址。黑名单检查对所有 Controller 生效，不要求存在 `@ApiLimit`，并且先于 `OPTIONS` 放行判断。

业务方使用上面的 `@ExceptionHandler(IpBlockedException.class)` 自定义状态码、返回结构及提示文案；是否明文响应也由业务处理器及加密配置决定。未自定义时由已有的 starter 异常处理器或 Spring MVC 默认异常处理机制处理 `403`，拦截器不再强制返回固定 JSON。原来依赖固定错误结构的业务应补充异常处理器。

`isBlocked` 会在每次业务请求进入 Controller 前执行，应使用快速查询，避免同步慢 SQL。可使用业务缓存，或将数据库黑名单定时加载到本地。拉黑、解除、过期时间、CIDR 规则和管理接口都属于业务实现；框架传入 `IpResolver` 解析的地址。实现抛出的异常不会被静默当作放行，避免安全检查在故障时无声失效。

<a id="ai-security-rate-limit-自定义-ip-获取"></a>
#### 自定义 IP 获取

`com.yulinlin.security.limit.IpResolver` 是可替换的函数接口，方法为 `String resolve(HttpServletRequest request)`。安全模块默认注册 `TrustedProxyIpResolver`；业务方声明同类型 Bean 后默认实现自动退让。`@ApiLimit` 和 `IpBlacklist` 共用该接口，同一请求内复用解析结果；设备标识缺失或无效时也使用此结果。

默认实现的规则：

1. 先取 TCP 连接地址 `request.getRemoteAddr()`。连接地址不在 `trusted-proxies` 中时直接使用它，**不读取任何转发头**。`trusted-proxies` 默认为空，所以不配置时客户端无法通过请求头伪造 IP。
2. 连接地址是可信代理时读取 `ip-header`（默认 `X-Forwarded-For`），**从右往左**逐跳检查：跳过可信代理，第一个不可信的地址就是客户端；全部可信时取最左侧一项。遇到 `unknown`、主机名等非法值立即停止，使用它右侧最近确认的一跳，因此客户端自己写在最左侧的伪造值不会被采用。
3. 每一跳可以带端口（`203.0.113.1:51234`、`[2001:db8::1]:443`），会去掉端口并规范化。同名头出现多行时按顺序拼接，只检查最右侧 32 跳。
4. `ip-header` 设为 `Forwarded` 时按 RFC 7239 解析每段的 `for=` 参数（支持引号和方括号 IPv6），`for=unknown`、`for=_hidden` 视为非法跳。
5. 设为其他名称（例如 `X-Real-IP`、`CF-Connecting-IP`）时按单值头处理：只有恰好一个合法 IP 才采用，缺失、多值或非法时回退连接地址。
6. 不再读取 `Proxy-Client-IP`、`WL-Proxy-Client-IP`、`HTTP_*` 等历史请求头。

收到带转发头的请求、但连接地址是本机或内网地址且不在 `trusted-proxies` 中时，每分钟最多输出一次 WARN，提示把代理地址加入配置。

限流计数时 IPv6 地址按 `ipv6-prefix-length`（默认 64）聚合，例如 `2001:db8:1:2::1` 和 `2001:db8:1:2:ffff::9` 共用 `2001:db8:1:2:0:0:0:0/64` 的额度，因为一个宽带或手机用户通常拥有整个 /64，可以随意更换地址。IPv4 不受影响；`IpBlacklist` 和业务代码拿到的仍是完整地址。设为 `128` 可关闭聚合。

> **升级提示**：旧版本默认使用 `HeaderIpResolver`（信任 `X-Forwarded-For` 第一项及一组历史请求头），任何客户端都能伪造 IP 绕过限流和黑名单。新版本默认只信任连接地址。部署在 Nginx 或网关之后的项目必须把代理的地址或网段加入 `trusted-proxies`，否则所有请求都会按代理 IP 计数。此前依赖 `X-Real-IP` 的项目，请设置 `ip-header: X-Real-IP`，或改用下文的 `X-Forwarded-For` 配置。

例如直接按连接地址限流：

```java
import com.yulinlin.security.limit.IpResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ClientIpConfiguration {
    @Bean
    public IpResolver ipResolver() {
        return request -> request == null ? null : request.getRemoteAddr();
    }
}
```

业务代码也可注入该 Bean 调用 `resolve(request)`。实现需要线程安全，避免每次调用执行慢 SQL。无请求时默认实现返回 `null`；限流中自定义实现返回空值会回退连接地址，抛出的异常直接向上传递。关闭 `limit.enabled` 只关闭限流及黑名单接入，仍可注入 IP 解析器。`starter` 中静态的 `RequestUtil.getIp()` 不会自动调用此 Bean；需要真实 IP 的代码应注入 `IpResolver`。

旧的 `HeaderIpResolver` 仍然保留，但只在显式声明为 Bean 时使用。只有当所有请求都经过会**覆盖**（而不是追加）上述全部请求头的网关、且应用端口无法被直接访问时才适合使用：

```java
@Bean
public IpResolver ipResolver() {
    return new com.yulinlin.security.limit.HeaderIpResolver();
}
```

<a id="ai-security-rate-limit-nginx-真实-ip"></a>
#### Nginx 真实 IP

后端由 Nginx 代理时推荐：

```nginx
location /api/ {
    if ($request_method = OPTIONS) {
        return 204;
    }

    rewrite ^/api/(.*)$ /$1 break;
    proxy_pass http://127.0.0.1:9091;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
}
```

```yaml
yulinlin:
  security:
    limit:
      # Nginx 与 Java 在同一台机器；不同机器时填写 Nginx 的内网地址或网段，例如 10.0.0.0/8
      trusted-proxies: 127.0.0.1, ::1
```

默认实现从右往左解析，所以 `$proxy_add_x_forwarded_for`（在客户端原有值后追加真实连接地址）和 `$remote_addr`（直接覆盖）都可以使用；推荐前者，链路更完整。Java 服务端口仍应只允许 Nginx 访问。

多层代理时，把每一层的地址都加入 `trusted-proxies`。例如 `客户端 → CDN → SLB → Nginx → Java`：Nginx 的地址必须可信，CDN 和 SLB 的回源网段也要加入，否则解析结果会停在 CDN 节点的 IP。也可以在 Nginx 用 `real_ip` 模块先恢复真实客户端 IP，再用 `$remote_addr` 覆盖转发头。CDN 只提供单值头时，可设置 `ip-header: CF-Connecting-IP` 之类的名称，同时只信任 CDN 回源网段。

Spring Cloud Gateway 等 Java 网关转发时同理：网关默认在 `X-Forwarded-For` 末尾追加连接地址，把网关所在的地址或网段加入 `trusted-proxies` 即可。不要同时开启 `server.forward-headers-strategy: native` 或 `framework`：容器会先改写 `getRemoteAddr()`，与本模块重复解析。两者同时配置时启动日志会输出 WARN；二选一即可，使用本模块时设为 `none`。

`LimitBy.DEVICE` 读取 `Device-Id`，接受最长 128 个字符的字母、数字、点、下划线、冒号和短横线。设备 ID 由客户端提供，能够被修改或轮换，因此视频列表、详情和防采集接口应优先按 IP；设备维度适合点赞、收藏等正常设备行为的额度隔离，不能替代登录鉴权。

限流配置默认值：

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true` | 是否处理 `@ApiLimit` |
| `maximum-size` | `50000` | 本机同时保留的计数器上限，不是单接口请求次数 |
| `ip-header` | `X-Forwarded-For` | 可信代理传递客户端 IP 的请求头；`X-Forwarded-For`、`Forwarded` 按链解析，其他名称按单值解析 |
| `device-id-header` | `Device-Id` | `LimitBy.DEVICE` 使用的请求头 |
| `trusted-proxies` | 空 | 可信代理的 IPv4、IPv6 地址或 CIDR；为空时不读取任何转发头 |
| `ipv6-prefix-length` | `64` | 限流时 IPv6 按此前缀聚合，取值 32～128，`128` 表示不聚合 |

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-risk"></a>
<!-- source: doc/security/risk.md -->
<a id="ai-security-risk-行为风控-security-risk"></a>
## 行为风控 security-risk

[接口安全](security/README.md) / 行为风控

独立可选模块，统计用户主动进入播放时获取播放链接的行为。快切按不同资源统计，全天候按时间覆盖统计；列表、预加载、心跳和续签应使用其他行为类型。组件负责识别，业务 RiskControl 负责是否限制、限制多久和存储限制状态。异步行为历史不作为限制是否有效的权威来源。

<a id="ai-security-risk-依赖与最小配置"></a>
### 依赖与最小配置

引入 com.yulinlin:security-risk:3.0。默认 disabled；默认 ORM 行为存储配合 mysql、h2 或 postgresql，业务也可以提供自己的 BehaviorStore。

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>security-risk</artifactId>
    <version>3.0</version>
</dependency>
```

```yaml
yulinlin:
  h2:
    schema-mode: CREATE
  security:
    risk:
      enabled: true
      mode: BLOCK          # 必须提供 RiskControl；OBSERVE 只观察新命中
      group: risk-db       # ORM 数据源组名称，省略则默认组
      behaviors:
        video-play-url:
          components: [fast-switch, active-access]
          fast-switch:
            rapid:
              window: 5m
              gap: 2s
              min-videos: 50
            normal:
              window: 15m
              gap: 5s
              min-videos: 200
              min-ratio: 0.70
          active-access:
            window: 6h
            active-ratio: 0.90
            min-requests: 60
```

以上就是两个默认组件的默认阈值；可只配置行为名及 components。mode 未配置时为 OBSERVE。每个行为可设置 enabled=false；components 可为空以停用识别。已提供 RiskControl 时，即使当前组件只观察或行为已关闭，业务返回的已有有效限制仍会拦截。

内置组件可分别设置 fast-switch.mode / active-access.mode 覆盖全局模式。自定义组件使用 component-modes，例如 component-modes.business-check: OBSERVE；覆盖项必须引用已选择的自定义组件。只要任一启用行为的组件最终模式为 BLOCK，就必须提供唯一的 RiskControl Bean，否则启动失败。组件重复、未知组件、无效窗口、比例或容量配置同样启动报错。

group 仅供默认 OrmBehaviorStore 选择数据源。自定义 BehaviorStore 可自行读取或忽略它，RiskControl 的存储不受 group 限制。框架没有 block-duration，也不代替业务默认封禁三十分钟。

<a id="ai-security-risk-规则语义"></a>
### 规则语义

| 组件／档位 | 条件 |
| --- | --- |
| fast-switch / rapid | 最近 5 分钟内，切入间隔严格小于 2 秒的不同目标视频至少 50 个；不额外检查比例 |
| fast-switch / normal | 最近 15 分钟至少 200 个不同视频，其中切入间隔小于或等于 5 秒的视频比例至少 70% |
| active-access / continuous | 最近完整 6 小时中，36 个十分钟段至少 33 个有请求，并且请求总量至少 60 |

快切每次有效事件都判断，不需要等待窗口满。两个快切窗口均为 [当前时刻-window, 当前时刻]，计算一条切换时前后两个事件都必须在对应窗口内；恰好等于左边界仍计入，超出边界的前驱不能贡献快切。

先根据同一用户＋行为的原始有效事件计算相邻间隔，再按 resourceId 去重。相邻资源不同才能产生快切；同一视频在窗口内只计一份，存在符合条件的切入记录就计为快切视频。重复访问不会增加不同视频数量，但仍更新原始事件的相邻关系。第一条只建立前驱，最早第 51 条请求产生第 50 个极速目标。资源为 null 的事件不能判断快切，并中断可判定的资源前驱；全天候组件仍记录它。

普通档比例是窗口内快切不同视频数／全部不同视频数；200 是最低样本数，不是仅保留最后 200 个。一次慢切换不清零，旧事件按时间退出窗口。极速阈值恰好 2 秒不计入，普通阈值恰好 5 秒计入。

全天候只使用已完成的十分钟段，当前段记录但不参与本次判断。窗口为十分钟的整数倍，不超过 memory.retention。首次事件不在段起点时，第一次完整判断可能比六小时稍晚、不足十分钟；没有新请求时不自动触发。大量请求不能替代空闲时间：每小时访问十分钟、休息五十分钟，六小时只有 6 个活跃段。

| 示例（均为不同视频） | 默认规则结果 |
| --- | --- |
| 每秒一个 | 约五十秒达到极速档 50 个目标 |
| 每四秒一个 | 第 200 条、首条后 796 秒达到普通档 |
| 每隔一、三、五分钟，持续六小时 | 完整窗口形成后命中全天候 |
| 每小时访问十分钟，其余休息 | 不因总量大就命中全天候 |

这些是业务访问限制信号，不证明用户一定使用机器人。阈值应以正常访问和采集记录共同回放验证。

<a id="ai-security-risk-接入重要接口"></a>
### 接入重要接口

使用 ApiRisk 时，身份来自 ISecurityManager，不读取前端提交的 userId。参数方式的顺序为登录恢复 → 风控 → 现有 ApiLimit → Controller/业务事务。JSON 方式先校验登录，待请求体完成解密和反序列化后执行风控，仍在 Controller 方法和业务事务执行前；ApiLimit 在请求体读取前执行。匿名调用受保护接口返回 401，业务返回有效限制时抛出默认 HTTP 429 的异常；具体规则和统计只供服务端查询。

```java
import com.yulinlin.security.risk.ApiRisk;
import org.springframework.web.bind.annotation.*;

@RestController
class VideoController {
    @GetMapping("/video/{videoId}/play-url")
    @ApiRisk(value = "video-play-url", resource = "videoId")
    public String playUrl(@PathVariable String videoId) {
        // 只有风控允许才执行到这里，再调用业务 Service 生成链接。
        return "...";
    }
}
```

资源统一用 resource 指定字段名，按“路径变量 → 请求参数（query/form）→ JSON 请求体”的顺序提取。GET、表单、JSON 都使用同一个注解属性；JSON 示例：

```java
public record PlayRequest(String videoId) {}

@PostMapping("/video/play-url")
@ApiRisk(value = "video-play-url", resource = "videoId")
public String playUrl(@RequestBody PlayRequest request) {
    // 风控已通过，请求体仍可正常使用；业务事务放在这里调用的 Service。
    return videoService.playUrl(request.videoId());
}
```

请求正文：

```json
{"videoId":"video-123"}
```

- resource 支持点分隔嵌套 JSON 字段，例如 video.id 对应 {"video":{"id":"video-123"}}；路径变量和请求参数则按完整字段名查找。
- 同名值同时存在时，路径变量优先，其次请求参数，最后 JSON。已存在但为空白或不合法的值返回 400，不向后回退。一次请求只记录一次行为。
- JSON 请求声明 Content-Type 为 application/json 或 +json，使用 @RequestBody DTO、Map、JsonNode、JSON 字符串或 HttpEntity<DTO> 接收。先完成现有 CryptoRequestBodyAdvice 解密和转换，再按应用 ObjectMapper 的字段命名规则提取；Controller 收到的对象保持正常。
- 资源 ID 接受字符串或数字。所有来源均未找到/null 时，仍按登录用户＋行为统计，资源记为 null。空白、超过 256 字符、JSON 字段为对象/数组/布尔值时返回 400。
- 空的可选请求体、无 Content-Type 或非 JSON 正文同样经过风控，只是不从正文提取资源。请求体是否必填、是否支持该格式仍由 Spring MVC 决定；无效 JSON 在转换/解析时返回 400。已经记录的行为不会因后续参数校验或业务失败撤回。
- 不填写 resource 时，只按登录用户＋行为统计。客户端提交的 userId、behaviorType 不用于决定身份和规则。

静态资源和 OPTIONS 不计入；MVC 异步再派发不会重复记录。原先两个资源来源属性已统一为 resource，调用方直接替换属性名即可。

需要自定义资源提取、明确分开续签/预加载或复用已验证身份时，采用 Java 接口：

```java
import com.yulinlin.security.auth.ISecurityManager;
import com.yulinlin.security.risk.RiskService;
import com.yulinlin.security.risk.ApiRiskException;
import com.yulinlin.security.risk.RiskModels.BehaviorEvent;

// 在不带业务事务的入口中：
String userId = securityManager.requireUser().getUserId();
var event = new BehaviorEvent(userId, "video-play-url", videoId);
var decision = riskService.checkAndRecord(event);
if (!decision.allowed()) {
    throw new ApiRiskException(event, decision);
}
// 再调用带事务的业务 Service。
```

同一次行为选择注解或手工入口之一，不叠加记录。Java 入口是可信服务端 API；多租户可把租户和用户组合成稳定的 userId。调用时若已有框架事务或原生 Spring 活动事务，会明确报错，避免把检查放在已经执行的业务之后。

本模块统计的是已认证的重要接口调用尝试，不能把记录当成“确实成功取得播放地址”。业务后续失败仍保留行为。播放心跳、正常续签、预加载应使用其他行为或不接入该规则；资源相同的不同请求仍计入全天候请求数，但不重复增加快切视频数。

BehaviorEvent 的第四个可选参数 eventId 只能由可信服务端提供。本机使用有界缓存，在保留期内尽量复用同一事件的结果；缓存淘汰或重启、跨实例后不保证计数层去重。数据库写入与后台重试按事件 ID 幂等。不要把任意客户端提供的固定 ID 用作事件 ID，否则会把不同请求错误合并。userId 最大 128 字符，resourceId 最大 256，eventId 最大 128；空白 ID 拒绝，resourceId/eventId 可为 null。

<a id="ai-security-risk-业务-riskcontrol"></a>
### 业务 RiskControl

RiskControl 是限制状态的权威来源，方法均同步调用：

```java
public interface RiskControl {
    Optional<Restriction> findRestriction(Subject subject);
    Optional<Restriction> onRisk(Subject subject, List<Match> hits);
    void release(Subject subject);
}
```

- findRestriction 只返回当前仍有效的限制，过期判断由业务完成。框架不会从审计快照恢复出一个实际有效的封禁。
- onRisk 每次命中请求最多调用一次，参数包含所有 BLOCK 组件的命中；观察组件仍执行并写入结果，但不进入处罚参数。业务自行决定限制时间、永久限制、存储位置及重复命中是否延长。
- 返回 Optional.empty() 表示业务不限制，本次继续以 SUSPECTED 放行；返回 Restriction 则拦截当前请求。查询／处置异常直接传播，不会静默当作放行。
- Restriction(id, reason, expiresAt)：id 标识同一份有效限制，expiresAt 是 epoch 毫秒；null 表示永久或不提供截止时间。到期时间供响应和审计使用，后续是否有效仍以业务查询为准。
- 建立限制后重置组件统计；已有有效限制的请求不再送入判断组件。解除或业务确认到期后重新观察。
- 方法在本机同一主体锁内调用，应快速返回，优先接入已有缓存／业务服务。框架不会替业务保证跨节点幂等；多实例同时命中、网络失败后重试必须由业务正确处理。
- 同一稳定 eventId 在本机缓存未淘汰时，onRisk 失败后重试不重复计算组件；没有 eventId、进程重启或跨节点重试，仍由业务保证处置幂等。

可直接运行 [AdminRiskControlTest](../admin/src/test/java/com/yulinlin/admin/risk/AdminRiskControlTest.java)：示例业务自行限制十分钟，验证到期、永久限制及人工解除。里面的内存 Map 只用于测试，生产替换为业务 DAO／缓存。业务注册该接口的 Bean 即可，框架不提供默认处罚实现。

<a id="ai-security-risk-自定义组件"></a>
### 自定义组件

RiskDetector 的同一 Subject 调用由服务串行化，不同主体可以并发。业务以 Bean 注册后，在 components 中选择其 id；仅注册而未选择的组件不会执行。使用自己的 ID 代替某个内置 ID 即可替换判断；同 ID 重复注册启动报错。

```java
import com.yulinlin.security.risk.RiskDetector;
import com.yulinlin.security.risk.RiskModels.*;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;

@Component
public class BusinessRiskDetector implements RiskDetector {
    public String id() { return "business-check"; }

    public Detection detect(BehaviorEvent event, long occurredAt) {
        boolean hit = "sensitive".equals(event.resourceId());
        var matches = hit
                ? List.of(new Match(id(), "sensitive-resource", occurredAt, occurredAt,
                        "命中业务资源规则", Map.of()))
                : List.<Match>of();
        return new Detection(id(),
                hit ? DetectionStatus.MATCHED : DetectionStatus.NORMAL,
                null, matches, Map.of());
    }

    public void reset(Subject subject) {
        // 有状态组件在这里清理指定主体；这个示例无状态。
    }
}
```

配置 components: [fast-switch, active-access, business-check] 即可启用。自定义参数由业务配置类管理；默认服务不会自动发现或序列化自定义组件内部对象。需要 Redis、分布式统计或重启恢复时，组件自己管理，且应考虑同步调用耗时。

组件返回 Detection(componentId, status, reason, matches, statistics)。状态为 OBSERVING、NORMAL、MATCHED、CAPACITY；只有 MATCHED 能携带且必须携带 Match。Match 包含组件 ID、档位 ID、窗口、原因、计数指标。快切指标 videos/fastVideos，全天候指标 requests/activeBuckets/totalBuckets；比例可从计数计算。所有启用组件都会收到事件，不因第一个命中而短路。

reset 必须幂等，在建立／发现新的限制、解除或豁免时调用。本机空闲回收及服务关闭调用可选 evict(subject)，默认委托 reset；使用共享 Redis 状态的组件可覆盖 evict，只释放本机资源并自行管理共享状态过期，避免一个节点退出就清掉其他节点的数据。自定义组件异常直接传播，不当作 NORMAL。内置两个组件由服务创建，业务传入的是额外组件列表。

<a id="ai-security-risk-自定义风控拦截提示"></a>
### 自定义风控拦截提示

@ApiRisk 在业务返回限制时抛出 ApiRiskException，不自行写响应；JSON、路径和参数入口一致。业务可以提供 @ExceptionHandler 决定状态码、文案及结构。手工入口仍返回 Decision，调用方检查 allowed 后自行抛出异常。

```java
@ExceptionHandler(ApiRiskException.class)
public ResponseEntity<Map<String, String>> riskBlocked(ApiRiskException error) {
    return ResponseEntity.status(429).headers(error.getHeaders())
            .body(Map.of("code", "VIDEO_RISK", "message", "访问暂时受限，请稍后再试"));
}
```

ApiRiskException 默认 HTTP 429。只有业务提供正的截止时间时才生成 Retry-After，向上取整且至少一秒；永久／未知截止时间不发送该头，getRetryAfterSeconds() 返回 0。Decision.blockedUntil=0 不代表放行，必须看 allowed/status。公开播放接口的错误响应只返回业务提示；管理页面可通过下述有权限校验的报告接口查询规则与统计。启用全局响应加密时，可按已有 CryptoAdvice 规则决定错误是否加密。

<a id="ai-security-risk-导入历史行为并回放"></a>
### 导入历史行为并回放

RiskReplay 接受 ReplayEvent(userId, behaviorType, resourceId, eventId, occurredAt)。历史时间必须为原始 epoch 毫秒；不要循环调用在线 checkAndRecord 导入旧记录，它使用当前服务器时间。

```java
var replay = new RiskReplay(riskProperties);
var results = replay.replay(events);

results.forEach(row -> System.out.printf("原始下标=%d 时间=%d 组件=%s 命中=%s%n",
        row.inputIndex(), row.event().occurredAt(),
        row.decision().components(), row.decision().matches()));

// 每次 replay 都调用工厂，不能传线上正在使用的组件实例。
var customReplay = new RiskReplay(riskProperties,
        () -> List.of(new BusinessRiskDetector()));
```

每次回放使用空白独立状态，稳定按时间升序排序，同一毫秒保留输入顺序，不修改输入 List。inputIndex 是排序前从零开始的下标。事件时间驱动窗口和去重缓存到期，不需要 sleep，不自动补造结尾请求。

回放只验证识别：不初始化数据库、不创建后台工作线程、不恢复线上快照、不调用 RiskControl。即使配置 BLOCK，也只返回允许访问的 SUSPECTED 及完整命中结果，不伪造业务封禁时长、到期或解除。在线与回放复用相同组件，但业务限制后暂停统计的效果不在离线回放里模拟。

自定义工厂必须返回新的隔离实例；框架不能阻止用户组件自行访问线上 Redis，因此应使用独立状态空间或测试实现。重复调用 replay 会重置观察窗口，不能把一段连续历史分批 replay 后拼成同一次统计。一次回放持有输入、排序副本和逐条结果，适合受控规模的样本。

Date / DateTime 用 getTime()；LocalDateTime 或无时区字符串按来源时区转换为 epoch 毫秒。不要依赖运行机器默认时区。可直接运行 [AdminRiskReplayTest](../admin/src/test/java/com/yulinlin/admin/risk/AdminRiskReplayTest.java)，包含极速、普通、六小时、间歇访问、自定义组件及真实 JSON 导入，格式见 [admin 测试说明](../admin/src/test/README.md#行为风控历史回放)。

直接连接历史库验证时，创建并填写 `admin/src/test/resources/application-risk-local.yml`，运行 [AdminRiskDatabaseReplayTest](../admin/src/test/java/com/yulinlin/admin/risk/AdminRiskDatabaseReplayTest.java)。[本地数据源回放说明](../admin/src/test/README.md#从本地配置的数据源读取历史)提供可复制的 YAML 示例，包含 MySQL／PG／H2 连接、字段映射、规则阈值及完整操作步骤；实际本地文件忽略 Git。默认读取配置时区下今天零点至运行时间的全部用户，也可指定用户及历史时间范围。ORM 在同一只读快照中分页读取全部记录，逐用户独立回放，输出 Markdown／JSON 用户报告及首次命中依据，不建表、不写库。大量数据的内存边界也见上述说明。

<a id="ai-security-risk-返回给管理页面的分析报告"></a>
### 返回给管理页面的分析报告

`RiskReplay.report` 返回可直接由 Jackson 序列化的 `RiskReport`，用于命中原因、统计卡片、小时分组和趋势图。它复用同一组检测组件，不改变阈值，也不调用 RiskControl；`suspected=true` 表示这段历史命中过规则，当前是否封禁仍由业务 RiskControl 决定。

```java
var subject = new RiskModels.Subject(userId, "video-play-url");
RiskReport report = new RiskReplay(riskProperties).report(
        subject, from, to, ZoneId.of("Asia/Shanghai"), events);
// Controller 直接 return report，或者放入业务已有的响应包装。
```

`from / to` 为 epoch 毫秒，范围 `[from,to)`。调用方必须提供这个用户、这个行为、这个范围的完整历史，不能只传页面当前一页；混入其他主体或范围外事件会报错。事件按时间稳定排序，同一时刻按输入顺序处理，建议查询按 `crt_time,id` 排序。相同非空 eventId 在本次报告内只保留排序后的首条，并统计重复及内容冲突；无 ID 的事件不去重。每次调用从空白状态观察，不自动补出结尾请求。

业务 HTTP 接口示例（路径、权限码和历史查询实现由业务定义，框架不会自动注册此 URL）：

```java
import com.yulinlin.security.annotation.ApiPerm;
import com.yulinlin.security.risk.*;
import com.yulinlin.security.risk.RiskModels.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.web.bind.annotation.*;
import java.time.ZoneId;
import java.util.List;

@Configuration
@EnableConfigurationProperties(RiskProperties.class)
class RiskReportConfiguration {
    @Bean
    RiskReplay riskReplay(RiskProperties properties) {
        return new RiskReplay(properties);
        // 自定义组件沿用上节的 Supplier，每次提供隔离实例。
    }
}

// 业务实现并注册 Bean：用 ORM 查询完整历史并转换为 ReplayEvent。
interface RiskHistorySource {
    List<ReplayEvent> loadAll(Subject subject, long from, long to);
}

@RestController
class RiskReportController {
    private final RiskReplay replay;
    private final RiskHistorySource history;

    RiskReportController(RiskReplay replay, RiskHistorySource history) {
        this.replay = replay;
        this.history = history;
    }

    @ApiPerm("risk:read")
    @GetMapping("/admin/risk/users/{userId}/report")
    public RiskReport report(@PathVariable("userId") String userId,
                             @RequestParam("from") long from,
                             @RequestParam("to") long to) {
        if (from < 0 || to <= from || to - from > 86_400_000L)
            throw new IllegalArgumentException("请选择不超过一天的有效范围");
        var subject = new Subject(userId, "video-play-url");
        return replay.report(subject, from, to, ZoneId.of("Asia/Shanghai"),
                history.loadAll(subject, from, to));
    }
}
```

这里的一天是管理查询的样例上限，业务可调整，并应限定单次记录量及租户可访问范围。只做离线分析时无需启用线上 risk.enabled；仍需配置 behaviors。报告会持有历史与逐条检测结果，较大范围可由业务离线生成并缓存。框架不查询视频标题，页面记录列表、标题和翻页仍使用业务原有接口。

| 页面内容 | 返回字段 | 含义 |
| --- | --- | --- |
| 状态标签、命中原因 | `status / suspected / incomplete / hits` | NO_DATA 无记录；DISABLED 行为未开启；OBSERVING 观察不足；NOT_MATCHED 未命中；SUSPECTED 曾命中；INCOMPLETE 存在容量缺口。曾命中也可能同时 incomplete，未命中不等于确定正常 |
| 请求数、不同视频数、起止时间 | `summary` | 去重后的 requestCount、distinctResources、firstEventAt / lastEventAt；重复 ID 和缺失视频 ID 单独计数 |
| 两档快切次数及占比 | `switches.rapid / switches.normal` | count 是原始相邻不同视频的快切次数；ratio 的分母为 differentResourceSwitches；longestRun 是最长连续快切次数 |
| 最长连续访问 | `activity.longestVisit` | start / end / durationMillis / requestCount；相邻请求间隔严格超过五分钟才断开，是请求序列跨度，不代表观看时长 |
| 活跃分钟与峰值 | `activity` | activeMinutes、longestConsecutiveMinutes、peakMinuteRequests、peakFiveMinuteRequests；五分钟峰值按连续五个自然分钟求和 |
| 首次命中证据 | `hits[].fastSwitch / activeAccess / statistics` | 保存首次触发时的窗口；同一毫秒后续请求不计入首次证据。firstMatchedAt / lastMatchedAt 表示该规则首次／末次命中；matchedRequestCount 是命中请求数，不是独立攻击次数 |
| 六小时覆盖图 | `bestActiveWindow` | 检测时已经形成的完整窗口中，优先覆盖桶最多、再请求最多的窗口；没有完整窗口时为 null |
| 分钟趋势与小时分组 | `minutes / hours` | `{start,end,count}`，包含起点、不包含终点；分钟／小时只返回非空桶，页面可补零；小时按 zoneId 分桶 |
| 实际阈值说明 | `rules` | 本次配置快照。极速 minRatio 为 null，表示没有占比要求；禁用的内置组件规则为 null，自定义组件 ID 单独列出 |

所有时间／时长都是毫秒，比例是 `0..1`，分母为零时为 null；页面展示百分比时乘以 100。不传 ZoneId 的重载使用 UTC，建议明确传入业务时区。

注意两种占比不同：`switches.normal.ratio` 是**所选范围的快切次数 / 不同视频切换次数**；`hits[].fastSwitch.fastVideoRatio` 是**首次命中窗口内的不同快切目标视频数 / 不同视频数**，后者才是普通档 70% 判定的依据。极速仍为五分钟内 `<2秒` 的不同快切目标视频至少 50 个，没有占比条件；普通档包含恰好五秒。

全天候按完整六小时里的十分钟桶覆盖计算，不表示六小时内每分钟都在访问。`activeAccess` 同时返回 activeBuckets / totalBuckets、实际 activeMinutes、含窗口边界的最长无请求间隔、包含零计数的 buckets，供人工复核。`complete` 仅说明检测器的观察时间足够，不能证明来源数据库没有漏记。`hits[].endInclusive` 在快切为 true、全天候为 false；自定义组件为 null，保留其 reason / statistics 而不猜测窗口语义。

现有本地名单可运行 [AdminRiskReportTest](../admin/src/test/java/com/yulinlin/admin/risk/AdminRiskReportTest.java) 导出单用户 JSON、多人 JSON 与详细依据，步骤见 [admin 测试说明](../admin/src/test/README.md#导出给页面使用的详细报告)。

<a id="ai-security-risk-存储与性能边界"></a>
### 存储与性能边界

默认 BehaviorStore 使用现有 ORM 的普通查询、批量插入、按主键更新及事务，没有手写复杂 SQL、数据库 JSON 查询或方言分支。自定义 Bean 自动替换默认实现。

- 只有 yulinlin_risk_event 和 yulinlin_risk_state 两张当前使用的表。复用数据源 schema-mode（CREATE / VALIDATE / NONE），无需额外 schema-packages；初始化和可读性检查失败阻止启动。详见[自动建表与索引](#ai-datasources-schema)。
- 时间为 epoch 毫秒 BIGINT，payload 为完整 JSON 文本。事件按 ID 幂等，快照按进程 streamId 与版本单调更新；快照保存默认组件的完整有界状态，旧版本不能覆盖新版本。
- 启动阶段完成默认组件快照恢复后才接受检查，避免恢复与在线事件合并造成重复统计。恢复失败记录错误，未恢复主体从新窗口观察。配置签名变化时旧统计失效；多实例只恢复主体最新一份，不累加继承快照。
- 快照中的 restriction 只用于审计；当前是否限制始终查询业务 RiskControl。快照和业务限制不是同一事务。
- 请求线程不访问 BehaviorStore，但会同步访问业务 RiskControl 和自定义组件；默认识别在内存执行。
- 明细队列满时丢弃新增明细并增加 droppedEvents，内存统计继续；写入失败有限重试。快照失败保留脏状态，稍后保存最新完整版本。
- 内存默认最多 10000 个主体，单主体每个快切窗口最多 20000 条资源事件；容量满时返回 CAPACITY 并说明统计不完整。某档容量不完整时不据其比例判定命中，另一完整档仍可独立命中。新增主体容量不足也不会绕过 RiskControl 已有有效限制。
- 空闲超过 memory.retention 且快照已保存的主体可回收，之后重新观察。资源事件窗口会自行淘汰旧记录，全天候只保留必要十分钟桶。
- 默认单机统计，多实例不保证即时一致。进程崩溃可能丢失尚未落库的明细和统计；正常关闭等待 shutdown-timeout，超时不承诺全部保存。

可选调优配置，通常不必填写：

```yaml
yulinlin:
  security:
    risk:
      memory:
        maximum-size: 10000
        maximum-events-per-subject: 20000
        retention: 24h                 # 最多 7d，必须覆盖组件窗口
        restore-on-startup: true
      storage:
        retention: 24h                 # >= memory.retention；这里没有 group
        cleanup-interval: 1h
      async:
        batch-size: 500
        queue-capacity: 50000
        flush-interval: 1s
        snapshot-interval: 5s
        retry-count: 3
        retry-interval: 5s
        shutdown-timeout: 10s
```

<a id="ai-security-risk-管理接口与扩展"></a>
### 管理接口与扩展

RiskService.inspect / listRisks 返回本机最后观察的统计与限制审计信息，不代表业务当前权威限制列表；业务当前状态应查询 RiskControl。history 是同步数据库管理查询，分页 limit 为 1..1000，时间范围 [from,to)，按时间、事件 ID 排序。业务自行给管理入口加权限。

release 调用业务 RiskControl.release，再重置组件。exempt 保留本机临时豁免能力，但不会覆盖业务已有有效限制；若需解除，先由业务解除限制。管理变化不自动广播其他实例。metrics 提供主体数、待写队列、丢弃、存储失败、容量绕过及恢复状态。

完整替换 RiskService Bean 时，业务自行管理生命周期、识别和处置流程。框架不自动踢登录会话，也不实现 JWT 撤销。

<a id="ai-security-risk-从旧版迁移"></a>
### 从旧版迁移

- storage.group 改为顶层 risk.group。
- 删除 block-duration；BLOCK 必须提供业务 RiskControl。旧的框架临时限制不自动迁移为业务处罚记录。
- behaviors.*.rules、ACTIVE_MINUTES / DENSE_ACCESS 改为 components 和上述两类组件配置。
- RiskRule、RiskActionHandler 已移除，分别迁移至 RiskDetector、RiskControl。旧配置会明确绑定失败，避免静默失效。
- Match 改为组件／档位／统计指标；Decision 增加 components 与 restriction。Snapshot / Restored / View 改为完整组件状态，不再暴露旧 Minute 列表；自定义 BehaviorStore 需同步调整。
- 旧分钟快照不兼容，首次升级重新观察；旧 yulinlin_risk_minute 表不再使用，框架不会擅自删除。旧行为明细仍可读取，其旧计数字段不会映射为新版组件统计。
- RiskReplay 的自定义扩展改为 Supplier<List<RiskDetector>>，每次回放创建新实例。回放不再模拟固定封禁时长。

<a id="ai-security-risk-验证"></a>
### 验证

覆盖严格两秒、五秒包含边界、200 个视频与比例边界、50 个不同快切目标、重复视频、缺失资源、窗口外前驱、六小时覆盖率与请求数、首次不完整时间段、状态容量、快照恢复、业务期限／永久限制／拒绝处罚、重复处置失败重试、组件模式、自定义组件、配置绑定、MVC JSON／解密／异常响应、ORM 实际存储及回放隔离。

```text
mvn -pl security-risk,admin -am test -Dtest=Risk*Test,ApiRiskExceptionTest,OrmBehaviorStoreTest,AdminRisk*Test -Dsurefire.failIfNoSpecifiedTests=false
```

H2 覆盖普通模式和 MYSQL 兼容模式，不等于真实 MySQL 服务验证。RiskPostgresqlIntegrationTest 需要显式提供 pg.test.url，使用随机 Schema 并在结束后清理。性能需按实际主体数、事件量和快照吞吐压测。

---

<a id="ai-security-user"></a>
<!-- source: doc/security/user.md -->
<a id="ai-security-user-用户模型与安全管理器"></a>
## 用户模型与安全管理器

[文档首页](README.md) / [接口安全](security/README.md)

统一 `login(LoginRequest)`，通过 `LoginAuthenticator<T>` 扩展认证方式，用认证器 `name()` 记录本次登录的 `authType`。

<a id="ai-security-user-本页导航"></a>
### 本页导航

- [登录用户模型](#ai-security-user-登录用户模型)
- [安全管理器](#ai-security-user-安全管理器)
- [业务账号认证](#ai-security-user-业务账号认证)
- [业务密钥认证](#ai-security-user-业务密钥认证)
- [根据用户 ID 登录](#ai-security-user-根据用户-id-登录)
- [自定义认证方式](#ai-security-user-自定义认证方式)
- [一个业务组件实现两个接口](#ai-security-user-一个业务组件实现两个接口)
- [常用组件扩展入口](#ai-security-user-常用组件扩展入口)
- [加载用户信息](#ai-security-user-加载用户信息)
- [会话管理与数量限制](#ai-security-user-会话管理与数量限制)

<a id="ai-security-user-登录用户模型"></a>
### 登录用户模型

`com.yulinlin.security.auth.IUserDetails` 由业务安全 DTO 实现：

```java
public interface IUserDetails {
    String getUserId();
    String getUsername();
    Set<String> getRoles();
    Set<String> getPermissions();
    Object getAttribute(String name);
    // 接口还自带 hasRole(role)、hasPermission(permission)。
}
```

角色/权限使用 Set，执行精确且区分大小写的判断，不解释通配符；集合或检查参数为 null 时返回 false。未知 attribute 返回 null。用户模型不得包含密码、密码哈希、API Key、Token 等凭证；`authType` 属于某次登录，不放进用户模型。

完整项目案例见 [Admin RBAC](#ai-practice-rbac)：同一业务 Bean 实现 LoginAuthenticator<PasswordLogin> 与 UserStore，Controller 使用 login(new PasswordLogin(...))。

<a id="ai-security-user-安全管理器"></a>
### 安全管理器

```java
import com.yulinlin.security.auth.*;

// 以下是不同场景的替代写法，不需连续登录。
LoginResult result = SecurityUtil.login(new PasswordLogin(username, password, "web"));
LoginResult partner = SecurityUtil.login(new ApiKeyLogin(apiKey, "server"));
// 仅限服务端已完成可信外部验证的场景，详见下文。
LoginResult trusted = SecurityUtil.login(new UserIdLogin(verifiedUserId, "web"));
```

也可注入 `ISecurityManager` 调用 `login(request)`。PasswordLogin、ApiKeyLogin、UserIdLogin 省略/null 设备时默认 `default`，空白或首尾含空白的设备被拒绝。密码/密钥不 trim。业务验证码、外部授权回调验证应在相应业务认证流程完成；设备不是身份凭证，不自动读取加密用 Device-Type 请求头。

`LoginResult(token, expiresAt, user, authType)` 返回安全用户及登录信息。JWT/Sa-Token 返回 Token；自定义的会话型实现可以返回 null 的 token/expiresAt。`authType` 取自实际成功认证器的 name，不是客户端参数，也不是 Java 类名或 Bean 名。

```java
String type = SecurityContext.getAuthType(); // 例如 password、api-key、sms、user-id
String same = SecurityUtil.getAuthType();
IUserDetails current = SecurityUtil.getUserDetails(); // 匿名为 null
IUserDetails required = SecurityUtil.requireUser();  // 匿名抛 LoginException
String userId = SecurityUtil.getUserId();
SecurityUtil.hasRole("admin");
SecurityUtil.hasPermission("video:update");
SecurityUtil.refresh();       // 刷新用户，不改变登录方式，不重新签发 Token
SecurityUtil.getUserDetails(otherUserId); // 只查询用户，不切换身份
SecurityUtil.logout();
```

authType 在后续请求中保持为本次登录的认证来源。JWT/Sa-Token 缺少 authType 的凭证会被拒绝，需要重新登录；不推测默认认证方式。已有外部登录没有提供可信来源时返回 null，不代表通过了 password 认证。

静态调用与注入 ISecurityManager 使用同一个安全实现；应用初始化完成后再调用，不在 Bean 构造器中调用。只选择一个登录模块，不叠加 JWT/Sa-Token。仅引入公共 security 时默认匿名，不提供登录能力。

<a id="ai-security-user-业务账号认证"></a>
### 业务账号认证

统一 SPI：

```java
public interface LoginAuthenticator<T extends LoginRequest> {
    String name();
    Class<T> requestType();
    IUserDetails authenticate(T request);
}
```

业务声明 Bean，框架启动收集并检查冲突。按**精确参数类**查找，不根据继承顺序/Bean 优先级猜测；同一 requestType 和同一 name 都不能重复。name 限 1～64 位字母、数字、点、下划线、冒号或短横线，并以字母或数字开头。启动时固定注册名称，运行中不要修改它。

密码认证示例（AccountService 是业务服务，不是框架类）：

```java
import com.yulinlin.security.auth.*;
import org.springframework.stereotype.Component;

@Component
public class PasswordAuthenticator implements LoginAuthenticator<PasswordLogin> {
    private final AccountService accounts;
    public PasswordAuthenticator(AccountService accounts) { this.accounts = accounts; }
    @Override public String name() { return "password"; }
    @Override public Class<PasswordLogin> requestType() { return PasswordLogin.class; }
    @Override public IUserDetails authenticate(PasswordLogin request) {
        // 按 username 查询，验证密码哈希、账号状态，再返回不含凭证的 DTO。
        return accounts.authenticate(request.username(), request.password());
    }
}
```

框架不内置用户表、明文密码比较或密码规则。认证拒绝时返回 null 或抛 LoginException，账号不存在与密码错误应使用相同提示；存储/网络故障正常抛出。无匹配认证器明确报错，不回退到 user-id。认证器不能递归调用 login，也不能只查到用户就跳过凭证验证。密码认证器和密钥认证器都需要业务提供，没有注册仍可启动并恢复有效的已有凭证。

<a id="ai-security-user-业务密钥认证"></a>
### 业务密钥认证

```java
@Component
public class PartnerAuthenticator implements LoginAuthenticator<ApiKeyLogin> {
    private final PartnerService partners;
    public PartnerAuthenticator(PartnerService partners) { this.partners = partners; }
    @Override public String name() { return "api-key"; }
    @Override public Class<ApiKeyLogin> requestType() { return ApiKeyLogin.class; }
    @Override public IUserDetails authenticate(ApiKeyLogin request) {
        return partners.authenticateApiKey(request.apiKey());
    }
}
```

PartnerService 是业务服务，负责验证密钥摘要、有效期、停用状态和绑定账号状态。框架拒绝空白及超过 8192 字符的密钥。密钥与 AES/JWT 签名密钥分开，使用高强度随机值、摘要存储、HTTPS、限流，不放 URL 或日志。浏览器写死共享密钥不构成可靠用户身份。参见 [OWASP REST 安全建议](https://cheatsheetseries.owasp.org/cheatsheets/REST_Security_Cheat_Sheet.html)。

**密钥登录是验证一次后换取 Token/会话，不是每次请求传 X-Api-Key。**停用密钥不自动撤销已经发出的凭证。JWT/Sa-Token 后续通过 UserStore.load(userId) 恢复权限，推荐绑定独立服务账号；不能只在认证时临时缩减权限，后续却加载更大的用户权限。需要每把密钥独立权限/即时撤销时，业务扩展 Token/会话恢复校验，不由 authType 自动实现。

HTTP 使用明确参数类，不允许客户端指定任意 Java 类型。两个接口共用统一入口：

```java
import com.yulinlin.security.annotation.*;
import com.yulinlin.security.auth.*;
import com.yulinlin.starter.domain.R;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@ApiLogin
public class AuthController {
    @ApiPublic
    @ApiLimit(count = 10, interval = "1m")
    @PostMapping("/password")
    public R<LoginResult> password(@RequestBody PasswordLogin request) {
        return R.ok(SecurityUtil.login(request), "登录成功");
    }
    @ApiPublic
    @ApiLimit(count = 10, interval = "1m")
    @PostMapping("/api-key")
    public R<LoginResult> apiKey(@RequestBody ApiKeyLogin request) {
        return R.ok(SecurityUtil.login(request), "登录成功");
    }
    @PostMapping("/me")
    public R<IUserDetails> me() { return R.ok(SecurityUtil.requireUser()); }
    @PostMapping("/logout")
    public R<Void> logout() {
        SecurityUtil.logout();
        return R.ok(null, "注销成功");
    }
}
```

示例使用项目 starter 的 R，业务将登录操作抛出的 LoginException 统一转为 HTTP 401；项目已有的访问控制、防跨站请求校验及报文加密规则仍需遵守。密钥接口 JSON 为 `{"apiKey":"业务密钥","deviceType":"server"}`，后续使用返回的 Token。公开登录接口兼容缺失或无效旧 Token，本次提交的登录凭证仍必须通过认证；详见[公开接口的可选登录](#ai-security-context-公开接口的可选登录)。

<a id="ai-security-user-根据用户-id-登录"></a>
### 根据用户 ID 登录

存在唯一/Primary UserStore 且业务没有注册 UserIdLogin 认证器时，默认支持 ID 登录，authType 为 `user-id`，按 ID 加载用户并检查返回 ID 一致；UserStore 应拒绝禁用/删除用户。自定义 LoginAuthenticator<UserIdLogin> Bean 可替换该行为。

```java
// verifiedUserId 必须来自服务端已经验证的授权结果，不能直接来自客户端参数。
String verifiedUserId = externalLogin.verifyCallback(callback);
LoginResult result = SecurityUtil.login(new UserIdLogin(verifiedUserId, "web"));
```

**用户 ID 不是身份凭证**。默认实现只检查用户可用性，不负责外部回调验签、验证码或管理员代登录权限。禁止公开 `/login/user-id` 接口直接接收任意用户 ID；不要把 UserIdLogin 加入公开 JSON 多态类型白名单。需要对外短信/第三方登录时，定义对应 LoginRequest，在自己的认证器内完成验证，才能准确记录 sms/oauth 等 authType，而非笼统的 user-id。

<a id="ai-security-user-自定义认证方式"></a>
### 自定义认证方式

```java
public record SmsLogin(String phone, String code, String deviceType) implements LoginRequest {
    public SmsLogin { if (deviceType == null) deviceType = "default"; }
    // 登录防爆破按手机号统计失败次数
    @Override public String principal() { return phone; }
    @Override public String toString() { return "SmsLogin[凭证已隐藏]"; }
}

@Component
public class SmsAuthenticator implements LoginAuthenticator<SmsLogin> {
    private final AccountService accounts;
    public SmsAuthenticator(AccountService accounts) { this.accounts = accounts; }
    @Override public String name() { return "sms"; }
    @Override public Class<SmsLogin> requestType() { return SmsLogin.class; }
    @Override public IUserDetails authenticate(SmsLogin request) {
        // 业务还应校验验证码有效期、使用次数、账号状态和防重放。
        return accounts.authenticateSms(request.phone(), request.code());
    }
}

// 在已经配置对应认证器的业务中调用
SecurityUtil.login(new SmsLogin(phone, code, "web"));
String type = SecurityContext.getAuthType(); // sms
```

所有登录方式（服务端可信的 UserIdLogin 除外）都会经过[登录防爆破](#ai-security-login-guard)，失败过多会临时锁定。不新增枚举值、不修改管理器分支。不同密码认证体系可定义不同参数类和 name；同一 ApiKeyLogin 类型不能通过注册多个 Bean 随机选择。需要区分认证器内部的多个密钥账户，用用户 ID/业务元数据表达，name 表示认证方式，不是每把密钥的 ID。

内置参数类 toString 隐藏凭证，但显式 JSON 序列化仍包含请求字段；自定义参数也应隐藏敏感信息，不记录完整登录请求/响应，不把 LoginRequest 放入会话或用户 DTO。

<a id="ai-security-user-一个业务组件实现两个接口"></a>
### 一个业务组件实现两个接口

可以让业务类同时实现 `LoginAuthenticator<PasswordLogin>` 和 `UserStore`，分别实现 name、requestType、authenticate(PasswordLogin)、load(userId)。

认证时根据凭证验证用户，后续请求按稳定 userId 恢复，不把用户名当 ID。一个类不能同时实现同一个泛型接口的两个不同类型实例；多种登录方式分别提供认证器 Bean，可以复用同一个 AccountService。

<a id="ai-security-user-常用组件扩展入口"></a>
### 常用组件扩展入口

| 能力 | 扩展点 | 接入方式 |
| --- | --- | --- |
| 安全用户模型 | IUserDetails | 不含凭证的业务 DTO |
| 任意认证方式 | LoginAuthenticator<T> + LoginRequest | 提供 Bean，精确类型分发，name 作为 authType |
| 用户资料与权限 | UserStore | 按稳定用户 ID 加载；可缓存但业务负责失效 |
| JWT 生成/验签 | JwtTokenCodec | generate(user, deviceType, authType) 与 parse 成对替换 |
| Token 读取 | LoginInterceptor | Bean 自动替换并注册，默认生命周期清理仍在 |
| 整体安全实现 | ISecurityManager | 实现 login(LoginRequest)、恢复、注销等；可适配外部上下文 |
| 会话查询与踢人 | LoginSessionManager | 自定义 Bean 替换所选模块的默认管理器；操作真实会话 |

登录公共协议位于 com.yulinlin.security.auth，JwtTokenCodec 位于 com.yulinlin.security.jwt，LoginInterceptor 位于 com.yulinlin.security.web。认证名称来自验证流程，不因 HTTP URL、类名或 Bean 名变化而变化。authType 不代替角色权限，也不自动实现多因素认证。

<a id="ai-security-user-加载用户信息"></a>
### 加载用户信息

```java
@Bean
public UserStore userStore(AccountService accounts) {
    return userId -> accounts.loadSecurityUser(userId);
}
```

UserStore.load 不验证密码、不签发 Token，不递归读取 SecurityContext。不存在/禁用用户返回 null 或抛 LoginException；基础设施错误正常抛出，不能返回默认用户，返回 ID 必须与查询 ID 相同。

JWT/Sa-Token 认证器返回的安全用户直接用于当前登录，下一次请求才按 ID 重新加载；请求内复用快照。业务缓存需要自行处理角色/状态变更，refresh 不会替业务清理缓存。

<a id="ai-security-user-会话管理与数量限制"></a>
### 会话管理与数量限制

Sa-Token 默认开启统一会话管理，数量默认不限；JWT 默认不参与，只有显式配置 `enabled: true` 才因不支持而启动报错。仅使用公共 security/匿名实现时默认不参与。

```yaml
yulinlin:
  security:
    session:
      enabled: true                 # Sa-Token 可省略；false 显式关闭。JWT 不要设为 true
      max-sessions: 3                # 默认 -1 不限；只能为 -1 或正整数
      query:
        default-page-size: 20
        max-page-size: 100
```

`max-sessions` 限制每个用户所有设备类型的有效登录会话总数，不是物理设备去重数。同一设备创建两个独立会话按两个计数。超限时允许新登录并淘汰已有会话，淘汰顺序遵循原生机制；不提供拒绝新登录、按设备类型分别限额或跨节点严格原子上限配置。

数量上限在登录链路中执行，不能只在查询时统计。默认开启管理不意味着限制登录次数，未配置 `max-sessions` 时为 `-1`。启用后使用统一配置，不重复设置原生等价限制；显式关闭后不注册默认管理器、不适配统一上限，但不停止原生 Session、Redis 或业务已有的原生限制：

```yaml
yulinlin:
  security:
    session:
      enabled: false
```

```java
import com.yulinlin.security.session.*;

LoginSessionManager sessions = SecurityUtil.sessions(); // 也可直接注入
SessionPage mine = sessions.listSessions(SessionQuery.user(userId));
SessionPage first = sessions.listSessions(new SessionQuery(null, null, null, 20));
// userId=null 查询全局；需要 GLOBAL_QUERY 能力。后续用 first.nextCursor() 继续分页。
long count = sessions.countSessions(userId);
sessions.getSession(userId, sessionId); // Optional<LoginSessionView>
sessions.kickoutSession(userId, sessionId, "管理员操作");
sessions.kickoutAll(userId, "密码已重置");
// 需要 DEVICE_TYPE 能力，当前默认 Sa-Token 支持：
sessions.kickoutByDeviceType(userId, "web", "退出网页端");
```

这些方法不自动做管理员授权或生成 HTTP 接口。业务必须先验证操作权限；对本人操作，userId 应来自已验证身份，而不是信任前端输入。reason 是业务操作原因参数，默认原生适配不持久化审计记录，调用方负责审计。

返回模型：

- `LoginSessionView`：sessionId、userId、username、deviceType、deviceId、createdAt、lastAccessAt、expiresAt、current。只有 sessionId/userId 必需，其余未知值为 null，不补造设备信息或时间。
- `sessionId` 是原生高熵会话凭证的带模块前缀单向摘要，仅作管理标识，不能用于鉴权；不返回 Token 或原始 Cookie。相同原生会话跨节点得到同一标识，原生会话 ID 轮换后管理标识也随之变化。
- `SessionQuery`：userId、deviceType、cursor、pageSize。未指定分页大小使用默认值；超出上限或不支持的过滤条件会报错。
- `SessionPage`：items、nextCursor、hasMore、可空 total。分页是实时视图，不保证跨页快照；游标只能用于同一实现、同一过滤条件。某页可为空但仍有后续游标。
- `capabilities()` 返回 `GLOBAL_QUERY`、`DEVICE_TYPE` 等实际支持能力；不能从“接了 Redis”推断一定支持全局枚举。

已失效会话不计数，踢人操作幂等；存储故障会抛异常，不当作空列表或撤销成功。踢人针对既有会话，不是账号封禁，不中断已经执行中的请求，也不能撤销与该会话无关的 Bearer/Basic/Remember-Me 等凭证。

<a id="ai-security-user-自定义与分布式"></a>
#### 自定义与分布式

注册一个 `LoginSessionManager` Bean，默认管理器自动退让，不能用 `@Primary` 在多个会话管理器间选择。关闭统一功能不会删除业务自行声明的 Bean，但 `SecurityUtil.sessions()` 不提供关闭状态的管理入口。

自定义 `ISecurityManager` 默认不自动启用管理，可覆盖 `sessionManagementEnabledByDefault()` 返回 true，或显式配置 `enabled: true`；仍须提供真实的 LoginSessionManager。显式 false 优先于实现默认值。`SessionManagementProperties.getEnabled()` 为 null 表示未配置，按当前安全实现的默认值解析，不等同于 false。仅在 JWT 项目额外提供管理器 Bean，不会使默认 JWT 自动参与会话管理。

只替换查询和管理逻辑时，保留所选模块的原生登录策略与数量限制。若连会话存储、签发和有效性规则一起更换，必须同时适配登录、鉴权、注销；完全自定义时可只依赖 security，实现 `ISecurityManager` 和 `LoginSessionManager`，注入 `SessionManagementProperties` 执行统一限制。不能仅写一个 Redis 会话列表，而让鉴权继续只认本机内存。

分布式节点应共享权威会话存储，并使用一致的用户映射、命名空间、序列化及策略。A 登录后 B 可查，B 撤销后 A/C 的后续校验应失败；存储故障不能降级到本机或放行。第一版复用原生并发控制，不承诺跨节点同时登录时绝不瞬间超限，需要严格上限的业务由自定义实现处理原子性。

不新增统一 Redis 配置或存储/锁 SPI。Sa-Token 使用官方存储插件；自定义实现自行选择存储，详见各模块接入文档。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-login-guard"></a>
<!-- source: doc/security/login-guard.md -->
<a id="ai-security-login-guard-登录防爆破"></a>
## 登录防爆破

[文档首页](README.md) / [接口安全](security/README.md)

统一登录入口自动统计失败次数，达到上限后暂时锁定，挡住猜密码、撞库和验证码爆破。默认开启，无需改动业务认证器。

<a id="ai-security-login-guard-本页导航"></a>
### 本页导航

- [默认规则](#ai-security-login-guard-默认规则)
- [配置](#ai-security-login-guard-配置)
- [锁定后的响应](#ai-security-login-guard-锁定后的响应)
- [自定义登录方式](#ai-security-login-guard-自定义登录方式)
- [多实例与自定义存储](#ai-security-login-guard-多实例与自定义存储)

<a id="ai-security-login-guard-默认规则"></a>
### 默认规则

所有通过 `SecurityUtil.login(...)` 或 `ISecurityManager.login(...)` 的登录都会经过检查，包括 `PasswordLogin`、`ApiKeyLogin` 和自定义 `LoginRequest`。服务端可信的 `UserIdLogin` 不受限制。

在时间窗（默认 15 分钟）内分三个维度统计失败次数，任一维度达到上限就锁定该维度 15 分钟：

| 维度 | 默认上限 | 挡住什么 |
| --- | --- | --- |
| 账号 + IP | 5 次 | 针对单个账号猜密码 |
| IP | 20 次 | 一个 IP 轮换账号撞库、枚举用户名；IPv6 按 /64 合并 |
| 账号（不区分 IP） | 0，不启用 | 多个 IP 分布式猜同一个账号 |

- **什么算失败**：认证器抛出 `LoginException` 或返回 `null`。数据库、网络等其他异常不计入，避免故障时误锁用户。用户名不存在和密码错误一样计数，不会泄露账号是否存在。
- **锁定期间**：直接拒绝，不调用认证器，正确的密码也无法登录。
- **登录成功**：清除该账号的失败次数；IP 维度不清除，攻击者不能用自己的账号重置计数。
- **账号名**：去掉首尾空白并忽略大小写，换个大小写不能绕过。
- **并发请求**：正在进行的尝试也占用额度，同时发出大量请求不能突破上限，超出部分提示“登录尝试过于频繁，请稍后再试”。
- **客户端 IP**：与限流、黑名单使用同一个 `IpResolver`，部署在 Nginx 或网关之后时需要先配置 `trusted-proxies`，见[自定义 IP 获取](#ai-security-rate-limit-自定义-ip-获取)；否则所有请求都来自代理 IP，IP 维度会很快把所有人锁住。不在 Web 请求线程内的登录没有 IP，只按账号计数。

“账号”维度默认关闭，因为任何人只要知道用户名，就能故意输错把对方锁住。确实需要时建议同时在业务里加验证码，例如失败几次后要求图形验证码。

锁定发生时输出一条 WARN 日志，包含账号和 IP，方便排查和接入告警。

<a id="ai-security-login-guard-配置"></a>
### 配置

```yaml
yulinlin:
  security:
    login-guard:
      enabled: true                    # false 关闭
      window: 15m                      # 统计时间窗，从该维度第一次失败开始计算
      lock-duration: 15m               # 锁定时长
      max-failures-per-account-ip: 5   # 0 表示不启用该维度
      max-failures-per-ip: 20
      max-failures-per-account: 0
      maximum-size: 100000             # 本机最多保留的计数器数量
```

公司出口、学校等大量用户共用一个 IP 时，可以适当调大 `max-failures-per-ip`。

<a id="ai-security-login-guard-锁定后的响应"></a>
### 锁定后的响应

锁定时抛出 `LoginLockedException`，它继承 `LoginException`，原有的登录异常处理仍然有效。建议单独处理，返回 429 和 `Retry-After`：

```java
@ExceptionHandler(LoginLockedException.class)
public ResponseEntity<R<Void>> loginLocked(LoginLockedException error) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, Long.toString(error.getRetryAfterSeconds()))
            .body(R.fail(429, error.getMessage()));
}
```

`getMessage()` 形如“登录失败次数过多，请 15 分钟后再试”，`getRetryAfter()` 返回剩余时间。Admin 案例的 `RbacExceptionHandler` 已按此处理。

<a id="ai-security-login-guard-自定义登录方式"></a>
### 自定义登录方式

框架通过 `LoginRequest.principal()` 知道被尝试的账号。`PasswordLogin` 返回用户名；自定义参数默认返回 `null`，只按 IP 计数。短信、邮箱验证码登录应返回手机号或邮箱，验证码只有 4～6 位，最需要按账号限制：

```java
public record SmsLogin(String phone, String code, String deviceType) implements LoginRequest {
    public SmsLogin { if (deviceType == null) deviceType = "default"; }
    @Override public String principal() { return phone; }
    @Override public String toString() { return "SmsLogin[凭证已隐藏]"; }
}
```

不同认证方式的账号分开计数，密码登录失败不会锁住同一用户的短信登录。`principal()` 只用于计数，不能返回密码、验证码等凭证。

<a id="ai-security-login-guard-多实例与自定义存储"></a>
### 多实例与自定义存储

默认实现 `LocalLoginAttemptGuard` 只在当前实例内存中计数，多实例部署时实际额度是实例数倍，重启后清零。需要严格共享计数时，提供一个 `LoginAttemptGuard` Bean 替换默认实现，例如基于 Redis：

```java
@Component
public class RedisLoginAttemptGuard implements LoginAttemptGuard {
    @Override
    public void beforeAttempt(LoginAttempt attempt) {
        // attempt.authType()、principal()、clientIp()；已锁定时抛 new LoginLockedException(剩余时间)
    }

    @Override
    public void afterAttempt(LoginAttempt attempt, Outcome outcome) {
        // SUCCEEDED 清除账号计数；REJECTED 累加失败次数；ERROR 不计数
    }
}
```

`beforeAttempt` 正常返回后，框架保证对同一次尝试恰好调用一次 `afterAttempt`；抛出异常时不会调用认证器，也不会再回调。`LoginAttempt` 不包含密码等凭证，`clientIp()` 是完整 IP。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-jwt"></a>
<!-- source: doc/security/jwt.md -->
<a id="ai-security-jwt-无状态-jwt-登录"></a>
## 无状态 JWT 登录

[文档首页](README.md) / [接口安全](security/README.md)

最小接入和请求身份恢复；注销不会撤销已发出的 JWT。

前置阅读：[安全模块选型](#ai-security-modules)、[用户模型与 UserStore](#ai-security-user)。请求恢复与清理见[登录上下文](#ai-security-context)，自定义接入见[扩展专题](#ai-security-extension)。

<a id="ai-security-jwt-本页导航"></a>
### 本页导航

- [JWT 最小接入](#ai-security-jwt-jwt-最小接入)

<a id="ai-security-jwt-jwt-最小接入"></a>
### JWT 最小接入

引入 `com.yulinlin:security-jwt:3.0`，注册 [UserStore 与 LoginAuthenticator](#ai-security-user)。统一调用 `SecurityUtil.login(new PasswordLogin(username, password, "web"))` 或 `login(new ApiKeyLogin(apiKey, "server"))`，分别由对应参数类型的业务认证器验证凭证。业务已完成外部身份验证时，也可调用 `login(new UserIdLogin(userId, "web"))`，默认通过 UserStore 检查用户可用性；不能向客户端开放任意 ID 登录。自定义登录方式同样注册 LoginAuthenticator，无需修改 JWT 模块。再配置：

```yaml
yulinlin:
  security:
    auth:
      token-header: Authorization # 默认值；也可改为 token 或 X-Token
      token-prefix: Bearer         # 直接传原始 Token 时设为 ""
    jwt:
      secret: ${YULINLIN_JWT_SECRET} # 至少 32 字节随机密钥的 Base64，不是 AES 设备密钥
      issuer: yulinlin
      ttl: 2h
```

以上请求约定为 `Authorization: Bearer <token>`。仅更换请求头或去掉 Bearer 前缀时，调整 `auth` 配置即可，不需要自定义拦截器；修改后重启生效。完整规则见[配置 Token 请求头](#ai-security-context-配置-token-请求头)。

默认使用 HS256 签名，Token 包含用户 ID、设备类型、认证来源、唯一凭证标识和有效期，不保存密码或完整用户资料。authType 取成功认证器的 name，不接收客户端自报值。请求必须通过签名、签发者、时间及用户可用性校验。`ttl` 默认 2h，允许 1s～365d。JWT 是签名而非加密，不要加入密码等秘密资料。

登录响应包含 authType，后续使用 `SecurityContext.getAuthType()` 或 `SecurityUtil.getAuthType()` 读取。缺少 deviceType/authType 的旧 Token 不再兼容，需要重新登录；不根据当前请求猜测或补齐认证方式。

本模块提供**纯无状态 JWT**，没有服务端登录记录、Token 黑名单或按用户撤销能力。注销后客户端应删除 Token，但已发出的 Token 仍可能有效。保持签名密钥和校验配置稳定即可在应用重启后使用未过期 JWT，前提是 `UserStore` 仍允许该用户访问。

JWT 默认不参与统一会话管理，不需要额外配置 `yulinlin.security.session.enabled=false`。显式 false 也允许；显式 true 会在启动时提示不支持，不会因为 Sa-Token 默认开启而要求 JWT 注册会话管理器。

本模块保留 `JwtProperties`、`JwtTokenCodec`、`LoginAuthenticator` 和 `UserStore` 扩展点；自定义 Codec 时不强制提供默认 Codec 的 secret。不同实现的配置归属与冲突规则见[原生配置与统一策略](#ai-security-native-config)，不要把有状态数量上限当作 JWT 撤销能力。

业务 API Key 与 JWT 签名 secret 是不同凭证。密钥登录只在签发时验证 API Key，JWT 不保存原密钥或独立密钥权限；停用/轮换 API Key 不会自动撤销已签发 JWT。后续权限以 UserStore 为准，建议密钥绑定独立服务账号，不能只在认证时临时缩减同一用户的权限。

需要注销立即失效或管理在线登录状态时，选择[有状态登录](#ai-security-sa-token)或[自定义安全实现](#ai-security-extension)，不要把纯 JWT 的注销当成服务端撤销。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-token-codec"></a>
<!-- source: doc/security/token-codec.md -->
<a id="ai-security-token-codec-自定义-token-生成与解析"></a>
## 自定义 Token 生成与解析

[文档首页](README.md) / [接口安全](security/README.md)

替换 JwtTokenCodec，统一生成与解析协议。

前置阅读：[安全模块选型](#ai-security-modules)、[用户模型与 UserStore](#ai-security-user)。请求恢复与清理见[登录上下文](#ai-security-context)，自定义接入见[扩展专题](#ai-security-extension)。

<a id="ai-security-token-codec-本页导航"></a>
### 本页导航

- [自定义 Token 生成与解析](#ai-security-token-codec-自定义-token-生成与解析-1)

<a id="ai-security-token-codec-自定义-token-生成与解析-1"></a>
### 自定义 Token 生成与解析

```java
package com.example.security;

import com.yulinlin.security.auth.IUserDetails;
import com.yulinlin.security.jwt.JwtTokenCodec;
import com.yulinlin.security.jwt.TokenInfo;

// 在业务配置中将此实现注册成唯一 JwtTokenCodec Bean。
public class BusinessTokenCodec implements JwtTokenCodec {
    private final BusinessTokenService tokens;

    public BusinessTokenCodec(BusinessTokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public String generate(IUserDetails user, String deviceType, String authType) {
        return tokens.issue(user.getUserId(), deviceType, authType);
    }

    @Override
    public TokenInfo parse(String token) {
        return tokens.verifyAndParse(token);
    }
}
```

`BusinessTokenService` 是示意的业务实现，不是框架类；请委托成熟 JWT 库做签发和验签，不要只 Base64 解码。注册方式：`@Bean JwtTokenCodec jwtTokenCodec(BusinessTokenService tokens) { return new BusinessTokenCodec(tokens); }`。

解析结果定义为：

```java
public record TokenInfo(
    String userId,
    String deviceType,
    String authType,
    String tokenId,
    Instant issuedAt,
    Instant expiresAt
) {}
```

- 每次新登录生成唯一 tokenId；解析结果必须与生成时的 userId、deviceType 和 authType 一致，不能更换身份或认证来源。authType 来自成功认证的 LoginAuthenticator.name()，必须受签名保护。唯一标识不代表框架会保存登录记录或提供撤销功能。
- parse 必须完成验签等真实性校验；无效 Token 返回 null 或抛 `LoginException`。外部依赖故障应正常抛出，不能绕过验证。
- 签发时间不能在未来，过期时间必须晚于签发时间且未过期。自定义 Codec 以返回的 expiresAt 决定会话到期，不自动再套一层配置 ttl。
- 不兼容旧 Token：deviceType、authType 必须存在且有效；缺少时拒绝，不默认补成 password 或 user-id。authType 为 1～64 位字母、数字、点、下划线、冒号或短横线，且以字母或数字开头。
- 提供自定义 Codec 后，无需默认 Codec 的 secret/issuer；签名策略由自定义实现负责。它不负责存储、注销、加载用户或设置线程上下文。

如果只想手动生成/解析，可注入 `JwtTokenCodec` 调用上述方法；它不设置请求上下文，也不验证账号密码或业务密钥，只能由可信服务端代码使用，不应封装成接收任意 userId 的公开登录接口。正常登录调用 `SecurityUtil.login(LoginRequest)`，通过对应认证器验证后获得登录结果和当前身份。业务已完成外部验证时可使用 `UserIdLogin`，见[可信 ID 登录](#ai-security-user-根据用户-id-登录)。手动签发的 JWT 满足相同验签、时间、认证信息和用户检查时也可被接受，不需要服务端登记。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-extension"></a>
<!-- source: doc/security/extension.md -->
<a id="ai-security-extension-自定义安全实现与拦截器"></a>
## 自定义安全实现与拦截器

[文档首页](README.md) / [接口安全](security/README.md)

按需要替换公开接口，不需要了解默认实现的内部类或第三方调用链。

<a id="ai-security-extension-本页导航"></a>
### 本页导航

- [选择扩展点](#ai-security-extension-选择扩展点)
- [自定义有状态登录](#ai-security-extension-自定义有状态登录)
- [自定义登录拦截器](#ai-security-extension-自定义登录拦截器)
- [接入外部安全框架](#ai-security-extension-接入外部安全框架)

<a id="ai-security-extension-选择扩展点"></a>
### 选择扩展点

| 需求 | 公开扩展点 | 注册方式 |
| --- | --- | --- |
| 账号密码、业务密钥或其他认证方式 | LoginRequest + LoginAuthenticator<T> | 为每种请求类型提供认证器 Bean，name 记录为 authType |
| 加载用户资料、角色与权限 | UserStore | 提供按 userId 加载安全用户的 Bean |
| 替换 JWT 生成和解析 | JwtTokenCodec | 提供一个 Bean，生成和解析成对替换 |
| 替换接口请求解密和响应加密 | CryptoCodec | 提供一个 Bean，无需框架 AES 密钥，见[接口加解密扩展](#ai-security-crypto-codec) |
| 仅修改默认 Token 请求头或前缀 | `yulinlin.security.auth.token-header` / `token-prefix` | 配置即可，不需要提供拦截器 Bean；见[请求头配置](#ai-security-context-配置-token-请求头) |
| 自定义凭证读取与请求身份恢复 | LoginInterceptor | 提供一个 Bean，自动替换并注册 |
| 完整自定义登录或接入已有认证体系 | ISecurityManager | 提供一个 Bean，按需要配套 LoginInterceptor |

认证示例见[用户模型](#ai-security-user)，Token 协议见[自定义 Token](#ai-security-token-codec)。只需要修改一项能力时，不必替换整个安全管理器。

<a id="ai-security-extension-自定义有状态登录"></a>
### 自定义有状态登录

需要注销后立即失效等服务端登录状态时，可以选择 [security-sa-token](#ai-security-sa-token)，或实现自己的 ISecurityManager。security-jwt 是无状态实现，不能通过增加缓存配置自动变成有状态登录。

自定义有状态实现需要明确以下约定：

- 登录成功前保存可靠的登录记录，明确每个 Token 与登录记录的对应关系。
- 请求时验证凭证、有效期、登录记录和用户状态；存储故障不能当作验证成功。
- 注销时撤销对应登录记录，并清理当前请求身份。按用户撤销、重置密码失效等能力由业务自行定义。
- 多实例使用共享状态；需要跨重启恢复时还要配置持久化。丢失登录记录不能自动降级为无状态放行。
- 明确请求身份恢复和清理的责任，避免上一次请求的身份影响下一次请求。

如果只改变签名算法、密钥来源或 Token 格式，替换 JwtTokenCodec 即可；它不负责登录记录或注销撤销。

<a id="ai-security-extension-自定义登录拦截器"></a>
### 自定义登录拦截器

仅修改请求头名称或前缀时，先使用[Token 请求头配置](#ai-security-context-配置-token-请求头)。需要兼容多个旧请求头、Cookie、参数或完整替换身份恢复行为时，再提供下面的拦截器。

业务提供 LoginInterceptor Bean，框架就使用它；没有自定义 Bean 时使用默认实现。无需手动重复注册。Bean 返回类型应声明为 LoginInterceptor 或其具体实现；通常只提供一个，存在多个时用 @Primary 明确选择。

自定义 Bean 需要复用请求头配置时，应注入容器中的 `SecurityAuthProperties`。不要自行 `new SecurityAuthProperties()`：普通对象不会自动绑定 YAML，只会使用默认值。继承默认 Token 拦截器时也必须传入配置对象，已移除内部新建默认配置的单参数构造。

下面示例用于 security-jwt，或完全使用 SecurityContext 管理请求身份的自定义安全实现：展示完整的凭证读取与验证流程，客户端通过 X-Token 发送原始凭证。该示例自行读取请求头，不使用 auth 配置；仅需 X-Token 时使用配置即可。

```java
import com.yulinlin.security.auth.*;
import com.yulinlin.security.web.LoginInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;

@Bean
public LoginInterceptor loginInterceptor(ISecurityManager manager) {
    return new LoginInterceptor() {
        @Override
        public boolean preHandle(HttpServletRequest request,
                                 HttpServletResponse response, Object handler) throws Exception {
            if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
            String token = request.getHeader("X-Token");
            if (token == null) return true; // 匿名请求，是否允许访问由权限声明决定
            if (token.isBlank() || token.length() > 8192
                    || token.chars().anyMatch(Character::isWhitespace)) {
                throw new LoginException("登录凭证无效");
            }
            LoginSession session = manager.resolveSession(token);
            if (session == null || session.expired() || !token.equals(session.token())) {
                throw new LoginException("登录已失效，请重新登录");
            }
            SecurityContext.set(session);
            return true;
        }
    };
}
```

这是替换整个请求身份恢复行为，不只是新增一个请求头。manager.resolveSession 必须完成真实凭证验证；此示例不能直接替换 Sa-Token 或其他同时维护外部身份的请求处理。它们应保留模块默认凭证约定，或通过完整自定义接入统一管理两侧身份。不要将客户端传入的 userId 直接写入上下文。

框架负责自动注册和清理 SecurityContext，包括拒绝请求、异常、请求完成及异步切换。自定义实现若还维护其他请求状态，必须自行清理；基础设施异常正常传播，不能伪装成验证成功。

MVC 静态资源由框架统一放行，不调用自定义 LoginInterceptor 的 preHandle、postHandle、afterCompletion 或异步切换回调，仍清理框架上下文。无需在自定义拦截器内重复判断静态资源；需要对所有请求记录日志等通用功能时，使用独立组件。静态资源按实际处理器识别，不按 URL 后缀绕过 Controller 鉴权。

公开接口也照常解析有效 Token，不要因为方法或类标记 `@ApiPublic` 就提前返回。`preHandle` 验证凭证失败时抛出 `LoginException`：框架只对最终允许匿名的入口按匿名继续，对受保护入口返回 401。类、接口、父类及方法的鉴权要求按同一套[权限规则](#ai-security-authorization)判断。

不要先 `sendError` 或输出错误 JSON 再抛异常。自定义拦截器直接返回 false、已提交响应、已设置错误状态、抛出其他异常时，框架不会替它改成匿名成功；数据库、缓存或网络故障不能包装成 `LoginException`。公开登录接口内部的账号密码认证失败仍正常报错，不在这项兼容范围内。

不需要启用开关，也不要重复注册同一个拦截器。只替换 Token 算法时，应使用 JwtTokenCodec，不必修改拦截器。

<a id="ai-security-extension-接入外部安全框架"></a>
### 接入外部安全框架

已有 Sa-Token 的项目可直接用 [security-sa-token](#ai-security-sa-token)。其他认证体系（包括项目自己的 Spring Security、OAuth2 / SSO 等）只需引入公共 security，提供 ISecurityManager；如果已有请求身份恢复机制，再提供 LoginInterceptor 对接已验证身份。框架不再内置 Spring Security 适配模块。不要同时引入多个登录模块。

业务侧继续使用 SecurityUtil、ISecurityManager 和 ApiLogin/ApiRole/ApiPerm，不依赖具体登录实现。需要实现的公开行为如下：

| 方法 | 接入约定 |
| --- | --- |
| login(LoginRequest) | 按对应认证方式验证凭证，返回 LoginResult；未支持的方式明确拒绝，不降级为 ID 登录 |
| resolveSession(token) | 使用默认 Token 拦截器时必须实现：验证凭证并恢复 LoginSession，不依赖当前请求身份 |
| getUserDetails() | 返回当前已验证用户，匿名返回 null |
| getToken() / getAuthType() | 返回当前 Token 和可信认证来源；不适用或来源未知时为 null，不编造 |
| logout() | 按自身登录协议注销，并清理请求身份；无状态 JWT 不能宣称已撤销旧 Token |
| getUserDetails(userId) | 查询指定用户，不切换当前身份 |
| refresh() / refresh(userId) | 刷新用户资料，当前用户时更新当前请求身份；不切换用户，不隐式续期 |
| sessionManagementEnabledByDefault() | 自定义实现默认返回 false；需要默认启用时覆盖为 true，并提供 LoginSessionManager；显式 session.enabled 配置优先 |

注册形式如下，BusinessSecurityManager、BusinessIdentityService 均为业务自己实现的类，不是框架提供的类：

```java
@Bean
public ISecurityManager securityManager(BusinessIdentityService identities) {
    return new BusinessSecurityManager(identities);
}
```

使用框架上下文时，公开模型为：

```java
LoginSession session = new LoginSession(token, expiresAt, safeUser, authType);
SecurityContext.set(session);
LoginResult result = LoginResult.of(session);
```

以上代码只用于已经完成认证的实现内部，不能包装成接收任意 userId 的公开登录接口。safeUser 不得携带密码、API Key 等凭证。authType 来自成功认证器的 name；已有外部身份没有可信来源时可以为 null，不猜测为 password。JWT/Sa-Token 凭证要求有效的认证来源，不能随意省略。

resolveSession 验证失败可返回 null 或抛 LoginException；login 失败应抛异常，不返回 null 冒充成功。使用默认 Token 拦截器时，恢复结果中的 Token 必须与请求 Token 一致。

已有外部上下文时，可由管理器直接读取其当前已验证身份；若业务还要读取 SecurityContext，自定义 LoginInterceptor 应同步设置它。自定义请求状态由业务负责在成功、拒绝、异常及异步切换时清理。不要仅清理 SecurityContext 就宣称已退出外部登录。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-security-sa-token"></a>
<!-- source: doc/security/sa-token.md -->
<a id="ai-security-sa-token-有状态-sa-token-登录"></a>
## 有状态 Sa-Token 登录

[文档首页](README.md) / [接口安全](security/README.md)

使用统一登录 API；注销当前 Token 后，该 Token 不再有效。

<a id="ai-security-sa-token-本页导航"></a>
### 本页导航

- [最小接入](#ai-security-sa-token-最小接入)
- [登录与请求](#ai-security-sa-token-登录与请求)
- [当前用户与注销](#ai-security-sa-token-当前用户与注销)
- [会话管理和分布式](#ai-security-sa-token-会话管理和分布式)
- [使用边界](#ai-security-sa-token-使用边界)

<a id="ai-security-sa-token-最小接入"></a>
### 最小接入

引入 `com.yulinlin:security-sa-token:3.0`，不要同时引入其他登录模块。提供：

- `UserStore`：按用户 ID 加载安全用户、角色和权限。
- `LoginAuthenticator<T>`：验证对应登录参数；只提供业务实际需要的认证方式。

完整 Bean 和 Controller 示例见[用户模型与安全管理器](#ai-security-user)。验证码、账号状态、密码及业务密钥规则由业务认证器校验。

<a id="ai-security-sa-token-登录与请求"></a>
### 登录与请求

```java
import com.yulinlin.security.auth.*;

LoginResult result = SecurityUtil.login(
        new PasswordLogin(username, password, "web"));

String token = result.token();
String authType = result.authType();
IUserDetails user = result.user();
```

其他登录方式使用相同入口，按场景选择，不需要连续调用：

```java
SecurityUtil.login(new ApiKeyLogin(apiKey, "server"));

// 仅供服务端已经完成可信身份验证的业务使用
SecurityUtil.login(new UserIdLogin(verifiedUserId, "web"));
```

登录接口返回 `R<LoginResult>`，客户端保存 Token；统一登录入口不会额外替客户端写登录 Cookie。

采用 Bearer 调用时，后续请求只携带这一份凭证：

```http
POST /video/list
Authorization: Bearer <token>
Content-Type: application/json

{}
```

已有项目使用其他凭证头或 Cookie 时应统一客户端约定，不要同时携带多份身份凭证。普通接入保留模块默认处理即可；需要完全自定义请求认证时，按[公开扩展协议](#ai-security-extension-接入外部安全框架)完整接入，不能直接套用仅设置框架上下文的 JWT 拦截器示例。

原生凭证读取规则优先；未携带原生凭证时，兼容 `yulinlin.security.auth` 指定的备用请求头，默认 `Authorization: Bearer <token>`。原生凭证存在但无效时不尝试备用身份，公开接口按匿名处理、受保护接口拒绝访问。修改原生头名称仍使用 `sa-token.token-name`，见[配置案例](#ai-security-native-config-sa-token-请求头登录案例)。

每次统一登录返回独立 Token，authType 取成功认证器的 name。旧凭证缺少必要认证信息时需要重新登录；不要假设绕过统一入口产生的凭证可以直接接入。

<a id="ai-security-sa-token-当前用户与注销"></a>
### 当前用户与注销

```java
IUserDetails user = SecurityUtil.requireUser();
String userId = SecurityUtil.getUserId();
String authType = SecurityUtil.getAuthType();

boolean permitted = SecurityUtil.hasPermission("video:edit");
SecurityUtil.refresh(); // 刷新用户资料，不切换账号

SecurityUtil.logout();  // 注销当前 Token
```

也可通过 `SecurityContext` 读取当前身份，使用 `@ApiLogin`、`@ApiRole`、`@ApiPerm` 声明权限。不要把第三方登录 API 混入普通业务代码。

客户端在注销成功后删除本地 Token。请求结束自动清理当前上下文，但不会注销登录；`SecurityContext.clear()` 也不等于注销。

<a id="ai-security-sa-token-会话管理和分布式"></a>
### 会话管理和分布式

默认提供 `SaTokenLoginSessionManager`，无需配置 `yulinlin.security.session.enabled=true`；数量上限默认 `-1`，不限登录会话数。业务使用[统一查询、计数和踢人接口](#ai-security-user-会话管理与数量限制)，支持全局分页及按 deviceType 过滤、踢人。设置 `yulinlin.security.session.enabled=false` 可关闭统一管理与上限适配，保留原生登录。

管理操作直接读取原生 Account-Session 和 Terminal，过滤失效 Token，不创建第二套登录记录，也不会因为管理查询而续期。默认用户名不可得时返回 null。

统一 `max-sessions` 下发到原生 `max-login-count`，统一入口和正常原生登录共用限制；显式配置冲突的 `sa-token.max-login-count` 或关闭 `is-concurrent` 会报错。不要在单次原生登录参数或运行时重新覆盖统一策略。

原生 YAML 和 Java 扩展点继续保留，完整例子见[原生配置与统一策略](#ai-security-native-config-sa-token-请求头登录案例)。启动时还会检查最终 `SaTokenConfig` / `StpLogic`：自定义配置必须显式设置与统一上限相同的 `maxLoginCount`，不会把业务配置当作默认值覆盖。统一登录始终要求 `is-share=false`，显式共享配置会报错，不再静默覆盖；关闭会话管理不改变独立 Token 的登录契约。

分布式使用 Sa-Token 官方 `sa-token-redis-template` 等插件，版本与项目 Sa-Token 保持一致。配置原生 Redis 连接与命名空间即可，上层统一接口不变，不需要自定义管理器，也不需要本框架的新 Redis 模块。Boot 3 使用 `spring.data.redis.*`；当前 Sa-Token 1.46 的相关 Redis 插件要求 Redis 6.0+，具体以[官方插件说明](https://sa-token.com/up/integ-redis.html)为准。

<a id="ai-security-sa-token-使用边界"></a>
### 使用边界

- 默认登录记录保存在内存，应用重启后需要重新登录；重启恢复和多实例登录需要项目配置持久化、共享登录状态。
- 引入 ORM 的 cache-redis 模块，不等于登录状态已经持久化。
- `UserStore` 应拒绝不存在、禁用或不允许继续访问的用户。加载失败不能返回旧用户兜底。
- 修改密码、停用业务密钥不会自动注销已经建立的登录，不要把这类操作等同于注销全部设备。
- 会话管理默认开启、数量默认不限；可显式关闭，不会自动暴露管理员 HTTP 接口。
- 用户身份不自动传递到新线程，异步任务显式传入必要的业务信息。
- 复杂登录策略通过[公开扩展接口](#ai-security-extension)接入，普通业务继续调用同一套 API。

---

下一步：[登录上下文](#ai-security-context)、[权限注解](#ai-security-authorization)。

---

<a id="ai-security-context"></a>
<!-- source: doc/security/context.md -->
<a id="ai-security-context-登录上下文生命周期"></a>
## 登录上下文生命周期

[文档首页](README.md) / [接口安全](security/README.md)

业务只读取当前用户、Token 和认证来源；请求结束由框架清理上下文。

MCP 等已完成独立认证的服务端入口可通过 `SecurityContext.callAs(LoginSession, Callable)` 在同步回调内建立可信身份作用域；退出或抛异常后恢复此前上下文，不创建会话、不继承到子线程。它只供可信服务端适配使用，不能直接接受客户端提交的用户对象。作用域内只影响框架公开的 SecurityContext/SecurityUtil，不替换 Spring Security 原生 Authentication；原生方法安全仍按自身规则检查。参见 [MCP 接入](#ai-mcp-integration)。

<a id="ai-security-context-本页导航"></a>
### 本页导航

- [登录上下文与请求生命周期](#ai-security-context-登录上下文与请求生命周期)
- [配置 Token 请求头](#ai-security-context-配置-token-请求头)
- [公开接口的可选登录](#ai-security-context-公开接口的可选登录)
- [刷新与注销](#ai-security-context-刷新与注销)
- [异步与后台任务](#ai-security-context-异步与后台任务)

<a id="ai-security-context-登录上下文与请求生命周期"></a>
### 登录上下文与请求生命周期

```java
import com.yulinlin.security.auth.*;

LoginResult result = SecurityUtil.login(new PasswordLogin(username, password, "web"));
// HTTP 登录接口可返回 R<LoginResult>，包含 token、expiresAt、user、authType。

IUserDetails user = SecurityContext.requireUser();
String userId = SecurityContext.getUserId();
String token = SecurityContext.getToken();
String authType = SecurityContext.getAuthType();
boolean loggedIn = SecurityContext.isLogin();
```

也可全部使用 SecurityUtil，或者注入 ISecurityManager。未登录时 getUser/getUserDetails、getUserId、getToken、getAuthType 返回 null，requireUser 抛 LoginException。会话型登录可能没有可返回的 Token，判断登录状态使用 isLogin，而不是判断 token 是否为空。

JWT 客户端默认在后续请求携带 `Authorization: Bearer <token>`，请求头名称和前缀可以通过[配置](#ai-security-context-配置-token-请求头)修改。其他登录模块按对应专题的客户端约定携带凭证。

请求行为：

- 有有效凭证：恢复当前用户及可信 authType。
- 没有凭证：按匿名访问，由权限注解决定是否允许。
- 凭证格式错误、过期或无效：公开接口按匿名继续；要求登录、角色或权限的接口返回 401。
- 公开接口包括 `@ApiPublic` 最终生效的接口，以及没有鉴权要求的接口。类上公开但方法要求登录、角色或权限的，仍按受保护接口处理。
- 数据库、Redis 等故障正常抛出，不当作无效 Token 静默放行。
- 正常返回、异常、拒绝请求和异步请求切换时，自动清理本模块当前上下文。
- OPTIONS 不解析登录 Token。仅使用公共 security 的匿名模式不接管其他认证格式。
- MVC 托管的静态资源直接放行，不解析 Token；即使携带无效或过期 Token，也不会因此返回登录错误。请求开始、结束和异步切换仍清理框架上下文。

自定义拦截器和外部登录体系需要遵守同样的身份隔离要求，见[扩展接口](#ai-security-extension)。

静态资源按实际资源处理器识别，包括 MVC 资源映射和默认 Servlet 的静态资源转发，无需添加路径白名单。Controller 返回文件，或接口路径以 `.js`、`.html` 等结尾，仍按业务接口鉴权；不属于自动放行的静态资源。资源是否存在、缓存与响应状态由资源服务正常处理。本模块的放行不会覆盖网关或外部认证体系在请求到达 MVC 前的拦截规则。

<a id="ai-security-context-配置-token-请求头"></a>
### 配置 Token 请求头

只更换请求头名称或前缀，不需要编写拦截器。例如客户端直接发送 `token: <token>`：

```yaml
yulinlin:
  security:
    auth:
      token-header: token
      token-prefix: ""  # 必须写空字符串：直接传原始 Token，不带 Bearer
```

```http
token: 用户的Token
```

| 配置 | 默认值 | 含义 |
| --- | --- | --- |
| `yulinlin.security.auth.token-header` | `Authorization` | 请求头名称，也可设置为 `token`、`X-Token` 等 |
| `yulinlin.security.auth.token-prefix` | `Bearer` | 凭证前缀；设为 `""` 表示无前缀 |

保留默认值时发送 `Authorization: Bearer <token>`；配置 `token-header: X-Auth`、`token-prefix: Token` 时发送 `X-Auth: Token <token>`。前缀后面的空格由框架处理，配置值不要带空格。请求头名称和前缀按大小写不敏感匹配，Token 本身不改写大小写。

默认拦截器只读取选定请求头，不自动兼容其他请求头、同名 Cookie 或 URL 参数。没有该请求头视为未携带 Token；存在但为空、前缀不符、含内部空白或超长时视为无效凭证，继续遵循[公开接口可选登录规则](#ai-security-context-公开接口的可选登录)。请求头值最多 8192 个字符。

配置在应用初始化时读取，修改后重启生效，不提供运行时热更新。请求头名称不能为空，不能包含空白或冒号；非空前缀必须是一个合法、不含空白的标记，错误配置会在启动时提示。

适用范围：

- `security-jwt` 和使用默认 Token 拦截器的自定义安全管理器直接使用这组配置。
- `security-sa-token` 优先使用 `sa-token.*` 配置的凭证；没有原生凭证时才读取上述备用请求头。原生凭证无效时不尝试另一份身份。通常只维护原生约定，见[配置案例](#ai-security-native-config-sa-token-请求头登录案例)。
- 自定义 `LoginInterceptor` Bean 仍优先，由其决定如何读取凭证；代码中写死的请求头不会被 YAML 自动替换。只需要改请求头时，可移除自定义拦截器，使用默认实现与这组配置。

<a id="ai-security-context-公开接口的可选登录"></a>
### 公开接口的可选登录

例如视频列表既允许游客访问，也需要为已登录用户展示个性化结果：

```java
@ApiPublic
@PostMapping("/video/list")
public R<List<VideoVO>> list(@RequestBody VideoQuery query) {
    String userId = SecurityContext.getUserId(); // 游客为 null，有效 Token 对应当前用户。
    return R.newInstance(videoService.list(query, userId));
}
```

这是 Controller 方法片段，`VideoQuery`、`VideoVO` 和 `videoService` 由业务定义。

| 请求携带的凭证 | 公开接口的行为 |
| --- | --- |
| 没有 Token | 匿名执行，当前用户为 null |
| 有效 Token | 验证后恢复身份，可读取用户、Token 与 authType |
| 过期、格式错误或无效 Token | 清理本次身份，匿名执行；不会注销其他有效登录 |

公开接口应使用 `getUserId()` / `getUser()` 判断身份，调用 `requireUser()` 仍会主动拒绝匿名。若随后调用受保护的 Service 方法，该方法依然检查登录、角色和权限。

自定义 `LoginInterceptor` 不要在发现 `@ApiPublic` 时提前返回，否则有效 Token 也没有机会恢复身份。读取 Token 后照常验证，凭证无效抛 `LoginException`，由框架统一决定匿名继续还是返回 401，不要提前写入错误响应。项目自身的过滤器、外部认证体系或网关若提前拒绝请求，本模块不会覆盖其规则。

<a id="ai-security-context-刷新与注销"></a>
### 刷新与注销

```java
SecurityUtil.refresh();                 // 刷新当前用户资料
SecurityUtil.getUserDetails(otherId);   // 查询其他用户，不切换登录
SecurityUtil.logout();                  // 按选定登录模块执行注销
```

- JWT：logout 不撤销已签发 Token，客户端必须自行删除；refresh 不改变 Token 有效期。
- 有状态登录：logout 注销当前 Token；请求结束不等于注销。
- 已有认证体系：注销和刷新遵循其已接入的公开能力，没有可信 authType 时可返回 null。

`SecurityContext.clear()` 只清理当前上下文，不使 Token 或其他登录状态失效。有有效凭证的下一次请求仍可恢复身份。

用户资料或角色变化不会强制改写所有正在处理的请求，业务需要时应主动复核；自定义 UserStore 缓存的刷新和失效仍由业务负责。

<a id="ai-security-context-异步与后台任务"></a>
### 异步与后台任务

普通新线程、线程池任务不会自动继承当前登录身份。通常把所需的 userId 等业务参数显式传入，不在后台重新登录。

确实需要非 HTTP 登录的 JWT 场景：

```java
try {
    SecurityUtil.login(new PasswordLogin(serviceUsername, servicePassword, "job"));
    // 执行当前线程业务
} finally {
    SecurityContext.clear();
}
```

SecurityContext.set/clear 是供可信服务端扩展使用的公开方法，不能将客户端直接提交的用户对象设置为登录身份。不要记录完整 Token、密码、API Key 或登录响应。

---

下一步：[权限注解](#ai-security-authorization)、[自定义实现](#ai-security-extension)。

---

<a id="ai-security-authorization"></a>
<!-- source: doc/security/authorization.md -->
<a id="ai-security-authorization-登录角色与权限注解"></a>
## 登录、角色与权限注解

[文档首页](README.md) / [接口安全](security/README.md)

ApiLogin、ApiRole、ApiPerm、ApiPublic 和默认匿名行为。

<a id="ai-security-authorization-本页导航"></a>
### 本页导航

- [鉴权声明注解](#ai-security-authorization-鉴权声明注解)
- [默认匿名安全管理器](#ai-security-authorization-默认匿名安全管理器)

<a id="ai-security-authorization-鉴权声明注解"></a>
### 鉴权声明注解

`com.yulinlin.security.annotation` 提供以下四个公共注解，与 ApiCrypto、ApiLimit 命名统一。权限判断以 ISecurityManager 提供的当前用户、角色和权限为准；注解不负责登录、查询账号表或刷新用户资料。

| 注解 | 声明含义 | 参数 |
| --- | --- | --- |
| `@ApiLogin` | 调用方必须登录 | 无 |
| `@ApiRole("admin")` | 调用方必须登录并拥有指定角色 | 必填 `String[] value`；`any` 默认 false |
| `@ApiPerm("user:query")` | 调用方必须登录并拥有指定权限 | 必填 `String[] value`；`any` 默认 false |
| `@ApiPublic` | 允许匿名访问；有效 Token 仍恢复身份，无效 Token 按匿名处理 | 无 |

四个注解均可放在 Controller 或 Service 的类、接口和公共方法上。解析支持接口声明、实现类、父类、重写方法、泛型桥接和继承的 default 方法。角色和权限默认按大小写精确匹配，不解释通配符或 SpEL，也没有 admin 自动越权；`any=false` 表示全部满足，`any=true` 表示满足任意一个。

通过容器管理的 Bean 调用时生效，例如：

```java
import com.yulinlin.security.annotation.ApiLogin;
import com.yulinlin.security.annotation.ApiPerm;
import com.yulinlin.security.annotation.ApiPublic;
import com.yulinlin.security.annotation.ApiRole;

@ApiLogin
public class UserApi {
    @ApiPublic
    public void login() { }

    @ApiPerm("user:query")
    public void page() { }

    @ApiRole(value = {"admin", "operator"}, any = true)
    @ApiPerm({"user:query", "user:export"})
    public void export() { }
}
```

鉴权规则：

- ApiRole、ApiPerm 本身要求登录，不需要重复添加 ApiLogin。
- 类、父类、接口和方法上的要求叠加，都必须满足；方法上的同类注解不会覆盖类级要求。
- 方法 ApiPublic 可豁免类级 ApiLogin；不能绕过类级角色、权限要求，也不能与方法自身的鉴权要求共存。类上的 ApiPublic 不能与类级鉴权要求共存；但公开类中的方法可用 ApiLogin/ApiRole/ApiPerm 单独收紧访问。
- 空数组、空白编码、编码首尾空白或冲突声明会抛出明确的配置异常，不静默放行。
- 未登录返回 HTTP 401；登录后缺少角色或权限返回 HTTP 403。搭配 starter 时错误响应包装为 R；自定义异常处理器应保留对应状态，不把拒绝访问改成成功。
- 凭证校验明确失败使用 LoginException 或返回 null；公开入口按匿名继续，受保护入口返回 401。数据库、Redis 等其他异常原样传播，不伪装成未登录。ISecurityManager 的身份加载路径不要再次调用受鉴权保护的方法，否则明确报告递归配置错误；应直接使用 Repository、缓存等基础设施。
- ApiPublic 只影响鉴权，不关闭全局接口加解密、ApiLimit 或 IP 黑名单。公开登录接口也遵守加密配置，需要例外时使用 ApiCrypto(false) 或排除路径。

公开接口携带或不携带 Token 的完整示例见[可选登录](#ai-security-context-公开接口的可选登录)。

<a id="ai-security-authorization-默认匿名安全管理器"></a>
#### 默认匿名安全管理器

| 场景或方法 | 默认行为 |
| --- | --- |
| 只引入公共 security，未提供 ISecurityManager Bean | 默认匿名，正常启动 |
| `getUserDetails()`、`getUserDetails(userId)`、`refresh(userId)` | 返回 null，不查库、不生成身份 |
| `logout()` | 清理本模块当前线程上下文，不操作外部登录会话 |
| `login(LoginRequest)` | 默认抛 UnsupportedOperationException；匿名管理器不提供账号密码、密钥或 ID 登录 |
| 无鉴权注解或允许匿名的方法 | 不读取管理器，不影响加密和限流 |
| 默认匿名实现访问受保护方法 | 401，不会因为没有业务实现而放行 |
| 自定义 ISecurityManager Bean | 自动替换默认实现；项目只保留一个安全管理器 |

业务实现只需注册为普通 Bean，不需要额外的启用注解或配置。

使用边界：注解适用于经容器管理的 Bean 调用的 public、非 final 方法，不能用于 final 类。private/static 方法、手动 new 对象和同类 this 调用不在保护范围内，不能将它们当作安全入口；异步线程也不会自动继承当前请求身份。项目不能关闭方法拦截能力。

完整 Controller、Service 和权限声明案例见 [Admin RBAC](#ai-practice-rbac)。

---

下一步：返回[接口安全主题目录](security/README.md)按需选择相关专题。

---

<a id="ai-mcp-integration"></a>
<!-- source: doc/mcp/integration.md -->
<a id="ai-mcp-integration-mcp-快速接入"></a>
## MCP 快速接入

[文档首页](README.md) / [MCP](mcp/README.md)

业务项目引入 MCP、做一些配置，外部 AI 就能通过 MCP 调用这个应用。先选场景：

| 想让 AI 做什么 | 引入 | 读完本页后再读 |
| --- | --- | --- |
| 调用业务方法（查订单、改状态等） | `mcp` | [业务工具](#ai-mcp-tools) |
| 运维这台服务器：执行命令和 sh 脚本、看进程、看服务器信息 | `mcp` + `mcp-ops` | [AI 运维](#ai-mcp-ops) |
| 读取项目数据（JDBC / ES）、修改数据 | `mcp` + `mcp-data` | [数据工具](#ai-mcp-data) |
| 在服务端做大数据量、跨表跨库的分析 | `mcp` + `mcp-data` + `mcp-script` | [数据工具](#ai-mcp-data-dataanalyzemcp-script) |

三类能力可以同时引入。核心模块 `mcp` 本身不带任何工具，工具都来自你写的 `@McpTool` 或上面的可选模块。

无论哪个场景，都先按顺序完成以下 8 步。前 6 步是代码和配置，后 2 步是运行时操作。

<a id="ai-mcp-integration-前提"></a>
### 前提

- JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上）、框架 3.0。业务用哪个 3.5.x 都可以，不需要为了 MCP 改 Boot 版本；暂不支持 Boot 4。
- 应用已经选好登录模块（JWT 或 Sa-Token，或自定义 `ISecurityManager`），并提供了 `UserStore`。见[安全模块选型](#ai-security-modules)。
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
- [ ] 业务全局异常处理里映射了 `McpException` 和 `IllegalArgumentException`（见[响应与错误格式](#ai-mcp-tokens-响应与错误格式)）
- [ ] 每个工具内部都做了数据权限判断
- [ ] 只引入需要的可选模块；引入 `mcp-ops` 时只在需要的机器上打开命令开关，并按[安全建议](#ai-mcp-ops-安全建议)使用专门的系统账号和运维令牌
- [ ] 运行开关已打开，令牌已签发，客户端已配置

---

<a id="ai-mcp-tools"></a>
<!-- source: doc/mcp/tools.md -->
<a id="ai-mcp-tools-mcp-业务工具"></a>
## MCP 业务工具

[文档首页](README.md) / [MCP](mcp/README.md)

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

[文档首页](README.md) / [MCP](mcp/README.md)

外部 AI 客户端通过令牌调用 MCP。模块提供签发、修改、轮换、禁用、启用、撤销、删除，并支持工具范围、业务属性、IP 白名单和限流。认证方式可扩展，静态令牌只是默认实现。

<a id="ai-mcp-tokens-令牌格式与存储"></a>
### 令牌格式与存储

```
ylmcp_{keyId}_{secret}
       │       └─ 32 字节随机数（base64url，43 位），只保存 SHA-256
       └─ 12 位小写字母数字，明文保存，唯一索引
```

认证时先按 `keyId` 查找，再对 `secret` 计算 SHA-256，用常量时间比较。`keyId` 也用于界面展示，列表中显示为 `ylmcp_{keyId}_****`，令牌泄露时可以据此定位。明文只在签发和轮换的响应里出现一次。

默认表为 `yulinlin_mcp_token`，启动时由 ORM 自动建表，数据按 `application-id` 隔离。旧版保存在 `yulinlin_mcp_record` 中的凭证（`kind=credential`）不再读取，升级后需要重新签发。旧记录可以手动删除。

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

[文档首页](README.md) / [MCP](mcp/README.md)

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

数据源的声明方式见[多数据源与默认组](#ai-datasources-routing)。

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

[文档首页](README.md) / [MCP](mcp/README.md)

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

2. 准备数据源。**强烈建议给 AI 读的数据源使用只读账号**，这是唯一可靠的数据保护手段，模块的语句检查只是兜底。数据源配置见[多数据源](#ai-datasources-routing)。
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
- 写事务进行中读取其他 JDBC 组时，该组登记到同一个框架事务（[多数据源事务](#ai-relations-transactions-多数据源)）；ES 没有事务，直接查询。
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

ES 命令的完整写法见 [Elasticsearch 原生查询命令](#ai-datasources-elasticsearch-原生查询命令)。`command` 可以是 JSON 对象，也可以是 JSON 字符串。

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

[文档首页](README.md) / [MCP](mcp/README.md)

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
- 管理接口的报错（`McpException`、`IllegalArgumentException`）交给业务的全局异常处理，映射方法见[令牌管理](#ai-mcp-tokens-响应与错误格式)。`/mcp` 协议入口不受影响，它在自己的 Controller 里处理异常，始终返回协议要求的状态码（如 401 + `WWW-Authenticate: Bearer`）。
- Origin 被拒绝时会记录一条 WARN 日志，包含 `Origin`、`serverName`、`serverPort`、`scheme`，用来排查代理配置。日志不会记录 Authorization。

<a id="ai-mcp-configuration-服务说明instructions"></a>
#### 服务说明（instructions）

客户端连接时会先调用 `initialize`，返回里的 `instructions` 会被客户端放进模型上下文，是 AI 最先看到的一段说明，不需要 AI 知道任何额外接口。

- **不配置**：由三部分自动拼成：通用开头（应用名、可用工具数、参数以 `tools/list` 为准）、各工具模块按**当前令牌在 `tools/list` 里能看到的工具**补充的一段、通用结尾（写操作结果不确定时先查询确认）。核心模块不认识任何具体工具，只有引入了的模块、并且令牌能用它的工具时，才会出现对应段落。例如引入 `mcp-data` 且令牌能用 `data.*` 时，会说明先调 `data.sources` 再调 `data.schema`；能用 `data.execute` 时会说明先预演再执行；引入 `mcp-ops` 且令牌能用命令工具时，会说明用 `task_get` 跟进后台任务。业务的 `McpToolProvider` 也可以覆盖 `instructions(visibleTools)` 补充自己的段落，见[显式注册](#ai-mcp-tools-显式注册)。
- **配置了**：原样返回配置的内容，不再自动生成。适合写业务背景，例如：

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

如果新版 Python MCP SDK 自动模式在 `tools/list` 报缺少 `ttlMs` / `cacheScope`，说明服务端仍在运行修复前的模块；更新服务端依赖并重新构建、部署。临时使用客户端 `mode="legacy"` 可走旧协议。字段要求见[缓存规范](https://modelcontextprotocol.io/specification/2026-07-28/server/utilities/caching)。

旧版客户端继续使用 initialize；即使在旧式初始化中请求新版版本号，也会协商回已支持的旧版 `2025-11-25`，后续按协商版本请求。不会通过旧式初始化宣称新版协议。权限、令牌范围、审计和 HTTP 状态保护在两套协议中保持相同。

本次支持范围为现有 JSON 工具调用；不新增 MRTR、订阅流、OAuth、resources/prompts 或协议级 tasks。内置工具没有声明 `x-mcp-header` 参数镜像，暂不提供该自定义 Schema 功能。规范依据：[版本协商](https://modelcontextprotocol.io/specification/2026-07-28/basic/versioning)、[HTTP 传输](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http)、[服务发现](https://modelcontextprotocol.io/specification/2026-07-28/server/discover)。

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
| `mcp-script` | `data.analyze` | 引入即启用（需要 `mcp-data` 已启用） | [数据工具](#ai-mcp-data-dataanalyzemcp-script) |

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

[文档首页](README.md) / [MCP](mcp/README.md)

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

- **`McpTaskOutputResolver`**：参数是已经校验过的 32 位十六进制任务 ID，返回输出文件路径。可以用来兼容旧的输出目录。
- **`CommandExecutor`**：`start(command, directory)` 返回一个受任务服务跟踪的 `Process`。
- **`McpManagementGuard`**：覆盖时应当先调用 `McpHttpGuard.check(request)`，再校验自己的请求头。不能只校验固定请求头而忽略 Origin。

---

<a id="ai-tools-catalog"></a>
<!-- source: doc/tools/catalog.md -->
<a id="ai-tools-catalog-lang-定位与类型目录"></a>
## lang 定位与类型目录

[文档首页](README.md) / [常用工具](tools/README.md)

先查工具所在模块和公开类型，再阅读对应专题。

<a id="ai-tools-catalog-本页导航"></a>
### 本页导航

- [lang 模块定位](#ai-tools-catalog-lang-模块定位)
- [lang 公开类型目录](#ai-tools-catalog-lang-公开类型目录)
- [常见问题](#ai-tools-catalog-常见问题)

<a id="ai-tools-catalog-lang-模块定位"></a>
### lang 模块定位

只使用基础工具时可以直接引入：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>lang</artifactId>
    <version>3.0</version>
</dependency>
```

`lang` 不是零依赖 JAR：JSON API 使用 Jackson，注解、泛型扫描与 AOP 扩展使用 Spring/AspectJ。若项目已经引入完整框架，无需重复声明。

本页把 API 分为三类：

- 业务工具：`JsonUtil`、`ReflectionUtil`、`DateTime`、`Page`、`StringUtil` 等，可直接调用。
- 轻量基础设施：`ExpiryMap`、`SmartCache`、`ResourcePool`、事件和线程工具，调用方需要管理生命周期与并发边界。
- 框架扩展 SPI：AOP、JSON 格式器、代理和安全响应接口，只有扩展框架时才实现或直接调用。

<a id="ai-tools-catalog-lang-公开类型目录"></a>
### lang 公开类型目录

下面按包列出当前全部公开类型，便于外部 AI 判断准确入口。未列为首选的兼容类型也没有删除。

| 包 | 公开类型 | 定位 |
| --- | --- | --- |
| `lang.aop` | BaseAnnotationBeanPostProcessor、AnnotationAdvisor | Spring AOP 扩展 SPI |
| `lang.cache` | ExpiryMap、ResourcePool | JVM 轻量过期缓存、资源池 |
| `lang.enums` | IEnum | 枚举 label/value 契约 |
| `lang.event` | AbstractEventPublishManager、EventPublishManager、IEvent、IEventHandler | JVM 内同步/异步事件 |
| `lang.json` | JsonUtil、YulinlinSimpModule、DateTimeJsonFormat、DateTimeStrJsonSerializer、MoneyJsonFormat、CoinJsonFormat、LongAdderJsonFormat、DoubleAdderJsonFormat、EnumFormat、EnumSerializer | Jackson 转换与扩展 |
| `lang.lambda` | LambdaPropertyFunction、LambdaUtils | 可序列化属性方法引用解析 |
| `lang.lazy` | SmartCache | 首次同步、过期异步刷新的单值缓存 |
| `lang.reflection` | ReflectionUtil、GenericUtil、AnnotationUtil、SerializableUtil、MethodHandlesUtil、ProxyUtil、ReflectAsmUtil | 反射、泛型、注解、序列化和代理 |
| `lang.security` | CryptoDataResponse | security 模块响应加密 SPI |
| `lang.tuple` | Triple、MutablePair、MutableTriple | 轻量位置容器 |
| `lang.util` | DateTime、Page、StringUtil、RandomUtil、Snowflake、WeightedSelector、SegmentLock、ThreadUtil、ListString、CodeObject、Currency、Money、Coin、ClassUtil、ScanUtils、BaseGeneric、GenericClass、GenericField、GenericMethod | 通用值、并发、扫描和兼容泛型工具 |

`DeepCopies`、`ValueCopies`、`HandleAccess` 是包内实现，不是外部 API。

<a id="ai-tools-catalog-常见问题"></a>
### 常见问题

| 问题 | 优先检查 |
| --- | --- |
| ReflectionUtil.property 的 NoSuchMethodError | 编译与运行时 lang/core 是否同一产物 |
| DTO 复制字段缺失 | 名称、可写属性、null 跳过及嵌套类型是否相容 |
| 克隆列表后共享引用不同 | 整体克隆还是每元素独立调用 |
| SmartCache 过期仍拿到旧值 | 这是 stale-while-revalidate；首次加载才阻塞 |
| ExpiryMap 实例不再使用 | 调用 shutdown 取消该实例清理任务 |
| ResourcePool 后续 acquire 卡住 | 检查每次借出是否恰好 release 一次 |
| Lambda 解析失败 | 参数是否为 LambdaPropertyFunction/其他可序列化 Lambda |
| DateTime 时间戳偏移 | JVM 默认时区是否符合业务协议 |
| Java 反序列化是否能处理请求数据 | 不要反序列化不可信输入 |
| HTTP 超时配置没生效 | Spring 客户端、静态客户端、手动构造和单次覆盖分别核对 |
| 下载成功但 body 为空 | downloadTo 内容在文件中 |
| 404 检查返回 false | 不代表存在，需区分网络/状态异常 |

本文按当前源码和 JDK 25 行为核对；HTTP 地址、文件路径及业务类型是示例，需要替换。工具类是进程内能力，不自动提供分布式一致性、持久化、重试或安全随机。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-http"></a>
<!-- source: doc/tools/http.md -->
<a id="ai-tools-http-http-请求上传与下载"></a>
## HTTP 请求、上传与下载

[文档首页](README.md) / [常用工具](tools/README.md)

JSON、表单、文件、超时设置和 404 检查。

需要替换底层 HTTP 库或统一扩展请求行为，见[HTTP 执行器规范与替换](#ai-tools-http-executor)。

<a id="ai-tools-http-本页导航"></a>
### 本页导航

- [HTTP 请求](#ai-tools-http-http-请求)
- [上传与下载](#ai-tools-http-上传与下载)
- [超时与错误处理](#ai-tools-http-超时与错误处理)
- [判断是否为 404](#ai-tools-http-判断是否为-404)
- [自定义客户端与生命周期](#ai-tools-http-自定义客户端与生命周期)

<a id="ai-tools-http-http-请求"></a>
### HTTP 请求

公共类型在 `com.yulinlin.data.core.http`：HttpRequestClient、HttpRequest、HttpUtil、HttpResponse、HttpFile、HttpRequestException。上层调用同步阻塞；默认由 RestClientHttpExecutor 使用 Spring RestClient + JDK HttpClient 执行，用户提供 HttpExecutor Bean 即可替换。

下面是完整 Service。复用客户端，每次调用创建新的请求对象；地址是示例，需替换为自己的服务：

```java
package demo.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.yulinlin.data.core.http.HttpRequestClient;
import com.yulinlin.data.core.http.HttpResponse;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.Map;

@Service
public class RemoteApiService {
    private final HttpRequestClient client;

    public RemoteApiService(HttpRequestClient client) { this.client = client; }

    public Map<String, Object> createOrder(String token, String productId) {
        HttpResponse response = client.post("https://api.example.com/orders")
                .bearerToken(token)
                .json(Map.of("productId", productId, "quantity", 1))
                .timeout(Duration.ofSeconds(5))
                .execute();
        return response.bodyAs(new TypeReference<Map<String, Object>>() {});
    }
}
```

以下为业务方法体片段，采用静态入口：

```java
import com.yulinlin.data.core.http.HttpUtil;
import com.yulinlin.data.core.http.HttpResponse;
import java.util.Map;

HttpResponse response = HttpUtil.get("https://api.example.com/users")
        .query("page", 1).query("size", 20)
        .header("X-Request-Id", "demo")
        .execute();

String text = response.getBodyAsString();
int status = response.getStatus();

HttpUtil.post("https://api.example.com/forms")
        .form(Map.of("name", "alice", "enabled", true))
        .execute();
```

| 能力 | 入口 |
| --- | --- |
| HTTP 方法 | get/head/post/put/patch/delete；其他方法 request(HttpMethod, url) |
| 查询与头 | query(name, value)、header(name, value)、headers(HttpHeaders) |
| 认证 | basicAuth(user, password)、bearerToken(token) |
| JSON | json(Object) |
| 普通表单 | form(name, value)、form(Map<String,Object>) |
| 其他 body | body(Object, MediaType) |
| 响应 | getStatus、getStatusCode、getHeaders、getBody、getBodyAsString、bodyAs |
| 只检查状态 | 请求的 status() 返回状态码，不读取正文；4xx/5xx 也直接返回 |

query 的 null 值会忽略。同一个请求只使用一种 body 类型，不能混合 json 与 form；请求构造器是可变对象，不跨线程共享。

`query(name, value)` 接收**未编码的原始值**，例如 `a+b` 会编码成 `a%2Bb`。不要先手工 URL 编码参数。URL 本身已有的 `%2F`、`%2B`、重复参数顺序和转义大小写会保留，不重复编码或重排签名参数；原始空格和中文会编码。签名 URL 不应再随意追加参数，否则仍可能使签名失效。

<a id="ai-tools-http-上传与下载"></a>
### 上传与下载

```java
import com.yulinlin.data.core.http.HttpFile;
import com.yulinlin.data.core.http.HttpUtil;
import java.nio.file.Path;
import java.time.Duration;

// multipart 普通字段和文件一起上传，不使用 form() 混入。
HttpUtil.post("https://api.example.com/files")
        .multipart("category", "invoice")
        .file("file", HttpFile.of(Path.of("upload/invoice.pdf")))
        .execute();

// 大文件流式落盘。
HttpUtil.get("https://api.example.com/export")
        .timeout(Duration.ofSeconds(60))
        .downloadTo(Path.of("download/export.zip"));
```

HttpFile 支持 of(Path)、of(filename, byte[], MediaType)、of(filename, InputStream, MediaType)。输入流上传使用未知长度，不提前读取流计算大小；服务器需要支持未知长度的上传。输入流不保证可重放，不重复使用已消费的原流。业务提供的流建议使用 try-with-resources，即使请求构造失败也能关闭。

`execute()` 会把响应 body 放入内存，默认最多 16MB；大文件使用 `downloadTo()` 流式落盘，不受内存响应上限限制。

下载会创建父目录，先写同目录临时文件，读取完成且 Content-Length（若提供）符合后才替换目标文件。优先原子替换；文件系统不支持时退回普通移动，不承诺断电原子性。读取失败会清理临时文件并保留旧文件；清理失败作为 suppressed 异常保留。只接受有正文的完整 2xx 响应，拒绝 3xx、4xx/5xx、HEAD、204/205 和 206/Content-Range，避免把跳转页面或分段文件覆盖成完整文件。返回响应 body 为空，内容已写磁盘。业务需控制磁盘空间并校验目标路径，不能直接信任远端路径。

<a id="ai-tools-http-超时与错误处理"></a>
### 超时与错误处理

Spring 注入客户端默认 10 秒，配置如下：

```yaml
yulinlin:
  http:
    timeout: 10s
    max-response-size: 16MB
    max-error-size: 64KB
```

| 配置 | 默认 | 含义 |
| --- | --- | --- |
| timeout | 10s | 默认响应超时；框架自建连接池也用它设置连接超时 |
| max-response-size | 16MB | execute() 响应正文上限，超过抛出 HttpRequestException，不返回残缺数据 |
| max-error-size | 64KB | 失败响应正文保留上限，超过截断；isResponseBodyTruncated() 可判断 |

单次 `timeout(Duration)` 覆盖**响应等待与读取超时**，至少 1ms，不重建连接池、不修改其他并发请求的超时；连接超时保留客户端创建时的设置。它不是覆盖参数序列化、文件写盘和全部业务处理的严格总截止时间。没有独立的链式 connectTimeout/readTimeout 方法；高级连接配置通过自定义底层 HttpClient 提供。

正文大小配置必须大于 0 且小于 2GB；普通响应即使没有 Content-Length 也会限制实际读取量。错误正文只保留前 N 字节，截断后可能不是完整 JSON。状态检查和截断处理会关闭正文流，不为了复用连接继续消费整个大文件，必要时由底层重建该条连接。业务自定义拦截器如果提前缓冲正文，其自身内存使用不在这个限制内。

Spring 单例初始化完成后，`HttpUtil.getClient()` 与注入的默认 HttpRequestClient 是**同一个实例**，自动使用相同的执行器、ObjectMapper 和上述配置，不必手工 setClient。初始化回调（如 `@PostConstruct`）中的业务请直接注入客户端，不依赖静态绑定完成时机。

`HttpUtil.withTimeout(duration)` 和 `client.withTimeout(duration)` 返回轻量视图，只改变默认响应超时，继续使用同一个执行器，不创建连接池，也不绕过自定义实现。关闭视图不关闭共享执行器。

无 Spring 时才延迟创建内置默认客户端，也可使用 `HttpUtil.setClient(client)` 手工替换。Spring 已绑定时不能用 setClient 改成另一个客户端，防止静态调用和注入分离；请注册 HttpExecutor 或 HttpRequestClient Bean。替换手工客户端不自动关闭旧实例。Spring 关闭后静态入口明确报错，不静默回退到另一套执行器；新的 Spring 上下文重新绑定或显式 setClient 后可继续使用。

<a id="ai-tools-http-判断是否为-404"></a>
#### 判断是否为 404

```java
boolean missing = HttpUtil.isNotFound("https://api.example.com/resource");
```

优先 HEAD；仅遇到 405/501（不支持 HEAD）回退 GET，两条路径均不读取正文。只有明确 HTTP 404 返回 true。超时、网络错误和其他状态返回 false，所以 false 不证明存在或健康；非法 URL 等调用参数错误仍抛出异常。少数服务的 HEAD/GET 状态不一致，业务可明确使用 GET 的 status() 检查。

带认证的检查或需要区分其他失败时，使用 status()：

```java
int status = HttpUtil.get("https://api.example.com/resource")
        .bearerToken(token)
        .timeout(Duration.ofSeconds(3))
        .status();
if (status == 404) {
    // 明确不存在；网络失败会抛异常，不伪装成 404。
}
```

`execute()` 的普通 4xx/5xx、网络调用与部分 JSON 解码失败包装为 HttpRequestException；status() 则直接返回 4xx/5xx。参数校验和非法 URI 不保证都包装。204 空响应不当作 JSON 解析。不默认自动重试，不默认跟随重定向，调用仍是同步方式。

<a id="ai-tools-http-自定义客户端与生命周期"></a>
### 自定义客户端与生命周期

默认执行器复用一个 JDK HttpClient 的连接池；每次请求只创建轻量超时适配器，请求体阻塞写入使用虚拟线程。Spring 管理的 HttpExecutor Bean 在销毁时关闭自己创建的连接池，注入它的客户端不重复关闭。手动通过 HttpRequestClient.create/withTimeout(builder, mapper, timeout) 创建的客户端拥有默认执行器，不再使用时调用 close()。

保留简单调用：

```java
// 使用当前选中的执行器（包括 Spring 自定义实现），只改变默认响应超时。
try (HttpRequestClient client = HttpUtil.withTimeout(Duration.ofSeconds(10))) {
    client.get("https://api.example.com/a").timeout(Duration.ofSeconds(2)).execute();
    client.get("https://api.example.com/b").timeout(Duration.ofSeconds(5)).execute();
    // 默认实现中两次请求使用同一个连接池；关闭此视图不会关闭共享执行器。
}
```

需要自定义代理、客户端证书、SSL 或连接超时，可以声明自己的 HttpExecutor Bean，默认执行器自动退让，静态与注入入口一起生效。示例方法放入业务的 `@Configuration` 类：

```java
@Bean(destroyMethod = "close")
public java.net.http.HttpClient remoteTransport() {
    return java.net.http.HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            // .proxy(proxySelector)
            // .sslContext(sslContext)
            .build();
}

@Bean
public HttpExecutor projectHttpExecutor(
        RestClient.Builder builder, ObjectMapper mapper,
        HttpRequestProperties properties,
        @Qualifier("remoteTransport") java.net.http.HttpClient transport) {
    return RestClientHttpExecutor.create(builder, mapper, properties, transport);
}
```

所需导入：`org.springframework.context.annotation.Bean`、`org.springframework.beans.factory.annotation.Qualifier`、`org.springframework.web.client.RestClient`、`com.fasterxml.jackson.databind.ObjectMapper`、`com.yulinlin.data.core.http.HttpRequestProperties`、`com.yulinlin.data.core.http.HttpExecutor`、`com.yulinlin.data.core.http.RestClientHttpExecutor` 和 Duration。外部提供的 transport 由业务/容器管理，执行器不会关闭它。

`RestClientHttpExecutor.create(...)`、`HttpRequestClient.create(...)` 和静态 `HttpRequestClient.withTimeout(builder, mapper, timeout)` 明确创建默认实现并安装框架 JDK 请求工厂，不查找 Spring 的自定义执行器；保留 builder 的消息转换器、默认请求头、拦截器等，但**不沿用另一种 requestFactory 的网络设置**。日常业务使用注入的客户端或 HttpUtil；不要通过这些工厂绕过已选定的执行器。

已配置好的 Apache/其他 RestClient 可使用 `new RestClientHttpExecutor(restClient, mapper)` 注册为 Bean，或保留旧写法 `new HttpRequestClient(restClient, mapper)`（第三个参数可提供正文大小限制）。它们完整保留原工厂，但超时必须在原客户端配置。再使用请求 `.timeout(...)` 或超时视图会明确报错，不会悄悄替换代理或证书。

默认执行器内部使用 exchange() 统一处理状态和大小限制，不执行 RestClient 的 defaultStatusHandler；需要该扩展语义的业务直接使用原 RestClient，或在取得工具响应/异常后自行处理。完全更换底层实现的协议、示例和资源归属见[HTTP 执行器规范与替换](#ai-tools-http-executor)。

用户提供 URL 时校验协议、目的地址与内网访问策略，防止 SSRF；不要无差别记录 token、cookie、密码及错误响应体。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-http-executor"></a>
<!-- source: doc/tools/http-executor.md -->
<a id="ai-tools-http-executor-http-执行器规范与替换"></a>
## HTTP 执行器规范与替换

[文档首页](README.md) / [常用工具](tools/README.md) / [HTTP 基础用法](#ai-tools-http)

统一调用方式，默认使用现有 RestClient 实现；业务方只替换 HttpExecutor，不重写链式工具类。类型均位于 `com.yulinlin.data.core.http`，第一版继续复用 Spring 的 HttpMethod、HttpHeaders、MediaType，不额外增加一套同义类型。

<a id="ai-tools-http-executor-本页导航"></a>
### 本页导航

- [组件边界](#ai-tools-http-executor-组件边界)
- [实现协议](#ai-tools-http-executor-实现协议)
- [Spring 自动替换](#ai-tools-http-executor-spring-自动替换)
- [请求与响应适配](#ai-tools-http-executor-请求与响应适配)
- [非 Spring 与生命周期](#ai-tools-http-executor-非-spring-与生命周期)
- [维护检查清单](#ai-tools-http-executor-维护检查清单)

<a id="ai-tools-http-executor-组件边界"></a>
### 组件边界

```text
HttpUtil ──────────┐
                  ↓
注入 HttpRequestClient → HttpRequest → HttpRequestData → HttpExecutor
                                                        ├─ 默认 RestClientHttpExecutor
                                                        └─ 用户实现
```

| 组件 | 职责 |
| --- | --- |
| HttpRequestClient | 合并默认配置、创建请求、统一 404 策略及响应 ObjectMapper；不直接访问网络 |
| HttpRequest | 组装 query、header、JSON、form、multipart、timeout；不跨线程共享 |
| HttpRequestData | 只读请求快照；不依赖 RestClient，也不暴露其请求对象 |
| HttpExecutor | 真正执行网络请求，负责连接复用、流、超时、大小限制和下载安全 |
| RestClientHttpExecutor | 默认适配器，承接已有优化；支持直接包装外部 RestClient |
| HttpAutoConfiguration / HttpClientBinding | 默认 Bean 退让、选择实现、绑定和解除静态入口 |

暂不增加执行器路由、插件注册中心、自动重试或多套 HTTP 客户端配置组。单个应用选择一个默认执行器即可。

<a id="ai-tools-http-executor-实现协议"></a>
### 实现协议

```java
public interface HttpExecutor extends AutoCloseable {
    HttpResponse execute(HttpRequestData request);
    int status(HttpRequestData request);
    HttpResponse download(HttpRequestData request, Path destination);
    default void close() { }
}
```

| 方法/行为 | 要求 |
| --- | --- |
| execute | 只在正文上限内读入内存；4xx/5xx 抛 HttpRequestException，错误正文按错误上限截断 |
| status | 返回状态码，包括 4xx/5xx；不读取完整正文；网络失败抛异常，不当作 404 |
| download | 流式写同目录临时文件，完整成功才替换目标；失败清理临时文件；返回空响应正文 |
| 超时 | 遵守请求快照中的响应超时，不能影响其他并发请求；不支持时明确报错，不静默忽略 |
| 资源 | 单例线程安全、复用连接池；关闭响应流，不为了复用连接强制读完大错误正文 |
| 重试/跳转 | 默认不自动重试、不自动跟随重定向；不要重复提交 POST 或一次性文件流 |
| close | 只释放实现自己拥有的资源；允许重复关闭，不关闭外部共享客户端 |

`download` 必须拒绝 HEAD、无正文状态、3xx/4xx/5xx、206 或 Content-Range 等非完整文件响应；提供 Content-Length 时校验读取量。优先原子替换，不支持时可退回完整下载后的普通移动，不承诺断电安全。不要把 download/status 默认实现成 execute，否则会把大正文读入内存。

`HttpRequestClient` 会对普通请求返回的错误状态、超大正文做防御性检查，但这不能替代执行器在读取流时限制内存，也不能撤销一个错误执行器已经覆盖的文件。第三方实现需要遵守协议。

404 判断始终在 HttpRequestClient：先 HEAD，405/501 才回退 GET；不要求每个执行器各写一套 isNotFound。具体默认超时和大小配置见[HTTP 基础用法](#ai-tools-http-超时与错误处理)。

<a id="ai-tools-http-executor-spring-自动替换"></a>
### Spring 自动替换

业务提供一个 Bean 即可，Bean 名字不作要求：

```java
@Bean
public HttpExecutor projectHttpExecutor() {
    return new MyHttpExecutor(); // 业务实现三个执行方法，遵守上面的协议
}
```

没有自定义 Bean 时自动注册 RestClientHttpExecutor；有自定义 HttpExecutor 时默认实现不创建。自动创建的 HttpRequestClient 注入这个执行器。存在多个实现时必须指定 `@Primary`，否则启动失败并提示原因。若业务直接提供 HttpRequestClient Bean，则以该客户端为准；多个客户端同样需要 @Primary。

Spring 单例初始化完成后，两种入口保持一致：

```java
@Service
public class RemoteService {
    private final HttpRequestClient client;
    public RemoteService(HttpRequestClient client) { this.client = client; }

    public void invoke(String url) {
        client.get(url).timeout(Duration.ofSeconds(3)).execute();
        HttpUtil.get(url).timeout(Duration.ofSeconds(3)).execute();
        // client == HttpUtil.getClient()，两次走同一个执行器。
        HttpUtil.withTimeout(Duration.ofSeconds(5)).get(url).execute();
        // 仍走同一个执行器，只改变该视图的默认响应超时。
    }
}
```

`@Bean`、`@Service` 分别导入 Spring 的对应注解，Duration 导入 java.time.Duration。业务初始化回调中直接注入客户端，不依赖静态入口的绑定时机。Spring 激活绑定后，setClient 不允许换成另一个实例；应用关闭后静态调用报错，不静默切回默认实现。

如果只是统一请求头、代理或 SSL，无须重新实现协议：

```java
@Bean
public HttpExecutor projectHttpExecutor(
        RestClient.Builder builder, ObjectMapper mapper, HttpRequestProperties properties) {
    return RestClientHttpExecutor.create(
            builder.clone().defaultHeader("X-Client", "video-service"), mapper, properties);
}
```

所需导入：`org.springframework.web.client.RestClient`、`com.fasterxml.jackson.databind.ObjectMapper` 和本包的 HttpExecutor、RestClientHttpExecutor、HttpRequestProperties。传入自定义 JDK HttpClient 的完整 SSL/代理配置案例见[自定义客户端与生命周期](#ai-tools-http-自定义客户端与生命周期)。

真正更换网络库时实现 HttpExecutor 三个方法即可；无需继承默认实现。需要委托默认实现增强时，可以在自己的执行器中持有 RestClientHttpExecutor，并将 execute/status/download 委托给它；自建的委托实例也要在 close 中关闭。

<a id="ai-tools-http-executor-请求与响应适配"></a>
### 请求与响应适配

HttpRequestData 通过 getter 读取：

| 信息 | API / 说明 |
| --- | --- |
| 方法和 URL | getMethod()、getUri()；URL 已编码，不再转义或重排 query，可能使用客户端的相对地址 |
| 请求头 | getHeaders()；深复制列表并只读，不允许直接修改快照 |
| 正文 | getBodyKind()：NONE / JSON / FORM / MULTIPART / RAW；getBody()、getContentType() |
| 普通表单 | getForm()，保留同名多值 |
| multipart | getMultipart()，值为 String 或 HttpFile，保留同名多个文件 |
| 超时 | getTimeout() 是有效 Duration；isTimeoutOverridden() 表示用户显式覆盖（含超时视图） |
| 大小上限 | getMaxResponseSize()、getMaxErrorSize()，单位均为字节 |

`HttpRequest.toRequestData()` 只生成快照，不执行请求。快照复制头、表单与 multipart 容器；正文对象、字节数组、文件内容和输入流不默认深度克隆。提交期间不要并发修改正文；输入流文件只能消费一次。

HttpFile 提供公开适配入口：

```java
String filename = file.getFilename();
MediaType type = file.getContentType(); // 可以为 null
long length = file.getContentLength(); // 未知为 -1，不会提前消费输入流
boolean repeatable = file.isRepeatable();
try (InputStream input = file.openStream()) {
    // 交给底层网络库发送；不要为计算长度先读完。
}
// Spring 适配器也可直接使用 file.getResource()。
```

自定义执行器创建响应和异常：

```java
// status、headers、body 来自底层网络库；body 必须已按上限读取。
return HttpResponse.of(status, headers, body);
```

```java
throw new HttpRequestException(
        request.getMethod().name(), request.getUri().toString(),
        status, errorBody, truncated, cause);
// 网络失败的 status 可为 null；不要把网络错误伪装成 HTTP 404。
```

`HttpResponse.of(...)` 防御性复制外部正文和头；客户端返回响应前关联自己的 ObjectMapper，因此 `bodyAs(Class)` / `bodyAs(TypeReference)` 在静态、注入和自定义执行器路径上使用一致的应用配置。必要时直接调用执行器也可用 `of(status, headers, body, mapper)` 指定 mapper。

直接包装外部 RestClient 时保留其网络配置；默认 timeout 不强制覆盖它，显式 timeout/超时视图会报错，因为框架不能安全修改第三方工厂。其他自定义执行器也不得静默忽略调用方显式提出但不支持的能力。

<a id="ai-tools-http-executor-非-spring-与生命周期"></a>
### 非 Spring 与生命周期

```java
HttpExecutor executor = new MyHttpExecutor();
HttpRequestClient client = new HttpRequestClient(executor);
HttpUtil.setClient(client);
// 所有静态请求走 executor；用完后由其所有者关闭 executor。
```

需要 JSON 定制及全局默认值时使用 `new HttpRequestClient(executor, objectMapper, properties)`。

| 创建方式 | 谁关闭执行器 |
| --- | --- |
| HttpExecutor Bean + 自动 HttpRequestClient | Spring 关闭执行器 Bean 一次；客户端不重复关闭 |
| new HttpRequestClient(executor, ...) | 外部提供者负责；client.close() 不关闭共享执行器 |
| HttpRequestClient.create / 静态 withTimeout(builder, mapper, duration) | 创建的是默认执行器，client.close() 关闭它；这类显式工厂不查找 Spring Bean |
| client.withTimeout(duration) / HttpUtil.withTimeout(duration) | 轻量视图不拥有执行器，close 不影响原客户端 |
| 外部传入的 JDK HttpClient 或 RestClient | 外部所有者负责，默认执行器不会关闭它 |

静态入口适用于单个主应用上下文。第二个上下文不能抢占已有绑定，会明确报错；多上下文隔离应用应在额外上下文排除 HttpAutoConfiguration，自行注册并注入 HttpRequestClient，仅主上下文管理静态入口。关闭一个未取得绑定的上下文不会清除主上下文的绑定。

<a id="ai-tools-http-executor-维护检查清单"></a>
### 维护检查清单

- 新增底层实现只实现 HttpExecutor；不要让 HttpRequest 再依赖 RestClient 或 SDK 对象。
- 不在每次请求中创建连接池，也不按无限多超时值缓存客户端。
- 测试普通请求、错误截断、未知长度上传、状态检查、下载失败保护、并发超时和 close 所有权。
- 测试自定义 Bean 退让、@Primary、静态/注入一致、关闭后解绑；初始化阶段优先注入。
- HTTP 执行器的模块回归放在 core/src/test/java，资源放在 core/src/test/resources；admin 只保留示例应用的集成验证。新增测试不代表已执行；遵守用户关于不编译、不运行测试和不运行 YAML 属性绑定测试的要求。

---

下一步：[HTTP 基础用法](#ai-tools-http) / [工具目录](tools/README.md)。

---

<a id="ai-tools-reflection"></a>
<!-- source: doc/tools/reflection.md -->
<a id="ai-tools-reflection-反射复制与深克隆"></a>
## 反射复制与深克隆

[文档首页](README.md) / [常用工具](tools/README.md)

属性复制、嵌套对象和深度克隆的行为边界。

<a id="ai-tools-reflection-本页导航"></a>
### 本页导航

- [反射复制与深克隆](#ai-tools-reflection-反射复制与深克隆-1)

<a id="ai-tools-reflection-反射复制与深克隆-1"></a>
### 反射复制与深克隆

以下完整普通 Bean 不依赖 ORM；作为本节和 JSON 示例模型：

```java
package demo.tools;

import java.util.ArrayList;
import java.util.List;

public class ToolUser {
    private String name;
    private List<String> tags = new ArrayList<>();
    public ToolUser() { }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
}
```

业务方法体片段：

```java
import com.yulinlin.data.lang.reflection.ReflectionUtil;
import demo.tools.ToolUser;

ToolUser user = ReflectionUtil.newInstance(ToolUser.class);
ReflectionUtil.invokeSetter(user, "name", "alice");
Object name = ReflectionUtil.invokeGetter(user, "name");

ReflectionUtil.PropertyAccess access = ReflectionUtil.property(ToolUser.class, "name");
access.set(user, "bob");
Object value = access.get(user);

ToolUser deep = ReflectionUtil.deepClone(user);
ToolUser target = new ToolUser();
ReflectionUtil.copyProperties(user, target);
```

| API | 语义 |
| --- | --- |
| newInstance(Class) | 可访问无参构造 |
| invokeGetter/invokeSetter | 名称和嵌套路径；不推定中间对象自动创建 |
| invokeMethod(bean, name, args...) | 根据名称和参数找方法；歧义报错，变长参数传声明数组 |
| property(Class, name) | 单一属性访问器，可缓存；不是嵌套路径解析器 |
| clone(value) | 浅复制 |
| deepClone(value) / clone(value, true) | 对象图深复制，null 返回 null |
| copyProperties(source, target) | 同名属性深复制到已有目标；跳过缺少属性及源 null |

深克隆覆盖支持的 Bean、集合、Map 键值、数组和可变值，保留对象图的循环与共享引用。每次调用使用独立身份跟踪上下文，不把 DeepCopies 改成跨请求共享单例。

整体 deepClone(list) 保留跨元素共享关系；逐条 deepClone 不保留跨调用共享关系。这两种方式不能仅凭速度互换。

使用限制：

- Bean 需要无参构造和可写属性；record、不可写 final 字段、线程/流/连接不作为通用复制目标。
- 不自动把嵌套实体转换为另一种 DTO，也不自动转换集合泛型。
- 不可变值可以复用；包装集合可能变成普通可变集合，不保证保留不可修改/同步包装语义。
- copyProperties 失败可能已部分修改目标，没有回滚；null 跳过不等于 SQL NULL 更新。
- 私有成员访问仍受 Java 模块 opens 限制，不绕过任意访问控制。
- 当前基于 MethodHandle，ReflectAsmUtil 是弃用兼容入口；Kryo 不是 lang 的克隆后端。
- 性能实测必须看相同模型、粒度和环境；历史 JMH 数据在 [内部维护](operations/clone-benchmark.md#历史克隆基准)，不作当前通用排名。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-json"></a>
<!-- source: doc/tools/json.md -->
<a id="ai-tools-json-json-转换"></a>
## JSON 转换

[文档首页](README.md) / [常用工具](tools/README.md)

常用 JSON 转换方式与泛型类型。

<a id="ai-tools-json-本页导航"></a>
### 本页导航

- [JSON 转换](#ai-tools-json-json-转换-1)

<a id="ai-tools-json-json-转换-1"></a>
### JSON 转换

```java
import com.fasterxml.jackson.core.type.TypeReference;
import com.yulinlin.data.lang.json.JsonUtil;
import demo.tools.ToolUser;
import java.util.List;

String json = JsonUtil.toJson(new ToolUser());
ToolUser user = JsonUtil.parseJson(json, ToolUser.class);
List<ToolUser> users = JsonUtil.parseJson("[]", new TypeReference<List<ToolUser>>() {});
```

JsonUtil.to(source, Target.class) 经 JSON 做类型转换，受 Jackson 注解/配置影响，不是对象图克隆，不保持任意循环与对象身份。

`JsonUtil` 独立模式有自有 mapper；starter 会用 Spring `ObjectMapper` 替换它。`setMapper` 是进程级全局设置，应在启动阶段完成，不能在并发请求中来回切换。`HttpUtil` 静态客户端的 mapper 是另一套，不自动与 `JsonUtil` 同步。

`YulinlinSimpModule` 自动支持以下值：

| Java 类型 | JSON 形式 |
| --- | --- |
| DateTime | `yyyy-MM-dd HH:mm:ss` 字符串 |
| Money、Coin | JSON 数字 |
| LongAdder、DoubleAdder | 当前累计值 |

手动创建 Jackson mapper 时这样注册：

```java
ObjectMapper mapper = new ObjectMapper();
mapper.registerModule(new YulinlinSimpModule());
JsonUtil.setMapper(mapper);
```

`DateTimeStrJsonSerializer` 输出“刚刚、N 分钟前”等相对文本；`EnumSerializer` 输出实现 `IEnum` 的 label。它们没有加入 `YulinlinSimpModule`，必须通过 Jackson 注解或模块显式注册。`EnumFormat` 也是扩展构件，不会自动接管全部枚举。

`JsonUtil.clone` 是保留的 JSON 往返接口，只适合 Jackson 可序列化模型；异构集合、循环引用和对象身份不可靠。通用深克隆优先使用 `ReflectionUtil.deepClone`。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-value"></a>
<!-- source: doc/tools/value.md -->
<a id="ai-tools-value-日期数字与字符串工具"></a>
## 日期、数字与字符串工具

[文档首页](README.md) / [常用工具](tools/README.md)

日期、金额、分页、字符串、随机数和 ID。

<a id="ai-tools-value-本页导航"></a>
### 本页导航

- [日期、金额与分页](#ai-tools-value-日期金额与分页)
- [DateTime](#ai-tools-value-datetime)
- [Money、Coin 与 CodeObject](#ai-tools-value-moneycoin-与-codeobject)
- [Page](#ai-tools-value-page)
- [ListString](#ai-tools-value-liststring)
- [字符串、随机数与 ID](#ai-tools-value-字符串随机数与-id)
- [WeightedSelector](#ai-tools-value-weightedselector)

<a id="ai-tools-value-日期金额与分页"></a>
### 日期、金额与分页

<a id="ai-tools-value-datetime"></a>
#### DateTime

`DateTime` 是基于 `LocalDateTime` 的不可变包装：`plus*`、`with*`、`beginOf*`、`endOf*` 都返回新对象，不修改原值。

```java
DateTime now = DateTime.now();
DateTime tomorrow = now.plusDays(1);
DateTime dayStart = now.beginOfDay();
DateTime dayEnd = now.endOfDay();

DateTime a = DateTime.parse("2026-10-10 12:30:00");
DateTime b = DateTime.parse("20261010123000");
DateTime c = DateTime.parse("2026/10/10", "yyyy/MM/dd");
long millis = a.getTime();
Date legacy = a.toDate();
```

默认解析支持 `yyyy-MM-dd HH:mm:ss`、`yyyyMMddHHmmss`、日期/月/年简写，以及 10 位秒时间戳和 13 位毫秒时间戳。时间戳和 `Date` 转换使用 JVM 默认时区；跨时区协议优先直接使用 `Instant`、`OffsetDateTime`。`isDate` 只是快速形态判断，不是严格日期校验。

<a id="ai-tools-value-moneycoin-与-codeobject"></a>
#### Money、Coin 与 CodeObject

```java
Money price = Money.of(12.34);
long stored = price.encode();       // 1234
Money decoded = new Money();
decoded.decode(stored);             // 12.34

Coin coin = Coin.of(8.5);
long coinStored = coin.encode();    // 85
```

`Money` 固定两位缩放，`Coin` 固定一位缩放；两者都继承 `Currency<Double>` 并实现 `CodeObject<Long>`。由于内部是 `Double`，不适合要求严格十进制精度、超大金额或复杂舍入的财务场景，这些场景使用 `BigDecimal`。

`CodeObject<T>` 是数据库值编解码约定：`encode` 输出持久化值，`decode` 把持久化值写回当前对象。

<a id="ai-tools-value-page"></a>
#### Page

```java
Page<User> page = Page.of(users, total);
Page<UserDto> dtoPage = page.map(this::toDto);
Page<User> active = page.filter(User::isActive);
List<User> second = Page.page(users, 2, 20);
page.putValue("traceId", traceId);
```

`Page.page` 是从 1 开始的内存分页，不发 SQL，要求 `pageNumber >= 1`、`pageSize > 0`。`map` 遇到 null 会从返回 Page 的 total 中扣除；`filter` 保留原 total，适合“当前页后处理”，不表示重新统计数据库总数。`shuffle`、`random` 返回新 Page，不修改原 list；`randomOne` 不接受空列表。

<a id="ai-tools-value-liststring"></a>
#### ListString

```java
ListString<Long> ids = new ListString<>();
ids.decode("10,20,30", Long.class);
String value = ids.encode();

ListString<String> tags = ListString.ofString("java,jdk25");
```

默认分隔符是进程级静态字段 `ListString.splitStr`。支持 String、Integer、Long、Double、Byte、Float；内容本身包含分隔符时不能无损往返，也不处理转义。业务优先保持默认逗号，避免运行期间修改全局分隔符。

<a id="ai-tools-value-字符串随机数与-id"></a>
### 字符串、随机数与 ID

```java
String field = StringUtil.columnToJava("user_name"); // userName
String column = StringUtil.javaToColumn("userName"); // user_name
String text = StringUtil.removeLine(" a\n b\t");     // ab
String rendered = StringUtil.renderString("hi ${name}", Map.of("name", "Lin"));

int value = RandomUtil.randomInt(10); // [0, 10)
char tokenChar = RandomUtil.randomChar();

Snowflake snowflake = new Snowflake(1, 2);
long id = snowflake.nextId();
```

- `StringUtil.isNull` 只判断 null 或空串，不等价于 `isBlank`；`removeLine` 会移除 ASCII 空白。
- `renderString` 是简单 `${key}` 替换，不是表达式引擎；值不能为 null。
- `RandomUtil` 基于 `ThreadLocalRandom`，适合抽样和非安全随机，不能生成密码、token、IV 或密钥。
- `Snowflake` 的 workerId 和 dataCenterId 均为 0～31；同一时间范围内的不同进程必须使用不同组合。`nextId` 是同步线程安全的，时钟大幅回拨会拒绝生成。

<a id="ai-tools-value-weightedselector"></a>
#### WeightedSelector

```java
WeightedSelector<String> selector = new WeightedSelector<>();
selector.add("A", 1);
selector.add("B", 3);
String selected = selector.select();
```

权重小于等于 0 会忽略；没有正权重项时 `select` 抛异常。添加操作同步并发布到并发有序表，热点选择路径不使用共享 `Random`，支持并发读取；`list` 返回不可修改视图。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-local-cache"></a>
<!-- source: doc/tools/local-cache.md -->
<a id="ai-tools-local-cache-轻量缓存与资源池"></a>
## 轻量缓存与资源池

[文档首页](README.md) / [常用工具](tools/README.md)

ExpiryMap、SmartCache 与 ResourcePool，不等同于 ORM 缓存。

<a id="ai-tools-local-cache-本页导航"></a>
### 本页导航

- [轻量缓存与资源池](#ai-tools-local-cache-轻量缓存与资源池-1)
- [ExpiryMap](#ai-tools-local-cache-expirymap)
- [SmartCache](#ai-tools-local-cache-smartcache)
- [ResourcePool](#ai-tools-local-cache-resourcepool)

<a id="ai-tools-local-cache-轻量缓存与资源池-1"></a>
### 轻量缓存与资源池

这些类不替代 [ORM 查询缓存](#ai-cache-query)。它们只管理当前 JVM 内的普通对象。

<a id="ai-tools-local-cache-expirymap"></a>
#### ExpiryMap

```java
try {
    ExpiryMap<String, User> cache = new ExpiryMap<>(
            30, TimeUnit.SECONDS, 20_000, 5,
            expired -> expired.forEach(this::afterRemoval));

    User user = cache.get("u:1", key -> loadUser(key));
    cache.invalidate("u:1");
    cache.shutdown();
} catch (RuntimeException error) {
    // loader 异常原样传播
}
```

TTL 是写入后过期；`randomTtl` 单位为秒，会在基础 TTL 上随机增加 0～N 秒。`get(key, loader)` 对同一 key 使用 `ConcurrentHashMap.compute`，避免同一时刻重复加载。容量是轻量近似上限，不提供 Caffeine 的精确淘汰算法。清理任务使用全局守护调度器；每个实例使用完都调用 `shutdown`，移除回调在框架线程池异步执行。key、value、loader 返回值均不要使用 null。

<a id="ai-tools-local-cache-smartcache"></a>
#### SmartCache

`SmartCache` 是轻量级 stale-while-revalidate 缓存。首次访问同步加载；TTL 内直接返回缓存；TTL 到期后的第一个请求只提交一次虚拟线程刷新，并立即返回旧值，其他并发请求不会重复刷新。

```java
try (SmartCache<List<User>> cache = SmartCache.of(this::loadUsers, 60)) {
    List<User> users = cache.get();
    cache.refresh();       // 强制同步刷新
    cache.refreshAsync();  // 合并并发刷新请求
}
```

默认 `autoRefresh=false`，没有访问就不会刷新，适合“缓存 60 秒，过期后的下一次访问刷新一次”的业务。需要即使无人访问也定时更新时，显式使用：

```java
SmartCache<List<User>> cache = SmartCache.of(this::loadUsers, 60, true);
```

`autoRefresh=true` 按 TTL 周期在虚拟线程刷新。实例不再使用时应调用 `close()`；关闭后的实例不能继续 `get/refresh`。刷新成功后重新计算完整 TTL；刷新失败会记录日志并保留旧值；supplier 返回 `null` 也不会覆盖旧值，两种情况都会在最多 5 秒后允许访问触发重试，避免连续请求形成刷新风暴。

带 key 的工厂用于进程内共享：

```java
SmartCache<User> cache = SmartCache.of("user:" + userId, () -> loadUser(userId), 60);
```

`SmartCache.of(key, ...)` 会复用同一实例，同 key 第一次创建时的值类型、supplier、TTL 和 `autoRefresh` 配置生效，因此不要让不同业务或不同类型共用一个 key。带 key 实例调用 `close()` 后会从全局注册表移除，再次调用 `of(key, ...)` 会创建新实例；`clearAllCache()` 会原子移除并关闭当前全部带 key 实例。`clear()` 与后台刷新互斥，清空后下一次 `get()` 会同步加载。

<a id="ai-tools-local-cache-resourcepool"></a>
#### ResourcePool

```java
ResourcePool<Client> pool = new ResourcePool<>(8, Client::new);
Client client = pool.acquire();
try {
    client.call();
} finally {
    pool.release(client); // 每次 acquire 必须且只能 release 一次
}
pool.close(); // 关闭当时空闲的资源
```

继承 `ResourcePool` 并覆盖 `protected close(T)` 可定义资源关闭动作。工厂异常不会泄漏许可证。该类不跟踪借出对象，重复 release 会破坏容量约束；`close` 也不会等待正在使用的对象，复杂连接池优先使用成熟池实现。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-concurrency"></a>
<!-- source: doc/tools/concurrency.md -->
<a id="ai-tools-concurrency-线程调度与事件"></a>
## 线程、调度与事件

[文档首页](README.md) / [常用工具](tools/README.md)

锁、虚拟线程、延迟调度和进程内事件。

<a id="ai-tools-concurrency-本页导航"></a>
### 本页导航

- [并发与调度](#ai-tools-concurrency-并发与调度)
- [SegmentLock](#ai-tools-concurrency-segmentlock)
- [ThreadUtil](#ai-tools-concurrency-threadutil)
- [进程内事件](#ai-tools-concurrency-进程内事件)

<a id="ai-tools-concurrency-并发与调度"></a>
### 并发与调度

<a id="ai-tools-concurrency-segmentlock"></a>
#### SegmentLock

```java
SegmentLock locks = new SegmentLock(64);
locks.execute(userId, () -> updateUser(userId));
Order order = locks.executeWithReturn(orderId, () -> loadOrder(orderId));
```

相同 key 一定进入同一段，不同 key 可能碰撞到同一锁。段数创建后固定；构造参数必须大于 0。它适合短临界区，不提供跨进程锁。

<a id="ai-tools-concurrency-threadutil"></a>
#### ThreadUtil

```java
Future<Result> ioFuture = ThreadUtil.submit(this::blockingHttpOrJdbcCall);
Future<Result> explicitIo = ThreadUtil.submitVirtual(this::blockingHttpOrJdbcCall);
Future<Result> cpuFuture = ThreadUtil.submitCpu(this::calculate);
ThreadUtil.submit(this::refresh, 500);       // 延迟约 500 ms 执行一次
ScheduledFuture<?> task = ThreadUtil.schedule(this::blockingPoll, 1_000);
ScheduledFuture<?> cpuTask = ThreadUtil.scheduleCpu(this::calculate, 1_000);

ThreadUtil.set("trace", traceId);
try {
    useTrace(ThreadUtil.get("trace"));
} finally {
    ThreadUtil.clear();
}
```

`ThreadUtil.submit` 默认使用 JDK 25 一任务一虚拟线程；`submitVirtual` 是语义更明确的同义入口，适合 HTTP、文件、网络、等待锁等阻塞任务。CPU 密集计算或必须由线程池限制并发的任务使用 `submitCpu`，其平台线程数按可用处理器数量固定。虚拟线程不会让单次计算更快，也不会自动限制数据库连接或远端接口并发，因此 ORM 批量写入仍使用 Session 的连接并发配置。

`schedule` 与 `scheduleVirtual` 都由轻量调度器触发、在虚拟线程执行，并在上一次尚未完成时跳过重叠执行；CPU 定时任务使用 `scheduleCpu`。`submitVirtual(task, delay)` 是一次性延迟虚拟任务。`startThread` 使用虚拟线程循环执行，回调返回 `false`、线程被中断时停止。ThreadLocal 数据必须在 finally 中 clear。Spring 应用有复杂隔离、监控或优雅停机要求时仍可注入自己的 `TaskExecutor`/`TaskScheduler`。

<a id="ai-tools-concurrency-进程内事件"></a>
### 进程内事件

```java
final class UserCreated { }

final class UserCreatedHandler implements IEventHandler<UserCreated> {
    public void handle(UserCreated event) { /* ... */ }
}

EventPublishManager.instance().register(new UserCreatedHandler());
EventPublishManager.instance().publish(new UserCreated());
EventPublishManager.instance().asyncPublish(new UserCreated());
```

`IEvent` 提供 `publish`/`asyncPublish` 默认方法。处理器按事件的精确运行时 Class 分组，不向父类或接口传播；重复 register 会重复执行。注册表支持并发读写，适合启动期间注册、运行期间高频发布。同步发布的异常直接中断后续处理器；异步发布通过 `ThreadUtil` 使用虚拟线程，不返回 Future，调用方无法等待，也不会自动汇总错误。需要可靠投递、持久化、重试或跨进程通信时使用消息队列。

自定义隔离实例可以继承 `AbstractEventPublishManager<MyManager>`；全局默认实例是 `EventPublishManager.instance()`。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-types"></a>
<!-- source: doc/tools/types.md -->
<a id="ai-tools-types-lambda泛型与包扫描"></a>
## Lambda、泛型与包扫描

[文档首页](README.md) / [常用工具](tools/README.md)

方法引用、泛型解析、注解和包扫描。

<a id="ai-tools-types-本页导航"></a>
### 本页导航

- [Lambda、泛型与包扫描](#ai-tools-types-lambda泛型与包扫描-1)
- [LambdaUtils](#ai-tools-types-lambdautils)
- [GenericUtil](#ai-tools-types-genericutil)
- [AnnotationUtil 与 ScanUtils](#ai-tools-types-annotationutil-与-scanutils)

<a id="ai-tools-types-lambda泛型与包扫描-1"></a>
### Lambda、泛型与包扫描

<a id="ai-tools-types-lambdautils"></a>
#### LambdaUtils

```java
LambdaPropertyFunction<User> property = User::getUsername;
String method = LambdaUtils.lambdaMethodName(property);          // getUsername
Field field = LambdaUtils.lambdaMethodNameToField(property);     // username
Class<User> owner = LambdaUtils.lambdaMethodNameToClassName(property);
```

参数必须是可序列化 Lambda，通常使用 `LambdaPropertyFunction<T>`。不要传普通 `Function`、匿名内部类或任意对象。实现只缓存 lambda class 的 `writeReplace` 访问器，不缓存捕获参数，因此不会把首个捕获对象长期保留。

<a id="ai-tools-types-genericutil"></a>
#### GenericUtil

```java
Class<?> entityType = GenericUtil.forClass(UserRepositoryImpl.class, BaseRepository.class, 0);
Class<?> elementType = GenericUtil.forField(User.class.getDeclaredField("roles"), 0);
Class<?> returnType = GenericUtil.forMethodReturnType(method, 0);
Class<?> parameterType = GenericUtil.forMethodParameter(method, 0, 0);
```

解析不到具体类型时返回 null。`GenericUtil` 只在首次调用时进入 Spring `ResolvableType`，之后按源/声明类使用 `ClassValue` 缓存类、字段、方法参数和返回值的最终类型；解析失败的 null 也会缓存。类卸载时其缓存可一起回收，测试或动态类替换可调用 `clearCache(Class<?>)` 或 `clearCache()`。

`BaseGeneric`、`GenericClass`、`GenericField`、`GenericMethod` 是旧的链式泛型模型，仍为兼容保留；新外部代码优先用 `GenericUtil`。`GenericClass.newInstance` 同样使用 `ClassValue` 缓存，不阻止类加载器卸载。

<a id="ai-tools-types-annotationutil-与-scanutils"></a>
#### AnnotationUtil 与 ScanUtils

```java
JoinTable table = AnnotationUtil.findAnnotation(User.class, JoinTable.class);
Marker marker = AnnotationUtil.findAnnotation(method, Marker.class, 0); // 第 0 个参数上的注解

Set<Class<?>> services = ScanUtils.scanSubclass(
        "com.example.**.service", BaseService.class, true);
```

`AnnotationUtil` 使用 Spring 合成注解规则；AspectJ 重载用于切面内部。`ScanUtils.scanClass(path, false)` 返回具体类，传 true 返回接口或抽象类；扫描会读取 class 元数据并加载匹配 Class，但不会初始化静态代码。通配路径依赖 Spring resource pattern，库/应用边界上优先传明确根包，避免扫描整个 classpath。

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-tools-serialization"></a>
<!-- source: doc/tools/serialization.md -->
<a id="ai-tools-serialization-序列化元组与扩展-spi"></a>
## 序列化、元组与扩展 SPI

[文档首页](README.md) / [常用工具](tools/README.md)

lang 序列化和框架扩展工具；缓存序列化见缓存专题。

<a id="ai-tools-serialization-本页导航"></a>
### 本页导航

- [序列化、元组与框架扩展](#ai-tools-serialization-序列化元组与框架扩展)
- [Java 序列化](#ai-tools-serialization-java-序列化)
- [元组](#ai-tools-serialization-元组)
- [框架扩展 SPI](#ai-tools-serialization-框架扩展-spi)

<a id="ai-tools-serialization-序列化元组与框架扩展"></a>
### 序列化、元组与框架扩展

<a id="ai-tools-serialization-java-序列化"></a>
#### Java 序列化

```java
byte[] bytes = SerializableUtil.serialize(value);
Object restored = SerializableUtil.unSerialize(bytes);
SerializableType copy = SerializableUtil.clone(value);
```

整个对象图必须实现 `Serializable`。Java 原生序列化通常比专用编码慢、体积大，且反序列化不可信字节存在安全风险；只处理本进程生成且可信的数据，不作为 HTTP、消息队列或跨语言协议。普通克隆使用 `ReflectionUtil.deepClone`。

<a id="ai-tools-serialization-元组"></a>
#### 元组

```java
MutablePair<String, Integer> pair = MutablePair.of("count", 3);
String left = pair.getLeft();

MutableTriple<String, Integer, Boolean> triple = MutableTriple.of("task", 1, true);
```

这些类是轻量位置容器，没有值语义的 equals/hashCode，也没有公开修改器。跨层 API、缓存 key 或领域模型优先定义 record/明确 DTO。

<a id="ai-tools-serialization-框架扩展-spi"></a>
#### 框架扩展 SPI

| 类型 | 用途 | 外部使用建议 |
| --- | --- | --- |
| BaseAnnotationBeanPostProcessor | 基于类/方法注解创建 Spring Advisor | 仅扩展框架 AOP；实现 getAnnotation 和 invoke |
| MethodHandlesUtil | privateLookupIn 和父接口 default/special 方法句柄 | 代理框架内部使用；受 JPMS opens 限制 |
| ProxyUtil | Spring CGLIB 子类代理 | JDK 25 优先接口/JDK Proxy；final 类和模块边界受限 |
| ReflectAsmUtil | 旧反射入口 | 已弃用，转用 ReflectionUtil；clear 是兼容空操作 |
| DateTimeJsonFormat、MoneyJsonFormat、CoinJsonFormat | Jackson serializer/deserializer 工厂 | 通常直接注册 YulinlinSimpModule |
| LongAdderJsonFormat、DoubleAdderJsonFormat | Adder JSON 数值格式 | 通常直接注册 YulinlinSimpModule |
| DateTimeStrJsonSerializer、EnumSerializer、EnumFormat | 可选展示/枚举格式 | 必须显式配置，不会由默认模块自动启用 |
| IEnum | label/value 枚举约定 | ORM EnumCoder 会优先持久化 value |
| CryptoDataResponse | 响应 data 可被安全模块替换的契约 | starter 的 R 已实现；普通项目按需实现 |

---

下一步：返回[常用工具主题目录](tools/README.md)按需选择相关专题。

---

<a id="ai-practice-conventions"></a>
<!-- source: doc/practice/conventions.md -->
<a id="ai-practice-conventions-项目开发规范"></a>
## 项目开发规范

[文档首页](README.md) / [项目实践](practice/README.md)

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
- 默认对所有逃出事务范围的异常回滚，包括受检异常；显式 noRollbackFor 可覆盖普通业务异常。非默认 Spring 传播、隔离、超时、只读或事务管理器配置会报错，详见[注解兼容](#ai-relations-transactions-spring-事务注解兼容)。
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
| 在写 Wrapper 上调用旧 `cache/invalidate` API | 写入不缓存结果，旧命名容易混淆查询策略 | 统一使用 `clearCache(boolean)` |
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

下一步：返回[项目实践主题目录](practice/README.md)按需选择相关专题。

---

<a id="ai-practice-models"></a>
<!-- source: doc/practice/models.md -->
<a id="ai-practice-models-公共实体与页面参数"></a>
## 公共实体与页面参数

[文档首页](README.md) / [项目实践](practice/README.md)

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
| `PageVo<E>` | `common` | 兼容已有业务的分页响应类型，继承 `Page<E>` |
| `Page<E>` | `lang` | ORM 和 Service 共用的分页结果，包含当前页列表、总数和扩展值 |
| `IdPo` | `starter` | Web 接口的单个字符串 ID 入参 |
| `ListPo<E>` | `starter` | Web 接口的通用列表入参 |
| `R<E>` / `ResponseVo<E>` | `starter` | 标准 Web 响应体；新代码使用 `R`，`ResponseVo`仅保留废弃兼容写法 |

这些类型按使用的门面模块引入。只使用 ORM 的项目可直接使用 `PagePo`和 `Page`，不必为了 `IdPo`或 `R`引入 Web Controller。它们也不要求实现 Java `Serializable`，HTTP JSON 仍由 Spring/Jackson 处理。

<a id="ai-practice-models-页面查询对象pagepo--joinwhere"></a>
#### 页面查询对象：`PagePo + @JoinWhere`

页面列表查询推荐为每个业务页面定义一个很薄的 `XxxPo extends PagePo`。父类统一携带分页和排序，子类只声明本页面的业务条件：

```java
package com.example.app.pay.api;

import com.yulinlin.common.domain.po.PagePo;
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
    return R.newInstance(payChannelService.page(po));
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

`PayChannelEntity.class`决定表、返回字段和结果类型，`PayChannelPo`只描述 WHERE、分页和排序输入。查询 PO 不需要 `@JoinTable`，也不应开启自动 Schema。`@JoinWhere`支持的操作符、空值和 AND/OR 精确语义见[查询条件对象](#ai-orm-query-查询条件对象)。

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

成功响应默认 `code=200`、`ok=true`；失败工厂始终设置 `ok=false`。每个新响应都会写入当前 `timestamp`，`crypt`默认 false。旧的 `R.newInstance(...)`和 `ResponseVo<E>`暂时保留二进制/源码兼容，但均已废弃，新业务不要继续使用。

`starter`默认注册最低优先级的异常处理器：参数绑定或 JSON 格式错误返回 `400`；`ApiException`携带 `400–599`标准 HTTP 错误码时使用该状态，其他数值按 `400`处理；`ResponseStatusException`保留 HTTP 状态；未识别异常记录完整服务端日志并返回 `500 + 系统繁忙，请稍后重试`。错误 HTTP 状态和 `R.code`保持一致；业务项目可以提供更高优先级的 `@RestControllerAdvice`覆盖细分规则。不要把 SQL、文件路径、密钥或异常堆栈写进客户端 `msg`。

接口按全局规则需要加密且返回 `R`时，只替换并加密 `data`，随后设置 `crypt=true`；`code`、`ok`、`msg`和 `timestamp`保持明文。`data == null`时跳过加密并保持 `crypt=false`，错误提示因此无需客户端先解密。详细协议见[接口安全](security/README.md)。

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

`IncrementEntity` 的动态表名/列名方式仅为旧代码保留，已经废弃。已有视频记录使用 `EntityCounter.update(VideoEntity.class, videoId).inc(VideoEntity::getViewCount).submit()`；统计明细使用 `EntityCounter.insert(stat).submit()`，非数字字段作为维度、数字字段分别累加，默认一分钟批量插入。不要提前填充统计实体的 ID/时间，以免它们意外成为不同维度。立即写入、类型范围、聚合规则、配置和数据丢失边界见[实体计数器](#ai-write-sync-counter-实体计数器)。

多字段增量也可以新建模型，仅设置主键和本次增量后调用 `EntityCounter.update("mysql", delta).submit()`，或 `EntityCounter.update(delta).execute()` 立即写入。数字正值增加、负值减少，非数字字段忽略，主键只作条件。不要传入查回的完整实体：它不是覆盖更新，已有的非零数字都会再次累加。模型更新不触发 `updateBefore`、自动更新时间或版本校验，完整用例见 [通过模型提交更新增量](#ai-write-sync-counter-通过模型提交更新增量)。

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

下一步：返回[项目实践主题目录](practice/README.md)按需选择相关专题。

---

<a id="ai-practice-service"></a>
<!-- source: doc/practice/service.md -->
<a id="ai-practice-service-通用-service-与树服务"></a>
## 通用 Service 与树服务

[文档首页](README.md) / [项目实践](practice/README.md)

复用 ISuperService/ITreeService，区分 Repository 职责。

<a id="ai-practice-service-本页导航"></a>
### 本页导航

- [通用 Service 接口](#ai-practice-service-通用-service-接口)
- [`ISuperService` 用法](#ai-practice-service-isuperservice-用法)
- [`ITreeService` 用法](#ai-practice-service-itreeservice-用法)
- [与 Repository 如何选择](#ai-practice-service-与-repository-如何选择)

<a id="ai-practice-service-通用-service-接口"></a>
### 通用 Service 接口

`common` 模块通过接口默认方法提供无状态 CRUD 和树服务能力。新项目直接 `implements ISuperService<E>` 或 `implements ITreeService<E>`，不再占用业务 Service 的类继承位。`impl.ServiceImpl/TreeImpl` 与 `impl2` 只作为已废弃兼容层。

| 接口/实现 | 用途 | 关键能力 |
| --- | --- | --- |
| `ISuperService<E>` | 通用 CRUD 契约和默认实现 | 按 ID 查询、新增、更新、删除、保存、分页 |
| `ServiceImpl<E>` | 已废弃兼容类 | 保留旧 `extends ServiceImpl` 写法和 `dataGroup()` 扩展点 |
| `ITreeService<E>` | 树业务契约和默认实现 | 维护父路径、移动子树、删除后代、内存组树 |
| `TreeImpl<E>` | 已废弃兼容类 | 保留旧 `extends TreeImpl` 写法 |

<a id="ai-practice-service-isuperservice-用法"></a>
#### `ISuperService` 用法

```java
package com.example.app.user.service;

import com.example.app.user.domain.UserEntity;
import com.yulinlin.common.service.ISuperService;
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
import com.yulinlin.common.service.ITreeService;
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

下一步：返回[项目实践主题目录](practice/README.md)按需选择相关专题。

---

<a id="ai-practice-crud-example"></a>
<!-- source: doc/practice/crud-example.md -->
<a id="ai-practice-crud-example-完整-crud-分层案例"></a>
## 完整 CRUD 分层案例

[文档首页](README.md) / [项目实践](practice/README.md)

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

import com.yulinlin.common.domain.IdEntity;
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
import com.yulinlin.repository.dao.BaseRepository;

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
import com.yulinlin.security.annotation.ApiCrypto;
import com.yulinlin.starter.domain.IdPo;
import com.yulinlin.starter.domain.R;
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

下一步：返回[项目实践主题目录](practice/README.md)按需选择相关专题。

---

<a id="ai-practice-rbac"></a>
<!-- source: doc/practice/rbac.md -->
<a id="ai-practice-rbac-admin-rbac-与-jwt-登录案例"></a>
## Admin RBAC 与 JWT 登录案例

[文档首页](README.md) / [项目实践](practice/README.md)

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

源码位于 [admin/rbac](../admin/src/main/java/com/yulinlin/admin/rbac)，请求示例位于 [admin/rbac.http](../admin/rbac.http)。案例只有 `rbac_user`、`rbac_role` 两张业务表，使用 JDK 25、MySQL 和纯无状态 `security-jwt`，不保存登录记录，未引入 Spring Security，也不同时引入 Sa-Token。

> 2026-10-21：admin 源码和相关回归用例已迁移到统一 LoginAuthenticator。AdminAuthenticationService 同时实现 LoginAuthenticator<PasswordLogin> 和 UserStore，认证名为 password；登录响应和 JWT 携带 authType。完整扩展接入见[用户模型与认证器](#ai-security-user)。本轮仅修改源码和文档，未编译、未执行测试或数据库联调。

<a id="ai-practice-rbac-启动方式与完整配置"></a>
#### 启动方式与完整配置

在 IDEA 中运行 `AdminApplication`。RBAC 组件和 Repository 默认注册，不需要额外激活 `rbac` profile。案例设置位于 [application.yml](../admin/src/main/resources/application.yml)，数据库连接继续由自己的 `dev` 或 `prod` 环境配置提供。MySQL 数据库本身应提前创建，框架启动扫描负责创建两张表及索引；如果环境配置覆盖了 `schema-packages` 或 Repository 的 `scan-packages`，应确保其扫描范围包含 RBAC 对应包。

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

RBAC 不使用 `@Profile` 条件，登录接口、Service、Repository 和公共鉴权 AOP 随 admin 正常启动。案例默认的 Schema 扫描只包含 RBAC 实体，不会改动旧 `SysUserEntity` 的表；环境配置如果扩大扫描范围，以实际配置为准。案例使用全局默认 group；如果业务同时使用多个 group，应按[多数据源](#ai-datasources-routing)和 [Schema](#ai-datasources-schema) 专题添加明确的 `@JoinSession` 路由和对应扫描。

Admin 默认不提供 CryptoCodec，也不配置设备密钥，框架不接管报文加解密；案例 Controller 的 `@ApiCrypto(false)` 此时不会触发正文处理，可以直接发送普通 JSON。要接入框架加密，按[接口加密](#ai-security-crypto)配置设备密钥（含 `unknown`）和 CBC IV，或提供[自定义 CryptoCodec](#ai-security-crypto-codec)，保持 `crypto.advice-enabled=true`（默认）并启用 `crypto.enabled`，再移除对应 Controller 的 `@ApiCrypto(false)`（或改为 true），即可跟随全局严格加密。无注解接口也参与；保留 false 的接口兼容请求并返回明文。全局 `enabled=false` 仍兼容解密，不是完全关闭；`advice-enabled=false` 才会停用两个 MVC Advice，同时保留 Codec 供手动调用。文件、监控等接口配置排除路径；报文加密不替代 HTTPS。

登录接口每 IP 每分钟最多 10 次，使用现有 `@ApiLimit`。默认按连接地址计数；部署在 Nginx 或网关之后时，把代理地址加入 `yulinlin.security.limit.trusted-proxies`，才会从右往左解析 `X-Forwarded-For` 取得真实客户端 IP，见[自定义 IP 获取](#ai-security-rate-limit-自定义-ip-获取)。框架的[登录防爆破](#ai-security-login-guard)默认开启：同一账号在同一 IP 失败 5 次、或同一 IP 失败 20 次后锁定 15 分钟，`RbacExceptionHandler` 返回 429 和 `Retry-After`。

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

新建用户显式赋值 `ENABLED`。`@JsonValue`/`@JsonCreator` 与 ORM `IEnum` 编码器分别保证 HTTP 和数据库都使用稳定编码；`locked` 是管理员控制的长期状态；连续登录失败触发的是框架[登录防爆破](#ai-security-login-guard)的临时锁定，不会修改这个字段。用户响应同时给出 `status` 和 `statusLabel`，`/rbac/users/statuses` 可用于前端下拉选项。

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

Controller 中的核心代码（PasswordLogin 从 com.yulinlin.security.auth 导入）：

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

本案例密码登录的 authType 固定为 `password`，其他服务端代码可通过 `SecurityUtil.getAuthType()` 读取。Admin 不开放 ID 登录接口，也不接受客户端自报 authType。新架构要求 JWT 包含有效 deviceType/authType；缺少这些字段的旧 Token 需要重新登录。

账号认证和用户加载共用一个业务 Bean，不需要额外注册第二个 UserStore。登录按用户名查询，后续请求始终按 Token 内的稳定用户 ID 查询；修改用户名不会把旧 Token 错当成另一个用户名。原独立 AdminUserStore 已合并，不再保留重复组件。

前端后续请求携带 `Authorization: Bearer <token>`。JWT 按 `yulinlin.security.jwt.ttl` 到期，查询/刷新资料不续期；同一用户可以持有多个 JWT。注销和请求结束都只清理当前线程，客户端应自行删除 Token；再次提交旧 JWT 仍可通过验证，直到过期或用户不允许访问。签名密钥、issuer 等校验配置不变时，重启无需恢复登录记录，未过期 Token 仍可用。后台线程不继承身份。

admin 不声明 `ISecurityManager` Bean，框架自动提供唯一的 JWT 管理器；不再有登录 Store 或按用户撤销 API。需要注销后强制失效、踢人或在线会话管理时，改选 security-sa-token，或实现自己的 ISecurityManager；不能给纯 JWT 加一个 Redis 配置就自动获得有状态能力。选型与扩展见[JWT 与 Sa-Token 对比](#ai-security-modules-jwt-与-sa-token-如何选择)和[自定义实现](#ai-security-extension-接入外部安全框架)。

密码使用 JDK `PBKDF2WithHmacSHA256`，每次生成独立 16 字节随机盐、600000 次迭代和 256 位校验值；通过 `MessageDigest.isEqual` 比较。参数参考 [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)。数据库只保存版本、迭代数、盐和哈希组成的字符串，用户 VO、`IUserDetails` 以及日志不包含密码哈希。登录查库不加 `@JoinCache`，SQL 参数日志也默认关闭。

用户名不存在和密码错误统一提示“用户名或密码错误”，抛出 `LoginException` 并由案例异常处理器返回 HTTP 401。业务请求可携带 code，但本例未接入验证码服务，非空 code 会明确拒绝；验证码不传给框架，业务先完成验证码检查，再调用 login(new PasswordLogin(...))。

案例复用 security 公共鉴权 AOP：三个 Controller 类使用 `@ApiLogin`，登录方法通过 `@ApiPublic` 放行，其他方法默认需要登录；管理方法使用 `@ApiPerm("user:update")` 等权限声明。不再实现 AdminSecurityManager，也不再自建随机 Token、用户权限快照缓存或登录拦截器。

Permission 枚举仍是业务权限字典，角色集合和用户详情按原有规则加载；公共注解使用字符串编码，也可使用业务定义的 public static final String 常量，不能在注解参数中调用枚举 getCode()。权限精确匹配，无角色名自动越权或通配符解释。未登录/Token 失效为 HTTP 401，缺少权限为 HTTP 403；完整规则和 AOP 边界见[接口安全专题](#ai-security-authorization-鉴权声明注解)。Service 仍负责业务事务、内置管理员保护和提交后刷新，不把登录检查加到 ISecurityManager 自己的身份加载路径上。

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

两个业务 Service 直接实现框架的 `ISuperService`，不再是只提供几个自定义方法的普通类，也不继承已经弃用的 ServiceImpl：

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

成功返回 `R<List<String>>`，data 中的 ID 顺序与 items 一致；批量修改/删除返回 `R<Integer>`，表示处理条数。请求明细与返回处理可参考 [rbac.http](../admin/rbac.http)。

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

推荐按 [rbac.http](../admin/rbac.http) 顺序执行：管理员登录 → 创建只读角色 → 创建用户 → 用户登录 → 验证 403 → 修改角色权限 → 用原 Token 验证新增权限 → 停用账号 → 验证原 Token 返回 401。请求文件有演示密码和占位管理员密码，使用前替换；重复创建同名用户或角色会被唯一约束拒绝。

本案例于 2026-10-21 更新为 LoginAuthenticator 统一认证入口，同步迁移相关回归用例源码和 HTTP 请求示例；遵循仓库维护约定，未执行编译、打包、测试或真实 MySQL 联调，不能将提供请求示例视为已经验收通过。

---

下一步：返回[项目实践主题目录](practice/README.md)按需选择相关专题。
