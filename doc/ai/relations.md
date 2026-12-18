# yulinlin-data AI 指南：关联与事务

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「关联与事务」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [事务与提交后回调](#ai-relations-transactions)
- [关联查询](#ai-relations-query)
- [懒加载与批量预加载](#ai-relations-lazy)
- [代理自动更新](#ai-relations-auto-update)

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

<a id="ai-relations-transactions"></a>
<!-- source: doc/relations/transactions.md -->
<a id="ai-relations-transactions-事务与提交后回调"></a>
## 事务与提交后回调

[文档首页](../README.md) / [关联与事务](../relations/README.md)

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
- [使用边界](#ai-relations-transactions-使用边界)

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
| 不传超时 | 不设置查询超时 |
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

<a id="ai-relations-transactions-spring-transactional"></a>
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

无外层事务时，普通 JDBC 写请求自动包一层事务；`.batch()` 走独立自动提交路径，等待全部已派发任务结束，任一失败就抛异常，已成功数据保留并清理相关缓存。事务内的 `.batch()` 自动使用本事务单连接 JDBC batch，不并行、不独立提交。详见[批量写入](write-sync.md#ai-write-sync-batch)。

当前 ES 保留普通 CRUD 路径，不提供 ORM 物理事务；在事务内访问不登记、立即执行，事务回滚不会撤销这些写入。

<a id="ai-relations-transactions-排查事务是否提交"></a>
#### 排查事务是否提交

开启 `yulinlin.data.transaction-log: true`，默认关闭。嵌套保存点沿用外层事务 ID；SQL 成功或内层成功不等于物理提交，以最外层 JDBC commit/rollback 结果为准。独立批量写入和事务外查询显示 `事务ID=none`，不会伪造整体事务 ID。详见[事务诊断日志](../operations/sql-log.md#事务诊断日志)。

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

Wrapper、Repository、注解和 callback 都通过 RouteSession。具体 Session 的 startTransaction/commitTransaction/rollbackTransaction、保存点方法是底层资源接口，不用于业务手动组合。业务代码统一使用 transaction 回调。

同一线程不得混用不同 RouteSession 的事务。一次事务可以跨多个数据源组（每组固定一个 master 节点），但不可跨线程；不提供分布式事务、XA 或自动重试，多数据源提交是逐个进行的，见「多数据源」。

<a id="ai-relations-transactions-使用边界"></a>
#### 使用边界

- 不要注册 Spring 事务管理器、`@EnableTransactionManagement` 或额外事务拦截器；`@Transactional` 由 ORM 处理。
- 捕获内层事务的异常后，外层事务可以继续；需要整体回滚时继续向外抛异常，或显式标记外层 rollback-only。
- 需要整批成功或全回滚时，把 batch 包进 transaction；仅把 parallel-connections 设为 1 不会使事务外 batch 变成原子事务。
- 自定义 Session 只有真正实现物理事务时才能声明 supportsTransactions；需要嵌套还必须实现保存点。ES 普通 CRUD 不受此限制。

---

下一步：返回[关联与事务主题目录](../relations/README.md)。

---

<a id="ai-relations-query"></a>
<!-- source: doc/relations/query.md -->
<a id="ai-relations-query-关联查询"></a>
## 关联查询

[文档首页](../README.md) / [关联与事务](../relations/README.md)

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

ORM 查询得到的模型统一由 EntityProxyFactory 增强。一个实体最多只有一层代理；同一拦截器处理 JoinLazy getter 与持久化 setter，不叠加多层代理。自己 new 出来的对象需要时调用 `RouteSession.getLazyProxy(...)` 或 `getSyncProxy(...)`。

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

下一步：返回[关联与事务主题目录](../relations/README.md)按需选择相关专题。

---

<a id="ai-relations-lazy"></a>
<!-- source: doc/relations/lazy.md -->
<a id="ai-relations-lazy-懒加载与批量预加载"></a>
## 懒加载与批量预加载

[文档首页](../README.md) / [关联与事务](../relations/README.md)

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

也可在 Spring Service public 方法上用 JoinTransaction，经代理调用。业务事务统一通过 RouteSession 开启，事务注解也接入同一入口。具体 JdbcSession 只处理自己的连接资源，不反向调用管理器或独立创建业务上下文；关联查询与代理写回均通过 RouteSession 解析来源组和执行。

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

下一步：返回[关联与事务主题目录](../relations/README.md)按需选择相关专题。

---

<a id="ai-relations-auto-update"></a>
<!-- source: doc/relations/auto-update.md -->
<a id="ai-relations-auto-update-代理自动更新"></a>
## 代理自动更新

[文档首页](../README.md) / [关联与事务](../relations/README.md)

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

`@JoinSync` 只开启当前调用作用域的自动更新，不创建事务；需配合 `@Transactional`、`@JoinTransaction` 或 `RouteSession.transaction(...)`。它只能标在方法或类上，不能标在字段上。

在 Spring 项目中，推荐把 `@Transactional` 和 `@JoinSync` 一起放在 Service 的 public 业务方法上，让查询、setter 修改与提交共享同一个边界。Repository 保持查询声明，通常只配置 `@JoinCache` 和必要的 `@JoinSession`。Repository 方法也可用 `@JoinSync` 精确指定该查询返回代理，但后续 setter 必须仍位于外层 Service 的活动事务内；不建议把它当作默认分层方式。代理对象不能在创建它的事务结束后继续自动更新。只读 Service 不需要 `@JoinSync`。Repository 完整示例见[ORM 开发](orm.md#ai-orm-repository-service-与-repository-的职责边界)。

主对象的关联查询继承相同策略。懒字段首次 getter 得到的实体或集合元素也是同一层代理，因此在原事务内调用关联实体 setter 同样会写回对应表。

通常直接使用 `.autoUpdate()` 或 `@JoinSync`；只有自己 new 出来的对象才需要调用 `RouteSession.getSyncProxy(...)`。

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

实现职责与验证范围在 [内部维护](../internal/README.md)，不要把历史测试记录解释成当前全部业务示例已运行。

---

下一步：返回[关联与事务主题目录](../relations/README.md)按需选择相关专题。
