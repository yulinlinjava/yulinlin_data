# yulinlin-data AI 指南：数据源

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「数据源」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [MySQL 接入](#ai-datasources-mysql)
- [SQLite 接入](#ai-datasources-sqlite)
- [自动建表、列类型与索引](#ai-datasources-schema)
- [H2 接入](#ai-datasources-h2)
- [本地数据库选型](#ai-datasources-local-choice)
- [PostgreSQL 接入](#ai-datasources-postgresql)
- [Elasticsearch 接入](#ai-datasources-elasticsearch)
- [多数据源与默认组](#ai-datasources-routing)
- [数据源配置速查](#ai-datasources-config)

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
| Elasticsearch 检索 | starter + elasticsearch；没有事务，在 ORM 事务内直接执行，见 [Elasticsearch](#ai-datasources-elasticsearch) |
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

框架不提供 MongoDB 模块；文档型数据建议使用 PostgreSQL 的 jsonb 整字段存储，见 [PostgreSQL JSON 整字段存储](#ai-datasources-postgresql-json-整字段存储)。

依赖应来自团队制品仓库或同一份源码的发布产物，不假设已发布 Maven Central。同组模块保持相同版本和构建来源。Lombok 示例需要业务项目提供 Lombok 与注解处理；不使用它时手写 getter/setter。

只需要 HTTP 工具时单独引入 http-client，它只依赖 lang、spring-web 和 Jackson，不会带入 ORM 自动配置；core 不依赖 spring-web。只使用公共 JDBC Session 时，数据库模块不强制依赖 common/starter。

---

下一步：返回[快速开始主题目录](../start/README.md)按需选择相关专题。

---

<a id="ai-datasources-mysql"></a>
<!-- source: doc/datasources/mysql.md -->
<a id="ai-datasources-mysql-mysql-接入"></a>
## MySQL 接入

[文档首页](../README.md) / [数据源](../datasources/README.md)

配置 MySQL 数据源和默认会话。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](../operations/sql-log.md)。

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
    <artifactId>yulinlin-starter</artifactId>
    <version>4.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mysql</artifactId>
    <version>4.0</version>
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

正常 Boot 自动配置链下无需框架启用注解。mysql 模块创建 `mysqlSessionFactory` 和 `mysqlSession`，默认 group 为 `mysql`。`schema-mode` 默认 `NONE`，框架不改动库结构；不需要框架管理结构时删除整个 `yulinlin.mysql` 段并由迁移脚本准备表。设为 `CREATE` 后，启动时递归扫描 `schema-packages`，创建缺失的表、普通列和声明索引，并校验已有结构；`VALIDATE` 只校验，缺失直接阻止启动。完整实体与 CRUD 见 [ORM 开发](../orm/README.md)。

同一张表缺失的多列合并为一条 `ALTER TABLE ... ADD COLUMN a, ADD COLUMN b`，不能 INSTANT 加列时也只重建一次表。DDL 需要该表的独占元数据锁；其他会话有未结束事务、长查询或旧实例仍在使用该表时，启动最多等待 `schema-lock-wait-timeout` 秒（默认 10），超时则以“等待表元数据锁超时”中止启动，避免按 MySQL 默认值长时间挂起并阻塞后续访问该表的查询。用 `SHOW PROCESSLIST` 找到持有该表的会话并结束后重启。该设置只作用于结构初始化连接，结束后恢复原值。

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

回归测试见 [MysqlDateCoderTest](../../mysql/src/test/java/com/yulinlin/data/jdbc/mysql/coder/MysqlDateCoderTest.java)：覆盖不同 JVM 时区、Date/DateTime 一致性、字段与条件参数，以及 GMT/UTC/东京连接时区下驱动的文本和二进制编码。测试使用真实 Connector/J 编码器，无需连接业务数据库；完整注册和解码规则见 [JDBC 编解码](../internal/jdbc.md#codec)。

纯日期和纯时间与 H2、PG 统一采用 JDBC 4.2 的 `LocalDate` / `LocalTime`，字段和查询条件都不会先转成 `java.sql.Date` / `java.sql.Time`。例如 `LocalTime.parse("13:14:15.123456")` 可向 `TIME(6)` 列传递完整微秒；普通 `TIME` 默认不保留小数秒。编码器保留 Java 值中的纳秒，MySQL 驱动和列最多处理六位小数秒，最终舍入由驱动配置和列精度决定；若显式设置 `sendFractionalSeconds=false`，驱动仍会去掉小数秒。框架不覆盖这些原生选项，不自动修改列精度，也不修复已丢失的小数秒。

`LocalTime` 表示一天中的时间，不用于映射 MySQL TIME 的负数或超过 24 小时的时长。解码同样接受 `java.sql.Date` / `Time` 值；自定义扩展应接受 `LocalDate` / `LocalTime`，不要把编码值强制转成 `java.sql.Date` / `Time`。[纯日期与时间测试](../../mysql/src/test/java/com/yulinlin/data/jdbc/mysql/coder/MysqlLocalTemporalCoderTest.java) 覆盖字段、条件、`java.sql` 值读取、闰日及驱动文本/二进制编码。

<a id="ai-datasources-mysql-索引选择与-useindex"></a>
### 索引选择与 useIndex

查看自动选择的执行计划可调用 `query.explain()`；查看分页总数的计划使用 `query.explainCount()`。两者返回数据库原生计划行，只执行普通 EXPLAIN，不启用 ANALYZE，详见[查看执行计划](orm.md#ai-orm-query-explain-plan)。

MySQL 模块由数据库优化器自动选择索引。统一查询 API 的 `.useIndex("idx_name")` **只对 H2 生效**；MySQL 接受合法提示并忽略，不生成 `USE INDEX` 或 `FORCE INDEX`，不因调用此方法或提示中的索引不存在而报错。这是框架的兼容策略。

普通查询、分组、分页及派生 count 均遵循这一规则，生成的 SQL 和绑定参数与未指定提示时一致。业务仍需建立合适的索引；`@JoinIndex` 的声明、创建与校验规则不变。非法参数和真实数据库错误仍按原规则处理；完整用法、请求复制及缓存行为见 [H2 索引提示](#ai-datasources-h2-index-hint)。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-sqlite"></a>
<!-- source: doc/datasources/sqlite.md -->
<a id="ai-datasources-sqlite-sqlite-接入"></a>
## SQLite 接入

[文档首页](../README.md) / [数据源](../datasources/README.md)

单文件本地数据库、WAL 和单写约束。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](../operations/sql-log.md)。

<a id="ai-datasources-sqlite-本页导航"></a>
### 本页导航

- [SQLite 接入](#ai-datasources-sqlite-sqlite-接入-1)

<a id="ai-datasources-sqlite-sqlite-接入-1"></a>
### SQLite 接入

仅加入 starter + sqlite，无需数据库服务器、账号或密码：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-starter</artifactId>
    <version>4.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-sqlite</artifactId>
    <version>4.0</version>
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

日期时间沿用 SQLite 的固定 TEXT 适配：Date / DateTime / LocalDateTime 编码为 `yyyy-MM-dd HH:mm:ss`，LocalDate 为 `yyyy-MM-dd`，LocalTime 为 `HH:mm:ss`。Date 按 JVM 默认时区提取本地数字；原生参数绑定的兜底也使用相同格式。该模块保留秒级精度与历史存储格式，不随 MySQL/H2/PG 的原生 Java 时间参数统一而改变；类型契约见 [JDBC 编解码](../internal/jdbc.md#codec)。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-schema"></a>
<!-- source: doc/datasources/schema.md -->
<a id="ai-datasources-schema-自动建表列类型与索引"></a>
## 自动建表、列类型与索引

[文档首页](../README.md) / [数据源](../datasources/README.md)

显式声明结构拥有者，再配置扫描；CRUD 不触发建表。

<a id="ai-datasources-schema-本页导航"></a>
### 本页导航

- [启动扫描与表结构拥有者](#ai-datasources-schema-启动扫描与表结构拥有者)
- [文本列、长度与说明](#ai-datasources-schema-文本列长度与说明)
- [数值列：BigDecimal 与 Money/Coin](#ai-datasources-schema-数值列bigdecimal-与-moneycoin)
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
- core 的 `DateTimeCoder`、JSON 展示，以及 Elasticsearch 的原有时间规则不变。扩展数据库时定义自己的 `CoderManager` 并在内部注册编码器，自行声明工厂时例如传入 `new H2CoderManager()`，参见 [编解码扩展](../internal/jdbc.md#codec)。`SqlParseManager` 仍只负责 SQL 解析，字段编解码沿用 `ICoderManager`。

上述规则优先保证“日期时间数字不变”，不修改 JVM 或数据库时区，也不硬编码加减 8 小时。`DateTime.now()` 仍取 JVM 本地时间。`java.util.Date` 本身只有时间点，没有独立时区，因此这里以 JVM 默认时区解释它；多实例应统一 JVM 时区，且不要在运行中切换，否则同一数据库日期时间还原的 epoch 毫秒数可能不同。无时区列也无法保留夏令时回拨时重复时刻的原始偏移；需要跨时区保留绝对时间点的字段应另行定义存储和编码规则。

手工建成 MySQL `TIMESTAMP`、PostgreSQL/H2 带时区列的字段仍有数据库自身的时区语义，需要数字不变时应使用上表的不带时区列。框架不会自动改列类型，也不修正已有数据；不要直接对整表统一加减 8 小时。core、jdbc 及项目使用的 mysql/postgresql/h2/sqlite 模块必须使用同一版本。

时间字段不接受 `textType` 或 `textLength`；这两个选项只用于真正按文本编解码的字段。

字符串主键未指定长度（`textLength=0`）时统一创建为 `VARCHAR(32)`；显式指定正整数 `textLength` 时按注解生成。长度单位是字符，不是 bit；例如下面表示最多 64 个字符的字符串主键。数据库自身的列长度、主键索引字节数等限制仍然适用，大文本仍禁止作为主键或框架自动索引。

```java
@JoinField(textLength = 64)
@JoinMeta(primaryKey = true)
private String id;
```

MySQL/PostgreSQL/H2 会约束 VARCHAR 长度，SQLite 只保留 `VARCHAR(n)` 声明，不强制字符长度。默认值变更仅影响新建列，不自动缩短已有主键；未显式指定长度时，不校验已有列长度。显式指定长度时按容量兼容：已有列长度大于等于要求即可通过，例如实体要求 32、旧列为 128，无需改表；实体要求 64、旧列只有 32，默认报错，可手动扩容或显式开启下文的 `alter-column-type`。此规则同时适用于字符串主键和普通 VARCHAR 字段；主键约束缺失仍报错，默认不自动修改已有类型。

`description` 最多 1024 个字符。新建表或补充新列时，MySQL 写入列 `COMMENT`，PostgreSQL/H2 执行 `COMMENT ON COLUMN`；SQLite 没有原生列注释，因此只接受该元数据但不落库。已有列不会因为 description 变化而执行 ALTER，注释也不参与兼容性校验。

这些选项只服务于启动 Schema 描述，不改变运行期 SQL 编解码器，也不会在 Java 端截断或校验字符串。MySQL/PostgreSQL/H2 对显式 VARCHAR 长度只检查已有列容量是否足够，实际可写长度由数据库列决定；SQLite 不执行或校验 VARCHAR 长度限制，确需强制长度应使用业务校验或自行添加 CHECK 约束。

SQLite 的整数/布尔值和 `Money`/`Coin` 对应 INTEGER，浮点数对应 REAL，其余默认 TEXT。日期、枚举、BigDecimal、JSON 对象等使用 TEXT；字符串与数字仍由 JDBC 编解码器恢复 Java 字段。日期范围依赖统一、可按字典序排序的固定格式与时区；SQLite 上 TEXT BigDecimal 的字符串比较不等于数值比较，数值范围或统计需要显式 SQL CAST，原因见[数值列](#ai-datasources-schema-数值列bigdecimal-与-moneycoin)。

自动 Schema 默认不会修改已有列类型。时间字段的已有列是 VARCHAR/TEXT 时，会报告类型不兼容；可以先通过数据库迁移脚本转换，或在人工确认格式与数据可转换后按下文显式启用改列。SQLite 的时间仍使用 TEXT，不需要该类型迁移。

启动完成后，CRUD 和自定义 SQL 均不检查或修改 Schema。`BaseRequest.fromClass` 为 null、Object.class 或任意类型都不会触发 DDL；它只影响映射与路由。自定义 SQL 涉及的表若不在扫描实体中，应由迁移脚本或其他初始化流程创建。

<a id="ai-datasources-schema-数值列bigdecimal-与-moneycoin"></a>
### 数值列：BigDecimal 与 Money/Coin

金额和定点数字段自动建成数值列，范围查询、排序和 SUM 按数值计算：

| Java 类型 | MySQL | PostgreSQL | H2 | SQLite |
| --- | --- | --- | --- | --- |
| `BigDecimal` | `DECIMAL(38,10)` | `NUMERIC(38,10)` | `NUMERIC(38,10)` | `TEXT` |
| `BigDecimal` + `@JoinField(precision = p, scale = s)` | `DECIMAL(p,s)` | `NUMERIC(p,s)` | `NUMERIC(p,s)` | `TEXT`（注解不生效） |
| `Money`、`Coin` | `BIGINT` | `BIGINT` | `BIGINT` | `INTEGER` |
| `BigInteger` | `VARCHAR(255)` | `VARCHAR(255)` | `CHARACTER VARYING` | `TEXT` |

```java
@JoinField(precision = 12, scale = 2, description = "订单金额")
private BigDecimal amount;     // DECIMAL(12,2) / NUMERIC(12,2)

private BigDecimal rate;       // 默认 DECIMAL(38,10) / NUMERIC(38,10)

private Money price;           // BIGINT，按分存整数；Coin 按角存
```

- `precision` 取 1～65，`scale` 取 0～30 且不大于 `precision`；只设其中一个时，另一个用默认值（38、10，scale 不超过 precision）。只能用于 `BigDecimal` 字段，不能和 `textType`/`textLength` 同时使用，配置错误在启动时报出。
- 数据库按 `scale` 保存和返回：默认 10 位时 `12.5` 读回为 `12.5000000000`，`scale = 2` 时读回为 `12.50`。金额类字段建议显式写 `scale`。超出位数的小数由数据库四舍五入。
- 显式 `textType` 或 `textLength` 的 BigDecimal 仍按文本建列，需要保留原文本格式时可以这样声明。
- `Money`/`Coin` 编码成整数（分、角），条件参数同样编码，例如 `.gte("price", Money.of(1.99))` 比较的是 `199`。
- SQLite 的 BigDecimal 保持 TEXT：SQLite 没有精确定点数，NUMERIC affinity 会把值转成 8 字节浮点，`12.50` 读回为 `12.5`，超过 15 位有效数字会丢精度。需要按数值比较时在可信 SQL 中显式 `CAST`，或改用 `Money`/`Coin`。

**已有的文本列。** 以前版本把这些类型建成文本列（MySQL `VARCHAR(255)`/`LONGTEXT`，PostgreSQL `VARCHAR`/`TEXT`，H2 `CHARACTER VARYING`，SQLite `TEXT`）。升级后这些老列继续兼容，照常启动和读写，不报类型不一致；但文本列上的范围和排序仍按字符串计算。要迁移成数值列：

- MySQL、PostgreSQL、H2：备份后开启下文的 `alter-column-type`，在 `CREATE` 模式启动时自动改成上表的数值类型，已有数据按数据库规则转换（`'12.50'` → `12.50`，`'1234'` → `1234`）。无法转换的值（空串、非数字文本）会让 DDL 失败并中止启动，不会静默截断；MySQL 要求严格 SQL 模式。H2 的 CLOB 列不能直接转成 BIGINT，需要手动迁移。
- SQLite 不支持改列类型，老列保持 TEXT；需要迁移时手动重建表。

已有的 DECIMAL/NUMERIC 列按定点数识别，不按 precision/scale 校验；H2 上 `Double` 字段对应已有 NUMERIC 列仍兼容。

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
| BigDecimal、Money/Coin 的已有文本列 | 改成数值列（见[数值列](#ai-datasources-schema-数值列bigdecimal-与-moneycoin)）；未开启时按兼容处理，不报错 |
| 同为字符串，显式要求 64，已有 32 | 扩容至 64 |
| 同为字符串，要求 32，已有 128 | 保留 128，不缩短 |
| 未显式指定长度 | 不因默认长度变化而修改旧列长度 |
| 主键缺失或主键标记不一致 | 仍报错，不自动增删主键 |
| SQLite 类型 affinity 不一致 | 明确提示不支持自动改类型，需手动重建表并迁移数据 |

数据库边界：

- MySQL 使用 `MODIFY COLUMN`，读取并保留已有非空、普通字面量默认值、注释，以及仍为文本时的字符集/排序规则；不以注解中的新 description 覆盖已有注释。要求连接启用严格 SQL 模式。含表达式默认值、ON UPDATE、不可见、UNSIGNED/ZEROFILL、ENUM/SET 等复杂属性的待修改列，保守拒绝自动修改。
- PostgreSQL 使用 `ALTER COLUMN TYPE ... USING CAST(...)`；H2 使用 `ALTER COLUMN ... SET DATA TYPE ...`。不主动删除默认值、注释、主键或索引来促成转换；默认值、约束、视图或依赖对象不能适配新类型时停止启动，请手动迁移。
- 三个支持的数据库均拒绝自动修改自增/标识列、生成列、引用外键或被外键引用的列。其他索引与约束交给数据库原生改列语句保留，数据库拒绝时不会自动删约束重试。
- 目标类型沿用现有实体映射，不新增 `columnDefinition` 或任意 `USING` 表达式配置；例如 String 改为 Long 才对应字符串转 BIGINT，BigDecimal 转为 `DECIMAL/NUMERIC(precision, scale)`，`Money`/`Coin` 转为 BIGINT。

转换可能改变数据含义，例如 `"001"` 变成 `1`、小数转整数、时间解析、类型转换后唯一键冲突。需人工确认值域、格式、精度和唯一性，框架不保证无损。不执行同类字符串的长度缩短，但其他类型转换仍可能有精度/值域变化。

所有执行的 DDL 由 Session 先打印完整 SQL；改列失败的异常包含中文说明及对应 SQL，启动中止。大表可能锁表或重写数据，多列/多表修改不保证整体回滚，已经完成的 DDL 可能保留；修复后重新启动会读取实际结构，不做自动补偿。建议在维护窗口执行，完成迁移后关闭此开关。

<a id="ai-datasources-schema-表结构错误排查"></a>
### 表结构错误排查

MySQL、PostgreSQL、H2、SQLite 的结构冲突使用中文提示，列出数据库类型、表/列、原因、实体要求、数据库现有结构及处理方式。例如：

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

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-h2"></a>
<!-- source: doc/datasources/h2.md -->
<a id="ai-datasources-h2-h2-接入"></a>
## H2 接入

[文档首页](../README.md) / [数据源](../datasources/README.md)

配置本地 H2 和连接并发。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](../operations/sql-log.md)。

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
    <artifactId>yulinlin-starter</artifactId>
    <version>4.0</version>
</dependency>
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-h2</artifactId>
    <version>4.0</version>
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

普通字段默认映射为 BOOLEAN、INTEGER、BIGINT、DOUBLE PRECISION、NUMERIC 或 CHARACTER VARYING（BigDecimal 为 `NUMERIC(38,10)`，Money/Coin 为 BIGINT，见[数值列](#ai-datasources-schema-数值列bigdecimal-与-moneycoin)）；日期时间字段使用上文列出的 DATE、TIME、TIMESTAMP，`Date` / `DateTime` / `LocalDateTime` 按无时区时间绑定，其中 `Date` 按 JVM 默认时区提取日期时间数字。枚举、BigInteger、byte[] 与 JSON 对象继续经过公共编码器存为文本；文本数字范围和统计需要显式 CAST。JDBC 模块不做 JSON 路径查询和局部更新，只做整字段编解码；确需路径操作时使用可信的 H2 自定义 SQL，见 [JSON 能力边界](orm.md#ai-orm-raw-sql-json-raw-sql)。

H2 的 DDL 会自动提交，因此启动创建表或索引使用独立直连连接，不会提交业务事务连接；相应地，这些结构变更也不随业务回滚。普通 CRUD、SELECT FOR UPDATE、日期/区间统计使用 H2 专用解析器。

H2 的事务外 batch 默认最多拆成 4 个独立自动提交任务，每 256 行发送一次 executeBatch，部分失败会保留已成功写入。显式事务始终使用单连接，batch 不并行，无需通过 parallel-connections: 1 取得原子性。connection-timeout 是取连接等待时间，lock-timeout 是数据库锁等待时间，都不是 SQL 查询超时。

`Date` 和框架 `DateTime` 的字段值、条件参数都统一编码为 `LocalDateTime`，通过 JDBC `setObject` 绑定无时区 `TIMESTAMP`。读取后，Date 按 JVM 默认时区还原，DateTime 直接保留本地日期时间。不同应用实例仍需统一 JVM 时区；手工创建的 `TIMESTAMP WITH TIME ZONE` 列不适用这套数字保留规则。Date 保留毫秒，DateTime 的小数秒由列精度决定；历史偏移数据不会自动修改。

[H2 日期回归测试](../../h2/src/test/java/com/yulinlin/data/jdbc/h2/coder/H2DateCoderTest.java) 在三个 JVM 时区与三个数据库时区的组合下，执行批量写入、切换数据库时区后按 Date/DateTime 条件查询并解码，同时验证 `TIMESTAMP(6)` 小数秒。测试使用独立 H2 内存库。

纯日期 `LocalDate` 和纯时间 `LocalTime` 也直接通过 JDBC 4.2 绑定 DATE / TIME，与 MySQL、PG 采用相同 Java 参数类型。LocalTime 在编码阶段保留小数秒，最终精度由列定义决定：`TIME(6)` 可保留微秒，`TIME(9)` 可保留纳秒，默认 TIME 的精度为秒，详见 [H2 TIME 类型](https://h2database.github.io/html/datatypes.html#time_type)。解码同样接受 `java.sql.Date` / `Time` 值；框架不自动修改列精度；自定义扩展应接受 `LocalDate` / `LocalTime` 参数。[纯日期与时间回归](../../h2/src/test/java/com/yulinlin/data/jdbc/h2/coder/H2LocalTemporalCoderTest.java) 覆盖默认/MYSQL 模式下的写入、更新、条件查询、闰日、小数秒、舍入和 NULL。

<a id="ai-datasources-h2-文件损坏与版本迁移"></a>
### 文件损坏与版本迁移

框架默认使用 H2 `2.4.240`，包含旧版文件压缩过程中丢失数据块的修复。`2.5.252` 仍存在异常退出恢复后再次崩溃可能丢失已提交数据的问题，修复尚未正式发布。若业务应用用自己的 Spring Boot BOM 管理 H2，检查 `mvn dependency:tree -Dincludes=com.h2database:h2` 和部署包中的驱动版本。继承 Spring Boot 父 POM 的应用可用 `h2.version` 切换版本，仅导入 BOM 的应用可在自身 `dependencyManagement` 显式指定 `com.h2database:h2` 版本。[2.4.240 发布说明](https://github.com/h2database/h2database/releases/tag/version-2.4.240) · [异常重启问题 #4446](https://github.com/h2database/h2database/issues/4446)

如果连接池报空，同时 H2 报 `MVStoreException: File corrupted in chunk`，说明 H2 在打开数据库文件时读到了异常的存储页。库文件已经损坏时，优先从最近一次可用备份恢复。停掉访问该文件的进程，保留原始 `.mv.db`，然后在副本上操作：

1. 副本还能用原版本打开时，用该版本导出 `SCRIPT TO`。打不开时可在副本上尝试 H2 的 `org.h2.tools.Recover`，尽量抢救成 SQL 脚本。
2. 用目标版本创建一个全新的文件库，执行 `RUNSCRIPT FROM`。核对关键表行数、关键记录和最新写入时间，再切换 `yulinlin.h2.file`。

日常把库文件放在本机持久磁盘，单实例保持 `auto-server: false`，正常停止应用并定期用 SQL `BACKUP TO` 或 `SCRIPT TO` 备份。需要复制 `.mv.db` 文件时，先确保库已关闭。严重依赖数据持久性且需要多个应用实例同时写入的场景，可使用 PostgreSQL 或 MySQL。[H2 备份与升级](https://h2database.com/html/tutorial.html#upgrade_backup_restore) · [Recover 工具](https://h2database.com/javadoc/org/h2/tools/Recover.html)

<a id="ai-datasources-h2-index-hint"></a>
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

各行展示不同查询入口，实际按需调用。分页的列表 SQL 和 count SQL 都保留提示；count 不受当前页码和每页条数限制。普通 count 直接生成 `SELECT COUNT(1) AS total FROM 表 USE INDEX (...) WHERE ...`；分组 count 保留子查询，提示仍跟随子查询内的物理表。`explainCount()` 使用同一 SQL，详见[计数与分页总数](orm.md#ai-orm-query-计数与分页总数)。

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
import com.yulinlin.data.common.model.ModelGroupWrapper;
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

需要比较提示前后的计划时，在同一个查询上分别调用 `query.explain()`、`query.useIndex("idx_name").explain()`；分页总数计划使用 `query.explainCount()`。这些入口只执行普通 EXPLAIN，返回原生计划行并绕过查询缓存，详见[查看执行计划](orm.md#ai-orm-query-explain-plan)。

- 第一阶段只支持内置单表 SelectWrapper / GroupWrapper 及其 count，允许明确的表别名和 schema 限定表名；JOIN、原生 SQL、自定义 Wrapper、缺失表名和动态模板表名均不支持提示。原生 SQL 内容不会被自动重写。INSERT / UPDATE / DELETE 不提供此入口。
- 索引名只接受单个标识符：字母或下划线开头，后续可含字母、数字、下划线和 `$`；不接受点号、空白、引号、注释或 SQL 片段。不应直接传入前端提供的索引名。空参数、null、空名称直接报参数错误；重复名称去重，多次调用以最后一次为准。
- 底层入口是 `QueryRequest.newInstance(Model.class, wrapper).useIndex("idx_name")`。提示是请求的不可变选项，不修改共享 Wrapper；两个请求复用同一 Wrapper，不会互相改变索引提示。
- `QueryRequest.copy(newWrapper)` 和过滤器的 `inheritExecutionOptions` 保留提示及其目标表。新请求必须仍指向相同表名及别名，否则明确报错；过滤器原地改表或加 JOIN 也会在执行前被拒绝。过滤器同表替换时继承调用方提示，不能偷偷覆盖调用者的选择。
- 无提示、不同提示使用不同查询/计数缓存键（包括忽略提示的后端）；相同提示和 WHERE 条件的普通 count 仍跨分页复用缓存。事务内继续绕过查询缓存。缓存命中不执行数据库查询，也不会再验证索引存在或产生后端执行事件；验证索引计划时使用 `.cache(false)`。
- H2 的 SQL 日志、执行监听和慢 SQL 监控可看到提示；忽略提示的后端仍展示原有查询。`log-sql-pretty` 只改变日志展示，不删除 JDBC 实际执行 SQL 中的引号或提示。条件仍参数绑定，结果编解码、NULL、SUM/MAX、时间边界和事务资源管理不变。

H2 的 `USE INDEX` 限制候选索引，**不是保证一定使用索引，也不是 MySQL 的 FORCE INDEX**；优化器仍可能选择全表扫描，见 [H2 官方说明](https://h2database.com/html/performance.html)。应在代表性数据上比较参数化 `EXPLAIN ANALYZE` 的实际索引、扫描量和结果一致性，而非承诺固定耗时或提速倍数。该命令会实际执行查询，不应对业务库运行造数或改统计信息的测试脚本。

回归测试：[不可变提示、复制与缓存键](../../core/src/test/java/com/yulinlin/data/core/request/QueryIndexHintTest.java)、[H2 实际查询、分组、分页、count、过滤器与日志](../../h2/src/test/java/com/yulinlin/data/jdbc/h2/H2UseIndexTest.java)。测试使用独立内存数据库，不读取或修改业务数据库；模拟数据不能保证重现业务库的坏执行计划。

计数结果还统一处理 H2 默认大写标识符模式下的 `TOTAL` 标签；它与小写模式都返回框架的 `total` 协议，不改其他查询列名或生成 SQL。在 H2 2.3.232 的独立内存库运行 518,400 行模拟脚本：默认计划扫描 518,401 次，指定项目＋时间索引后扫描 2,929 次，实际匹配 2,880 行；空时间窗分别扫描 518,401 / 1 次。这是该模拟数据的独立观测，不是对业务库的复测或固定性能承诺。自动化回归另外使用 38,400 行模拟数据，核对模型生成 SQL 的指定索引计划、扫描范围及聚合结果一致性，不要求默认优化器一定选错索引。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-local-choice"></a>
<!-- source: doc/datasources/local-choice.md -->
<a id="ai-datasources-local-choice-本地数据库选型"></a>
## 本地数据库选型

[文档首页](../README.md) / [数据源](../datasources/README.md)

先看简要取舍，完整数据与环境见性能报告。

<a id="ai-datasources-local-choice-本页导航"></a>
### 本页导航

- [SQLite/H2 选型](#ai-datasources-local-choice-sqliteh2-选型)

<a id="ai-datasources-local-choice-sqliteh2-选型"></a>
### SQLite/H2 选型

4 个业务线程、每次最多 128 行、总计 10 万行的 JMH 实测中，H2 为 89,401 行/秒，SQLite 为 45,456 行/秒；SQLite 的累计内存分配更低。多线程小批量且吞吐优先选 H2，单文件和写入可排队选 SQLite。测试口径、完整指标、限制和复现命令见[本地数据库性能报告](../operations/local-benchmark.md)。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-postgresql"></a>
<!-- source: doc/datasources/postgresql.md -->
<a id="ai-datasources-postgresql-postgresql-接入"></a>
## PostgreSQL 接入

[文档首页](../README.md) / [数据源](../datasources/README.md)

接入 PostgreSQL、JSON 整字段存储、聚合与真实数据库回归，以及中文全文检索前置配置。

共同规则：[自动建表与索引](#ai-datasources-schema) · [多数据源与默认组](#ai-datasources-routing) · [SQL 与事务日志](../operations/sql-log.md)。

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
    <artifactId>yulinlin-postgresql</artifactId>
    <version>4.0</version>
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

现有编码器可能把枚举、BigDecimal 或对象编码为字符串（BigDecimal 写入自动建表的 `NUMERIC` 列依赖该参数推断类型，见[数值列](#ai-datasources-schema-数值列bigdecimal-与-moneycoin)）；已支持的日期时间类型由 JDBC 编码器以对应类型绑定，`DateTime` / `LocalDateTime` 不依赖 `stringtype=unspecified`。该参数让驱动按目标列或 SQL 上下文推断字符串类型；它不是框架自动添加的参数，也不解决所有类型问题。无明确类型上下文时可在可信 SQL 中显式 CAST，例如 `CAST(#{payload} AS jsonb)`。不要推定原生 enum、UUID、数组、空间类型已有完整专用编解码支持。

漏配该参数时，Map/对象字段写入 json、jsonb 列会报 `column ... is of type jsonb but expression is of type character varying`（SQLState 42804）。框架不会改连接参数，但会在两处提示：`schema-mode` 不为 `NONE` 时，启动建表会检查连接并打印 WARN；执行时遇到这类 42804 错误，ORM 异常信息末尾会附上加 `stringtype=unspecified` 的说明。

标识符采用双引号，schema 限定名按段引用；实际列名应与模型映射一致。普通 CRUD 和实体可复用，原始 MySQL SQL、反引号、函数与 DDL 不会被自动翻译。自动 Schema 不负责序列、自增键、外键、分区表或数据迁移。

JSON 只做整字段编解码、读取和替换；JDBC Wrapper 不解析 `payload->profile->name`，也不自动生成 JSON 查询、类型推断或 `jsonb_set`。路径操作请显式编写参数化原生 SQL，见[JSON 字段与原生 SQL](orm.md#ai-orm-raw-sql-json-raw-sql)。

JDBC 参数统一使用 `setObject`，业务参数不应直接携带 InputStream、bytea/oid 等二进制对象；需要保存时应先由明确的编解码策略转成文本，或把文件放到对象存储后只保存地址。原生布尔列保留 false/NULL；除布尔列外结果大多沿用字符串解码，不能推定 timestamptz 等扩展类型完整往返已验证。

<a id="ai-datasources-postgresql-索引选择与-useindex"></a>
#### 索引选择与 useIndex

查看自动选择的执行计划可调用 `query.explain()`；查看分页总数的计划使用 `query.explainCount()`。两者返回数据库原生计划行，只执行普通 EXPLAIN，不启用 ANALYZE，不依赖 PG 扩展，详见[查看执行计划](orm.md#ai-orm-query-explain-plan)。

PostgreSQL 模块由数据库优化器自动选择索引。统一查询 API 的 `.useIndex("idx_name")` **只对 H2 生效**；PG 接受合法提示并忽略，不因调用此方法或提示中的索引不存在而报错。框架不为此接入 `pg_hint_plan`，也不修改数据库的优化器设置。

普通查询、分组、分页及派生 count 均遵循这一规则，生成的 SQL 和绑定参数与未指定提示时一致。业务仍需建立合适的索引；`@JoinIndex` 的声明、创建与校验规则不变。非法参数和真实数据库错误仍按原规则处理；完整用法、请求复制及缓存行为见 [H2 索引提示](#ai-datasources-h2-index-hint)。

<a id="ai-datasources-postgresql-json-整字段存储"></a>
#### JSON 整字段存储

JSON 数据可存储在 `jsonb`、`json` 或文本列中。Map、List、对象使用 JSON 编解码器，查询读取整个字段，更新替换整个字段。自动 Schema **不自动推断为 jsonb**。

下面是使用手工建表的示例实体，保持 `autoSchema=false`（默认）：

```java
package demo.domain;

import com.yulinlin.data.common.domain.IdEntity;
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
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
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

`payloadData` 按实体映射转换为 `document_data`，Map 由 JSON 编码器序列化。普通整字段参数沿用上文 `stringtype=unspecified` 配置，让 PG 根据目标列推断字符串类型；不自动补 JSON CAST。

整字段更新是**替换**，不是 JSON 合并；读取后修改再写回还需处理并发覆盖，不能把它当成路径原子更新。需要数据库端 JSON 查询、局部更新或特定转换时，使用[参数化原生 SQL 示例](orm.md#ai-orm-raw-sql-json-raw-sql)。PG 本身的 JSON 能力没有被禁用，仅取消 ORM 的自动翻译层。

<a id="ai-datasources-postgresql-日期与聚合"></a>
#### 日期与聚合

`Date` 按 JVM 默认时区转换为当地 `LocalDateTime`；框架 `DateTime` 直接取内部 `LocalDateTime`，`LocalDateTime` 本身原值传递。实体字段和条件参数统一编码为 `LocalDateTime`，经 JDBC `setObject` 绑定。搭配 `timestamp without time zone` 列时保持年月日时分秒及列精度允许的小数秒，不因数据库会话时区改变而额外转换。读取为 Date 时仍按 JVM 默认时区还原，读取为 DateTime 时直接保留本地数字。JVM 时区应保持明确且一致；这不是 `timestamptz` / 跨时区瞬时时间的统一策略，也不会修正历史偏移数据。

[日期编码器测试](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/coder/PostgresqlDateCoderTest.java) 检查字段与条件参数类型、解码及小数秒；[真实 JDBC 测试](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/PostgresqlJdbcIntegrationTest.java) 覆盖三个 JVM 时区与三个数据库会话时区的组合，写入后再次切换数据库时区，验证条件查询和读回数字一致，并验证 DateTime 在 `timestamp(6)` 列的微秒更新与查询。

`LocalDate` / `LocalTime` 与 MySQL、H2 统一，直接作为 JDBC 4.2 原生参数传给驱动，分别绑定 DATE / TIME，不先转成 `java.sql.Date` / `java.sql.Time`；例如闰日 `2000-02-29` 保持日期数字，`13:14:15.123456` 可在 `time(6)` 列往返。最终舍入由驱动和目标列精度决定，不承诺纳秒全部入库。自定义扩展应接受 `LocalDate` / `LocalTime` 编码结果。读取也接受 `java.sql.Date`、`Time`、字符串和 NULL。[纯日期测试](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/coder/PostgresqlLocalDateCoderTest.java) 验证原生字段和条件值、`java.sql` 值解码；上面的真实 JDBC 用例同时覆盖纯日期/时间条件查询。驱动类型映射见 [pgJDBC 日期时间支持](https://jdbc.postgresql.org/documentation/query/#using-java-8-date-and-time-classes)。

数字区间使用 `numeric` 精确取余计算上界，避免 `FLOOR(x / step)` 在高精度边界前先舍入。例如步长为 3，`2.99999999999999999999 → 3`、`3 → 6`、`-3.00000000000000000001 → -3`。步长必须为正整数，NULL 保留；浮点数据自身已有的精度损失不会被修复。日期维度、季度格式、HAVING 和完整边界说明见[统计分析](orm.md#ai-orm-analytics)。

<a id="ai-datasources-postgresql-运行-postgresql-回归测试"></a>
#### 运行 PostgreSQL 回归测试

默认测试包含不需要数据库的解析/日期编码器用例。真实数据库测试须显式提供测试库 URL，否则跳过，不自动连接生产库或安装数据库。真实数据库测试在 PostgreSQL 18 上执行，不代表验证了所有 PG 版本或 pg_jieba 插件。

从仓库根目录运行（需 JDK 25、Maven 及可访问的专用测试库）：

```text
mvn -pl postgresql -am test "-Dtest=Postgresql*Test" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dpg.test.url=jdbc:postgresql://127.0.0.1:5432/orm_test?stringtype=unspecified" "-Dpg.test.user=orm_test"
```

密码由环境变量 `PG_TEST_PASSWORD` 提供，不写入测试代码或命令参数。账号需有连接和创建临时表权限；用例仅创建连接级临时表，读写使用 `pg_temp` 限定名，连接关闭后清理，不创建或删除业务表。完整 CRUD 沿用上文 URL 的字符串类型推断配置。

覆盖入口：[JDBC API 边界](../../jdbc/src/test/java/com/yulinlin/data/jdbc/sql/JdbcJsonBoundaryTest.java)、[整字段编解码](../../jdbc/src/test/java/com/yulinlin/data/jdbc/coder/JdbcJsonColumnCoderTest.java)、[真实 JSON 整字段/原生 SQL](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/PostgresqlJsonStorageIntegrationTest.java)、[真实聚合与高精度边界](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/PostgresqlAggregationIntegrationTest.java)、[日期、布尔值与 JDBC CRUD/回滚](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/PostgresqlJdbcIntegrationTest.java)。最后一项通过 JDBC 连接验证事务回滚，不代替 Spring 事务传播/多数据源事务专项测试。

<a id="ai-datasources-postgresql-postgresql-中文全文检索"></a>
#### PostgreSQL 中文全文检索

全文检索是 PostgreSQL 模块的可选能力，中文分词依赖数据库服务器已安装 `pg_jieba`。框架不会下载或安装 PostgreSQL 扩展二进制；运维先按服务器版本安装插件，再由有权限的账号执行：

```sql
CREATE EXTENSION IF NOT EXISTS pg_jieba;
```

默认索引配置是 `jiebacfg`，查询配置是 `jiebaqry`。只有结构拥有者实体上显式声明 `@JoinField(fullText = true)` 的文本列才生成 GIN 表达式索引。`schema-mode=CREATE` 会创建缺失索引，`VALIDATE` 只校验；初始化遇到配置不存在时会直接说明需要安装/启用 pg_jieba。修改 index-config 会使用新的索引名称创建新索引，旧索引不会自动删除。

`index-config` 同时用于 `to_tsvector`、GIN 索引和 `ts_headline`，不能随意设置为不同分词配置；`query-config` 用于 `websearch_to_tsquery`。`max-words/min-words` 是 PostgreSQL 专属摘要长度；高亮标签、片段数和分隔符来自所有 EntitySession 共用的 `highlight` 配置，并作为 JDBC 参数绑定，不拼接用户输入。默认标记不是 HTML，前端可安全地按 `__HL_START__` / `__HL_END__` 转义后渲染；若改成 `<mark>`，仍须遵循项目的 XSS 输出策略。查询用法见[全文匹配与高亮](orm.md#ai-orm-search-全文匹配与高亮)。

MySQL、SQLite、H2 当前不会创建全文索引：`fullText=true` 被忽略，`match()` 退化为包含式 LIKE，`highlight()` 返回原字段。这保证同一业务调用可以运行，但不代表大表查询具有全文检索性能。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-elasticsearch"></a>
<!-- source: doc/datasources/elasticsearch.md -->
<a id="ai-datasources-elasticsearch-elasticsearch-接入"></a>
## Elasticsearch 接入

[文档首页](../README.md) / [数据源](../datasources/README.md)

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

**不支持分组计数。** `GroupWrapper` 的 count（包括依赖该计数的分组分页入口）明确抛出不支持异常：文档总数、当前返回的桶数都不能代替完整分组数，尤其不能忽略 HAVING。分组列表查询、普通 select、投影、排序和高亮正常支持。复杂分组总数请使用原生聚合并由业务明确精度和分页语义。

[ES 计数回归测试](../../elasticsearch/src/test/java/com/yulinlin/data/elasticsearch/EsCountTest.java)使用真实 Java Client 和内存模拟传输层，覆盖请求解析、公开 Session count/page、计数边界、分片失败、异常传播、缓存、监听和原查询保持；不连接外部 ES，不能替代真实集群与权限配置的集成验证。

<a id="ai-datasources-elasticsearch-查询能力边界"></a>
### 查询能力边界

框架提供普通字段条件与 `and/or/not` 分组，不提供 nested 查询入口。

写入文档、更新脚本参数和查询条件值都先经过框架编码器，与读取时的解码规则一致：`LocalDateTime`、`Date`、`DateTime` 写成 `yyyy-MM-dd HH:mm:ss` 文本（Mapping 为 `keyword`，范围条件按同一格式比较），枚举、`Money`/`Coin` 按编码值存储；普通数字和布尔值原样写入，`inc`/`dec` 脚本和数值聚合不受影响。查询结果按字段列名读回后映射到实体属性，下划线列名（`joined_at` → `joinedAt`）和 `@JoinField(name=...)` 同样适用。按主键更新时，普通字段都会写入；只有显式 `@JoinMeta(rw = false)` 的字段跳过。

ES 不参与 ORM 事务：`@JoinTransaction` 或手动事务回滚时，已经写进 ES 的文档不会撤销。写入后需要立即查到时，由业务按需 refresh 索引。

点路径字段仍作为普通字段解析，例如 `.eq("profile.name", "Alice")` 生成普通 term 条件，不会自动包装为 nested 查询。条件分组只表示布尔组合，不表示数组元素的关联匹配。

确需 nested 查询时，可以使用下文的[原生查询命令](#ai-datasources-elasticsearch-原生查询命令)（经过 ORM 路由和结果编解码），或直接使用 Elasticsearch 原生客户端并自行维护相应 Mapping 和查询语义；自动配置会提供 `ElasticsearchClient`。直接用客户端的调用直接访问 ES，不经过 ORM 的路由、结果编解码或查询缓存，不能假定享有 Wrapper 的执行行为。

<a id="ai-datasources-elasticsearch-native-command"></a>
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

[ES 原生命令测试](../../elasticsearch/src/test/java/com/yulinlin/data/elasticsearch/EsCommandTest.java)同样使用内存模拟传输层，覆盖解析、参数替换、注入防护、三种操作和错误输入。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-routing"></a>
<!-- source: doc/datasources/routing.md -->
<a id="ai-datasources-routing-多数据源与默认组"></a>
## 多数据源与默认组

[文档首页](../README.md) / [数据源](../datasources/README.md)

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

import com.yulinlin.data.jdbc.session.JdbcSession;
import com.yulinlin.data.jdbc.session.JdbcSessionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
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

import com.yulinlin.data.jdbc.session.JdbcSession;
import com.yulinlin.data.jdbc.session.JdbcSessionFactory;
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

使用容器管理的 JdbcSessionFactory：`create(...)` 返回前已初始化编码器、解析器、代理服务、日志、配置、group 和缓存；未引入缓存实现时使用空缓存，不影响启动。RouteSession 注册时只登记节点，不补充或覆盖 Session 配置；过滤器只由 RouteSession 执行。不要把手动 `new JdbcSessionFactory(...)` 当成已完成容器注入的工厂。`create(DataSourceProperties, group)` 会新建池，资源所有者仍须负责关闭，不自动等价于独立 DataSource Bean。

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

路由优先级为：请求显式 group → 方法 `@JoinSession` → Bean 类或 Repository 接口 `@JoinSession` → 模型 `@JoinSession` → 当前普通会话上下文 → 负载均衡默认组。选择方式举例，DemoUser 定义见[最小实体](orm.md#ai-orm-entity)：

```java
ModelSelectWrapper.newInstance("oss", DemoUser.class).selectList();
```

也可在 Spring Service、Repository 接口或其方法上使用 `com.yulinlin.data.core.anno.JoinSession("oss")`，必须通过 Spring Bean 调用。方法注解覆盖类或接口注解，内层调用结束后恢复外层路由；框架默认 LoadBalance Bean 会绑定 YAML，自定义 Bean 应自行配置。

单个可用节点直接返回，但仍检查 cluster、正权重和健康状态；同组多节点继续按权重选择。健康缓存不会把离线默认库悄悄切到另一个组。运行时修改默认组或移除资源应协调在途事务。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。

---

<a id="ai-datasources-config"></a>
<!-- source: doc/datasources/config.md -->
<a id="ai-datasources-config-数据源配置速查"></a>
## 数据源配置速查

[文档首页](../README.md) / [数据源](../datasources/README.md)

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
- 一次 ORM 事务可以访问多个 JDBC 数据源组，每组固定一个 master 节点、一条连接，提交逐个进行（不是两阶段提交）；ES 在事务内直接执行。详细规则见[多数据源事务](relations.md#ai-relations-transactions-多数据源)。
- 未发现会话：检查数据库模块、自动配置 imports、DataSource 候选、Session Bean 和 group。
- 表或字段不存在：核对实际建表、JoinField 映射和实体基类继承字段。
- PostgreSQL 报 MySQL 函数错误：检查是否使用了 mysqlSessionFactory 或原始 MySQL SQL。
- SQLite 原生库在 JDK 25 下可能提示 native-access 警告；部署时按实际环境配置 JVM 原生访问权限，不把警告当成数据库初始化成功的证明。
- H2 表已存在但字段报不兼容：框架不会迁移旧结构，手动迁移后重启或重建 Session；不要直接删除正在使用的 .mv.db 文件。

内部 Session 创建与扩展规则见 [内部维护](../internal/README.md)。

---

下一步：返回[数据源主题目录](../datasources/README.md)按需选择相关专题。
