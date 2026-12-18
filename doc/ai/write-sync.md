# yulinlin-data AI 指南：批量与同步

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「批量与同步」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [增量同步](#ai-write-sync-incremental)
- [人工全量同步与续传](#ai-write-sync-full)
- [批量与多连接写入](#ai-write-sync-batch)
- [EntityCounter 聚合插入与更新](#ai-write-sync-counter)
- [延迟写队列](#ai-write-sync-queue)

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

<a id="ai-write-sync-incremental"></a>
<!-- source: doc/write-sync/incremental.md -->
<a id="ai-write-sync-incremental-增量同步"></a>
## 增量同步

[文档首页](../README.md) / [批量与同步](../write-sync/README.md)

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
    <artifactId>yulinlin-data-sync</artifactId>
    <version>4.0</version>
</dependency>
```

先按[多数据源注册](datasources.md#ai-datasources-routing)配置 MySQL、PostgreSQL 两个数据源。`source` / `target` 是框架注册的 **group**，不是 Spring DataSource Bean 名；规则内未注册组会阻止同步模块启动。业务表需通过原有 Schema 配置或迁移脚本准备；全量 API 只自动创建自身的进度表。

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

通过注入 `com.yulinlin.data.sync.SyncManager` 查看状态，不提供管理页面或 HTTP 管理端点：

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

模块回归位于 data-sync/src/test/java；[事务范围测试](../../data-sync/src/test/java/com/yulinlin/data/sync/SyncTransactionScopeTest.java)覆盖嵌套回滚、提交后入队、独立写入及查询/写入拦截分离。内存回归不等于真实 MySQL/PostgreSQL 服务端组合验证。

---

下一步：返回[批量与同步主题目录](../write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-full"></a>
<!-- source: doc/write-sync/full.md -->
<a id="ai-write-sync-full-人工全量同步与续传"></a>
## 人工全量同步与续传

[文档首页](../README.md) / [批量与同步](../write-sync/README.md)

全量由人工调用，基于主键进度续传；操作前必须业务停写。

前置配置与失败恢复见[增量同步](#ai-write-sync-incremental)。这里是人工全量，不是业务持续写入期间的无缝快照同步。

<a id="ai-write-sync-full-本页导航"></a>
### 本页导航

- [全量 API：自动读取主键进度](#ai-write-sync-full-全量-api自动读取主键进度)
- [人工全量流程：业务停写，内部暂停增量](#ai-write-sync-full-人工全量流程业务停写内部暂停增量)

<a id="ai-write-sync-full-全量-api自动读取主键进度"></a>
### 全量 API：自动读取主键进度

完成下面的停写、排空步骤后，注入 `com.yulinlin.data.sync.DataSyncClient` 调用；无需自己查询最后一条记录或记录主键。人工 API 不要求实体命中增量 `entities`，调用方显式传入实体类，并自行确认权限和迁移范围：

```java
import com.yulinlin.data.sync.DataSyncClient;
import com.yulinlin.data.sync.SyncResult;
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

框架不在启动时自动全量，全量只通过人工全量 API 触发。`full-batch-size` 是人工全量 API 每批读取/提交的数量。

---

下一步：返回[批量与同步主题目录](../write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-batch"></a>
<!-- source: doc/write-sync/batch.md -->
<a id="ai-write-sync-batch-批量与多连接写入"></a>
## 批量与多连接写入

[文档首页](../README.md) / [批量与同步](../write-sync/README.md)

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

下一步：返回[批量与同步主题目录](../write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-counter"></a>
<!-- source: doc/write-sync/counter.md -->
<a id="ai-write-sync-counter-entitycounter-聚合插入与更新"></a>
## EntityCounter 聚合插入与更新

[文档首页](../README.md) / [批量与同步](../write-sync/README.md)

点击量自增、模型增量和按非数字维度聚合插入。

<a id="ai-write-sync-counter-本页导航"></a>
### 本页导航

- [实体计数器](#ai-write-sync-counter-实体计数器)
- [通过模型提交更新增量](#ai-write-sync-counter-通过模型提交更新增量)
- [按维度聚合插入统计数据](#ai-write-sync-counter-按维度聚合插入统计数据)

<a id="ai-write-sync-counter-实体计数器"></a>
### 实体计数器

`common` 的 `EntityCounter` 面向播放量、点击量、热度等数值累加。`update(...)` 表示按主键更新已有记录，`insert(entity)` 表示按维度聚合插入新记录；`execute()` 立即执行，`submit()` 交给后台聚合。一次更新 Builder 只描述一行，但同一行可以同时修改多个字段：

```java
import com.yulinlin.data.common.model.EntityCounter;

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

数量支持 `Byte/Short/Integer/Long/Float/Double`、`BigInteger/BigDecimal`、`AtomicInteger/AtomicLong/LongAdder/DoubleAdder`，不接受 null、NaN、无穷大或未支持的自定义 Number 类型。链式调用时立即读取数字快照，之后修改原子类不会改变已记录增量。内部统一使用 BigDecimal 精确聚合，不受 long 范围限制；正负增量抵消为零时不生成该字段更新。浮点数已有的运算误差不会自动修复，精确小数建议 `new BigDecimal("0.1")`。最终写入仍受数据库列类型、范围和精度约束，不会自动修改表结构。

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

只需要设置主键和本次的数字增量，不必逐个调用 `inc/dec`；也可以继续用链式 API。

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
- SQL 更新字段必须是支持算术运算的数据库数字列。MySQL/PostgreSQL/H2 自动建表已把 BigDecimal 建成 DECIMAL/NUMERIC、Money/Coin 建成整数列；BigInteger、SQLite 的 BigDecimal 和以前版本建的老文本列仍是 TEXT/VARCHAR，尤其 PostgreSQL，需要先迁移为数值列（可用 `alter-column-type`，见[数值列](datasources.md#ai-datasources-schema-数值列bigdecimal-与-moneycoin)），本功能不自动改列。最终数值范围/精度由数据库决定；列值为 NULL 时也不自动补零。
- 模型和链式计数更新共享刷新间隔、阈值、缓存策略和失败恢复机制；`execute()` 可加入当前事务，`submit()` 必须在事务外调用。进程内聚合不是可靠消息队列。

<a id="ai-write-sync-counter-按维度聚合插入统计数据"></a>
#### 按维度聚合插入统计数据

`EntityCounter.insert(entity)` 不要求数据库中已有记录。它读取提交对象：全部非空数字字段分别求和，全部非空非数字字段的 `toString()` 作为维度；时间也作为维度，不截断为分钟。`null` 忽略，`0` 仍是有效数字，`false` 是维度。`@JoinWhere` 只影响查询条件，不控制这里的分组。

```java
import com.yulinlin.data.common.domain.SuperEntity;
import com.yulinlin.data.common.model.EntityCounter;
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

下一步：返回[批量与同步主题目录](../write-sync/README.md)按需选择相关专题。

---

<a id="ai-write-sync-queue"></a>
<!-- source: doc/write-sync/queue.md -->
<a id="ai-write-sync-queue-延迟写队列"></a>
## 延迟写队列

[文档首页](../README.md) / [批量与同步](../write-sync/README.md)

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

下一步：返回[批量与同步主题目录](../write-sync/README.md)按需选择相关专题。
