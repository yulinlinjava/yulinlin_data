# yulinlin-data AI 指南：接口安全

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「接口安全」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上，暂不支持 Boot 4）、制品 3.0。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [安全模块选型](#ai-security-modules)
- [原生配置与统一策略](#ai-security-native-config)
- [接口加密与前端对接](#ai-security-crypto)
- [自定义接口加解密](#ai-security-crypto-codec)
- [限流与 IP 黑名单](#ai-security-rate-limit)
- [行为风控与异步存储](#ai-security-risk)
- [用户模型与安全管理器](#ai-security-user)
- [登录防爆破](#ai-security-login-guard)
- [无状态 JWT 登录](#ai-security-jwt)
- [JWT 防盗用：环境绑定、Cookie 与 refresh 轮换](#ai-security-jwt-hardening)
- [自定义 Token 生成与解析](#ai-security-token-codec)
- [自定义安全实现与拦截器](#ai-security-extension)
- [登录上下文生命周期](#ai-security-context)
- [登录、角色与权限注解](#ai-security-authorization)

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
- 环境绑定、Cookie、refresh 轮换默认全部关闭，按 deviceType 分端开启，见[JWT 防盗用](#ai-security-jwt-hardening)。开启国家绑定**必须**注册 `CountryResolver` Bean 或配置 `binding.country-header`，**禁止**在框架内硬编码某个 IP 库服务。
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
- 详见[限流与 IP 黑名单](#ai-security-rate-limit-client-ip)。

<a id="ai-start-ai-rules-登录防爆破"></a>
### 登录防爆破

- 默认开启，作用于所有 `login(LoginRequest)`，`UserIdLogin` 除外：同一账号 + IP 失败 5 次、同一 IP 失败 20 次，锁定 15 分钟。配置在 `yulinlin.security.login-guard.*`。
- 认证器只需抛 `LoginException` 或返回 null 表示拒绝；**不要**在认证器里自己写失败计数。基础设施异常不计数。
- 锁定时抛 `LoginLockedException`（`LoginException` 的子类），Web 层应返回 429 和 `Retry-After`。
- 自定义登录参数（短信、邮箱等）**必须**重写 `principal()` 返回手机号或邮箱，否则只按 IP 计数；`principal()` **不能**返回凭证。
- 默认计数在单机内存；多实例需要严格共享时提供 `LoginAttemptGuard` Bean。详见[登录防爆破](#ai-security-login-guard)。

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
| 用户登录与请求身份恢复 | security-jwt（无状态），自动依赖 security；业务提供 UserStore。有状态登录自定义 ISecurityManager，见[安全选型与扩展](#ai-security-modules-jwt-与有状态登录) |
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

<a id="ai-security-modules"></a>
<!-- source: doc/security/modules.md -->
<a id="ai-security-modules-安全模块选型"></a>
## 安全模块选型

[文档首页](../README.md) / [接口安全](../security/README.md)

按业务需要选择模块，登录和鉴权统一使用框架公开 API。

<a id="ai-security-modules-本页导航"></a>
### 本页导航

- [引入模块](#ai-security-modules-引入模块)
- [JWT 与有状态登录](#ai-security-modules-jwt-与有状态登录)

<a id="ai-security-modules-引入模块"></a>
### 引入模块

框架只内置一种登录实现 `security-jwt`，它已经包含公共 `security` 的能力。有状态会话或其他认证体系通过自定义 `ISecurityManager` 接入。

统一业务接口不等于屏蔽原生框架能力。配置归属、冲突规则及可复制的 YAML/Bean 案例见[原生配置与统一策略](#ai-security-native-config)。

注册多个 `ISecurityManager`，启动直接失败，不能用 `@Primary` 绕过。会话管理器 `LoginSessionManager` 也只允许一个。

| 业务需要 | 引入的制品 | 接入要求 |
| --- | --- | --- |
| 仅加密、限流或权限注解 | `security` | 不要求实现登录；未登录用户不能访问受保护方法 |
| 无状态 Token 登录 | `security-jwt` | 配置签名密钥，提供 UserStore 和所需 LoginAuthenticator |
| 有状态登录或完全自定义实现（含 Sa-Token、Spring Security、OAuth2 / SSO） | `security` | 提供 ISecurityManager，按需提供 LoginInterceptor，见[自定义安全实现](#ai-security-extension) |

仅使用公共能力时：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-security</artifactId>
    <version>4.0</version>
</dependency>
```

需要登录时，将 artifactId 换成对应模块即可。公共安全能力不要求引入 ORM 或数据库驱动。

公开使用规则：

- 登录统一调用 `SecurityUtil.login(LoginRequest)`，也可注入 `ISecurityManager`。
- 密码、密钥、自定义认证分别提供 `LoginAuthenticator<T>` Bean；`UserStore` 按用户 ID 加载用户。
- 可信业务按 ID 登录使用 `UserIdLogin`，不能直接接受客户端任意用户 ID。
- [登录防爆破](#ai-security-login-guard)默认开启，失败过多临时锁定并抛出 `LoginLockedException`；自定义登录参数重写 `principal()` 才能按账号计数。
- 限流、黑名单和登录防爆破共用 `IpResolver`；部署在 Nginx 或网关之后必须配置 `yulinlin.security.limit.trusted-proxies`，见[自定义 IP 获取](#ai-security-rate-limit-client-ip)。
- 自定义 `LoginInterceptor` Bean 会自动替换默认拦截器，不需要额外启用开关或重复注册。
- 没有自定义 CryptoCodec 且不配置设备密钥时，不处理接口加解密；登录、权限和限流仍可单独使用。自定义实现不要求 AES 密钥，详见[加密扩展](#ai-security-crypto-codec)。
- 存在 Codec 时无注解接口也参与全局加解密；ApiCrypto(false) 仅使该接口兼容请求、返回明文。要完全跳过，配置 exclude-paths，见[规则表](#ai-security-crypto-接口注解)。

<a id="ai-security-modules-jwt-与有状态登录"></a>
### JWT 与有状态登录

| 能力 | security-jwt（内置） | 自定义有状态实现 |
| --- | --- | --- |
| 登录状态 | 无状态，不保存登录记录 | 由实现保存登录记录 |
| 登录调用 | `login(PasswordLogin / ApiKeyLogin / UserIdLogin / 自定义参数)` | 相同 |
| 注销 | 清理当前身份，客户端删除 Token；旧 Token 本身不会因此失效 | 可以使当前凭证立即失效 |
| 应用重启 | 密钥和校验配置不变、用户有效且 Token 未过期时仍可用 | 取决于实现的存储 |
| 停用或删除用户 | UserStore 拒绝加载后阻止后续访问 | 相同 |
| 修改密码或业务密钥 | 不自动撤销已签发 Token | 由实现决定 |
| 会话查询、踢人、数量限制 | 不支持 | 提供 `LoginSessionManager` |
| 多实例部署 | 各实例使用一致的签名配置和用户数据 | 各实例需要共享登录状态 |

只需要简单 Token 登录选 JWT。需要注销即失效、踢人、会话查询及数量限制时，实现 `ISecurityManager` 和 `LoginSessionManager`，见[自定义安全实现](#ai-security-extension-自定义有状态登录)和[会话管理](#ai-security-user-session-management)。

JWT 用户重新启用后，其尚未过期的旧 Token 可能继续使用。删除用户后不要复用旧 userId。

---

下一步：[用户模型与登录接口](#ai-security-user)。

---

<a id="ai-security-native-config"></a>
<!-- source: doc/security/native-config.md -->
<a id="ai-security-native-config-原生配置与统一策略"></a>
## 原生配置与统一策略

[文档首页](../README.md) / [接口安全](../security/README.md)

统一业务接口和少量跨实现策略，不重新包装第三方框架的全部配置。项目使用内置 `security-jwt`，或自定义 `ISecurityManager`。

<a id="ai-security-native-config-本页导航"></a>
### 本页导航

- [配置归属](#ai-security-native-config-配置归属)
- [冲突与关闭行为](#ai-security-native-config-冲突与关闭行为)
- [扩展点与验证边界](#ai-security-native-config-扩展点与验证边界)

<a id="ai-security-native-config-配置归属"></a>
### 配置归属

| 内容 | 配置或扩展入口 |
| --- | --- |
| 是否提供统一会话管理、登录会话数量上限、查询分页 | `yulinlin.security.session.*` |
| 默认 Token 请求头与前缀 | `yulinlin.security.auth.token-header` / `token-prefix`；详见[适用范围](#ai-security-context-token-header) |
| 当前 JWT 的密钥、签发者、固定有效期 | `yulinlin.security.jwt.*`；完整替换协议使用 `JwtTokenCodec` |
| 自定义实现接入的外部框架（Sa-Token、Spring Security 等） | 使用该框架自己的配置，框架不代理 |

不增加通用 `csrf-enabled` 等配置去代理原生框架。原生配置保留各自语义，不保证不同框架的超时、会话排序或分布式能力相同。

<a id="ai-security-native-config-冲突与关闭行为"></a>
### 冲突与关闭行为

| 情况 | 启动行为 |
| --- | --- |
| 注册多个 `ISecurityManager` | 报错，不能用 `@Primary` 混用 |
| JWT 显式 `session.enabled=true` | 报错；默认不参与统一管理 |

自定义有状态实现要完全交由原生框架管理数量，可配置：

```yaml
yulinlin:
  security:
    session:
      enabled: false
```

关闭后 `SecurityUtil.sessions()` 不提供管理入口，不接管数量上限，仍保留认证、会话原生过期和业务安全配置。

JWT 继续使用 [JWT 配置](#ai-security-jwt) 和 [JwtTokenCodec](#ai-security-token-codec)。自定义 Codec 时默认 Codec 退让，不强制提供它的签名密钥；不会额外创建有状态会话。

<a id="ai-security-native-config-扩展点与验证边界"></a>
### 扩展点与验证边界

- `LoginSessionManager` 只替换查询、计数和踢人；不会替换实际认证存储或取消统一数量策略。
- 自定义 `ISecurityManager` 时内置 JWT 整体退让；业务负责完整认证生命周期。
- 启动检查只覆盖配置属性。不要在运行时或单次原生登录参数中重新覆盖已归属统一策略的字段；任意用户代码的行为不可能由启动检查穷尽证明。

业务调用 `LoginSessionManager.countSessions(userId)`、`kickoutSession(userId, sessionId, reason)`、`kickoutAll(userId, reason)` 不需要知道底层实现。对外 `sessionId` 是管理标识，不是登录凭证。管理接口的授权和审计由业务负责；能力差异和全局列表支持以 `capabilities()` 为准。

---

下一步：[统一会话管理](#ai-security-user-session-management)、[自定义安全实现](#ai-security-extension)。

---

<a id="ai-security-crypto"></a>
<!-- source: doc/security/crypto.md -->
<a id="ai-security-crypto-接口加密与前端对接"></a>
## 接口加密与前端对接

[文档首页](../README.md) / [接口安全](../security/README.md)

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

Advice 启用且存在 Codec 时，`enabled=false` 是兼容模式，明文和密文请求都能处理；此时 `@ApiCrypto(true)` 也不拒绝明文请求，响应也不会加密。要保留 Codec 但完全停用框架的 MVC 自动加解密，设置 `advice-enabled=false`；只排除部分接口时使用 `exclude-paths`。`@ApiCrypto(true)` 不能重新开启已停用的 Advice，业务自行注册的处理逻辑仍由业务管理。

```yaml
yulinlin:
  security:
    crypto:
      advice-enabled: false
```

关闭后请同步调整客户端或由业务接管报文处理；框架不会再自动解开旧客户端发送的密文。该开关不改变 HTTPS、鉴权和限流配置。

类标注 `@ApiCrypto(false)` 时，该类未单独标注的方法也采用兼容请求、明文响应；方法可用 `@ApiCrypto(true)` 恢复全局严格行为，但不能覆盖全局 `enabled=false`。排除路径优先于所有注解。

**没有注解不表示跳过处理。** 已配置密钥或自定义 Codec 时，开启全局加密后，无注解的接口也要求密文并加密返回。客户端还没接入加密时可先设置 `enabled=false`，或对明确需要明文返回的接口添加 `@ApiCrypto(false)`；文件、监控及第三方回调等不走该协议的路径要加入排除列表。

业务 JSON 接口推荐统一使用 `@PostMapping + @RequestBody`。接口加密只处理 body，不加密 query 参数和 path 变量。

```java
package demo.api;

import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.starter.domain.R;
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

文件上传、文件下载、视频流、SSE、WebSocket、静态资源、健康检查及不使用此加密协议的第三方回调，应将实际路径加入排除列表。无注解的接口同样会被处理；`@ApiCrypto(false)` 也不是文件接口的完整排除方式，因为它仍会尝试解密非 JSON 正文。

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
import com.yulinlin.data.security.crypto.CryptoCodec;
import com.yulinlin.data.security.crypto.CryptoContext;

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

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-crypto-codec"></a>
<!-- source: doc/security/crypto-codec.md -->
<a id="ai-security-crypto-codec-自定义接口加解密"></a>
## 自定义接口加解密

[文档首页](../README.md) / [接口安全](../security/README.md)

提供一个 CryptoCodec Bean，即可替换接口加密和解密，无需修改 Controller，也无需配置框架的 AES 密钥。

<a id="ai-security-crypto-codec-公开接口"></a>
### 公开接口

```java
package com.yulinlin.data.security.crypto;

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
import com.yulinlin.data.security.crypto.CryptoCodec;
import com.yulinlin.data.security.crypto.CryptoContext;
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
- encrypt 必须返回非空且非纯空白的密文；decrypt 不得返回 null。解密失败返回 HTTP 400，不会降级成明文；加密失败不返回未加密数据。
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

[文档首页](../README.md) / [接口安全](../security/README.md)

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
import com.yulinlin.data.security.annotation.ApiLimit;
import com.yulinlin.data.security.limit.LimitBy;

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

超限时拦截器抛出 `com.yulinlin.data.security.limit.ApiLimitException`，不写响应体、不提交响应，Controller 不会执行。异常继承 ResponseStatusException，默认 HTTP 429，携带 Retry-After 响应头。业务方可通过 @ExceptionHandler 自己决定提示文案、返回结构和状态码。异常提供 getCount()、getInterval()、getBy() 和 getRetryAfterSeconds()；重试时间为距离本窗口结束的秒数，向上取整且至少为 1。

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
import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.security.limit.ApiLimitException;
import com.yulinlin.data.security.limit.IpBlockedException;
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
import com.yulinlin.data.security.limit.IpBlacklist;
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

没有业务 Bean 时，框架注册默认空实现并放行所有 IP。命中黑名单时拦截器抛出 `com.yulinlin.data.security.limit.IpBlockedException`，不写响应体、不设置状态码、不提交响应，也不进入 Controller 或消耗限流额度。异常继承 `ResponseStatusException`，默认 HTTP `403`，通过 `getIp()` 提供本次被拒绝的地址。黑名单检查对所有 Controller 生效，不要求存在 `@ApiLimit`，并且先于 `OPTIONS` 放行判断。

业务方使用上面的 `@ExceptionHandler(IpBlockedException.class)` 自定义状态码、返回结构及提示文案；是否明文响应也由业务处理器及加密配置决定。未自定义时由已有的 starter 异常处理器或 Spring MVC 默认异常处理机制处理 `403`，拦截器不返回固定 JSON；需要固定错误结构时由业务异常处理器提供。

`isBlocked` 会在每次业务请求进入 Controller 前执行，应使用快速查询，避免同步慢 SQL。可使用业务缓存，或将数据库黑名单定时加载到本地。拉黑、解除、过期时间、CIDR 规则和管理接口都属于业务实现；框架传入 `IpResolver` 解析的地址。实现抛出的异常不会被静默当作放行，避免安全检查在故障时无声失效。

<a id="ai-security-rate-limit-client-ip"></a>
<a id="ai-security-rate-limit-自定义-ip-获取"></a>
#### 自定义 IP 获取

`com.yulinlin.data.security.limit.IpResolver` 是可替换的函数接口，方法为 `String resolve(HttpServletRequest request)`。安全模块默认注册 `TrustedProxyIpResolver`；业务方声明同类型 Bean 后默认实现自动退让。`@ApiLimit` 和 `IpBlacklist` 共用该接口，同一请求内复用解析结果；设备标识缺失或无效时也使用此结果。

默认实现的规则：

1. 先取 TCP 连接地址 `request.getRemoteAddr()`。连接地址不在 `trusted-proxies` 中时直接使用它，**不读取任何转发头**。`trusted-proxies` 默认为空，所以不配置时客户端无法通过请求头伪造 IP。
2. 连接地址是可信代理时读取 `ip-header`（默认 `X-Forwarded-For`），**从右往左**逐跳检查：跳过可信代理，第一个不可信的地址就是客户端；全部可信时取最左侧一项。遇到 `unknown`、主机名等非法值立即停止，使用它右侧最近确认的一跳，因此客户端自己写在最左侧的伪造值不会被采用。
3. 每一跳可以带端口（`203.0.113.1:51234`、`[2001:db8::1]:443`），会去掉端口并规范化。同名头出现多行时按顺序拼接，只检查最右侧 32 跳。
4. `ip-header` 设为 `Forwarded` 时按 RFC 7239 解析每段的 `for=` 参数（支持引号和方括号 IPv6），`for=unknown`、`for=_hidden` 视为非法跳。
5. 设为其他名称（例如 `X-Real-IP`、`CF-Connecting-IP`）时按单值头处理：只有恰好一个合法 IP 才采用，缺失、多值或非法时回退连接地址。
6. 不读取 `Proxy-Client-IP`、`WL-Proxy-Client-IP`、`HTTP_*` 等客户端可随意伪造的请求头。

收到带转发头的请求、但连接地址是本机或内网地址且不在 `trusted-proxies` 中时，每分钟最多输出一次 WARN，提示把代理地址加入配置。

限流计数时 IPv6 地址按 `ipv6-prefix-length`（默认 64）聚合，例如 `2001:db8:1:2::1` 和 `2001:db8:1:2:ffff::9` 共用 `2001:db8:1:2:0:0:0:0/64` 的额度，因为一个宽带或手机用户通常拥有整个 /64，可以随意更换地址。IPv4 不受影响；`IpBlacklist` 和业务代码拿到的仍是完整地址。设为 `128` 可关闭聚合。

> **部署在 Nginx 或网关之后必须配置 `trusted-proxies`**，否则所有请求都按代理 IP 计数。代理只传 `X-Real-IP` 时设置 `ip-header: X-Real-IP`。

例如直接按连接地址限流：

```java
import com.yulinlin.data.security.limit.IpResolver;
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

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-risk"></a>
<!-- source: doc/security/risk.md -->
<a id="ai-security-risk-行为风控-security-risk"></a>
## 行为风控 security-risk

[接口安全](../security/README.md) / 行为风控

> 当前构建不包含 security-risk：根 pom 未启用该模块，`yulinlin-bom` 也不列出它，框架发布产物中没有这个坐标。源码与测试保留在仓库的 security-risk 目录，需要时先在根 pom 启用再自行构建。

独立可选模块，统计用户主动进入播放时获取播放链接的行为。快切按不同资源统计，全天候按时间覆盖统计；列表、预加载、心跳和续签应使用其他行为类型。组件负责识别，业务 RiskControl 负责是否限制、限制多久和存储限制状态。异步行为历史不作为限制是否有效的权威来源。

<a id="ai-security-risk-依赖与最小配置"></a>
### 依赖与最小配置

引入 com.yulinlin:yulinlin-security-risk:4.0。默认 disabled；默认 ORM 行为存储配合 mysql、h2 或 postgresql，业务也可以提供自己的 BehaviorStore。

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-security-risk</artifactId>
    <version>4.0</version>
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
import com.yulinlin.data.security.risk.ApiRisk;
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
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.risk.RiskService;
import com.yulinlin.data.security.risk.ApiRiskException;
import com.yulinlin.data.security.risk.RiskModels.BehaviorEvent;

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

可直接运行 [AdminRiskControlTest](../../security-risk/src/test/java/com/yulinlin/data/security/risk/replay/AdminRiskControlTest.java)：示例业务自行限制十分钟，验证到期、永久限制及人工解除。里面的内存 Map 只用于测试，生产替换为业务 DAO／缓存。业务注册该接口的 Bean 即可，框架不提供默认处罚实现。

<a id="ai-security-risk-自定义组件"></a>
### 自定义组件

RiskDetector 的同一 Subject 调用由服务串行化，不同主体可以并发。业务以 Bean 注册后，在 components 中选择其 id；仅注册而未选择的组件不会执行。使用自己的 ID 代替某个内置 ID 即可替换判断；同 ID 重复注册启动报错。

```java
import com.yulinlin.data.security.risk.RiskDetector;
import com.yulinlin.data.security.risk.RiskModels.*;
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

Date / DateTime 用 getTime()；LocalDateTime 或无时区字符串按来源时区转换为 epoch 毫秒。不要依赖运行机器默认时区。可直接运行 [AdminRiskReplayTest](../../security-risk/src/test/java/com/yulinlin/data/security/risk/replay/AdminRiskReplayTest.java)，包含极速、普通、六小时、间歇访问、自定义组件及真实 JSON 导入，格式见 [security-risk 测试说明](../../security-risk/src/test/README.md#行为风控历史回放)。

直接连接历史库验证时，创建并填写 `security-risk/src/test/resources/application-risk-local.yml`，运行 [AdminRiskDatabaseReplayTest](../../security-risk/src/test/java/com/yulinlin/data/security/risk/replay/AdminRiskDatabaseReplayTest.java)。[本地数据源回放说明](../../security-risk/src/test/README.md#从本地配置的数据源读取历史)提供可复制的 YAML 示例，包含 MySQL／PG／H2 连接、字段映射、规则阈值及完整操作步骤；实际本地文件忽略 Git。默认读取配置时区下今天零点至运行时间的全部用户，也可指定用户及历史时间范围。ORM 在同一只读快照中分页读取全部记录，逐用户独立回放，输出 Markdown／JSON 用户报告及首次命中依据，不建表、不写库。大量数据的内存边界也见上述说明。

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
import com.yulinlin.data.security.annotation.ApiPerm;
import com.yulinlin.data.security.risk.*;
import com.yulinlin.data.security.risk.RiskModels.*;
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

现有本地名单可运行 [AdminRiskReportTest](../../security-risk/src/test/java/com/yulinlin/data/security/risk/replay/AdminRiskReportTest.java) 导出单用户 JSON、多人 JSON 与详细依据，步骤见 [security-risk 测试说明](../../security-risk/src/test/README.md#导出给页面使用的详细报告)。

<a id="ai-security-risk-存储与性能边界"></a>
### 存储与性能边界

默认 BehaviorStore 使用现有 ORM 的普通查询、批量插入、按主键更新及事务，没有手写复杂 SQL、数据库 JSON 查询或方言分支。自定义 Bean 自动替换默认实现。

- 只有 yulinlin_risk_event 和 yulinlin_risk_state 两张当前使用的表。复用数据源 schema-mode（CREATE / VALIDATE / NONE），无需额外 schema-packages；初始化和可读性检查失败阻止启动。详见[自动建表与索引](datasources.md#ai-datasources-schema)。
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
mvn -pl security-risk -am test -Dtest=Risk*Test,ApiRiskExceptionTest,OrmBehaviorStoreTest,AdminRisk*Test -Dsurefire.failIfNoSpecifiedTests=false
```

H2 覆盖普通模式和 MYSQL 兼容模式，不等于真实 MySQL 服务验证。RiskPostgresqlIntegrationTest 需要显式提供 pg.test.url，使用随机 Schema 并在结束后清理。性能需按实际主体数、事件量和快照吞吐压测。

---

<a id="ai-security-user"></a>
<!-- source: doc/security/user.md -->
<a id="ai-security-user-用户模型与安全管理器"></a>
## 用户模型与安全管理器

[文档首页](../README.md) / [接口安全](../security/README.md)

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

`com.yulinlin.data.security.auth.IUserDetails` 由业务安全 DTO 实现：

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

完整项目案例见 [Admin RBAC](practice.md#ai-practice-rbac)：同一业务 Bean 实现 LoginAuthenticator<PasswordLogin> 与 UserStore，Controller 使用 login(new PasswordLogin(...))。

<a id="ai-security-user-安全管理器"></a>
### 安全管理器

```java
import com.yulinlin.data.security.auth.*;

// 以下是不同场景的替代写法，不需连续登录。
LoginResult result = SecurityUtil.login(new PasswordLogin(username, password, "web"));
LoginResult partner = SecurityUtil.login(new ApiKeyLogin(apiKey, "server"));
// 仅限服务端已完成可信外部验证的场景，详见下文。
LoginResult trusted = SecurityUtil.login(new UserIdLogin(verifiedUserId, "web"));
```

也可注入 `ISecurityManager` 调用 `login(request)`。PasswordLogin、ApiKeyLogin、UserIdLogin 省略/null 设备时默认 `default`，空白或首尾含空白的设备被拒绝。密码/密钥不 trim。业务验证码、外部授权回调验证应在相应业务认证流程完成；设备不是身份凭证，不自动读取加密用 Device-Type 请求头。

`LoginResult(token, expiresAt, user, authType)` 返回安全用户及登录信息。JWT 返回 Token；自定义的会话型实现可以返回 null 的 token/expiresAt。`authType` 取自实际成功认证器的 name，不是客户端参数，也不是 Java 类名或 Bean 名。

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

authType 在后续请求中保持为本次登录的认证来源。JWT 缺少 authType 的凭证会被拒绝，需要重新登录；不推测默认认证方式。已有外部登录没有提供可信来源时返回 null，不代表通过了 password 认证。

静态调用与注入 ISecurityManager 使用同一个安全实现；应用初始化完成后再调用，不在 Bean 构造器中调用。只选择一个安全实现：内置 JWT 或自定义 ISecurityManager。仅引入公共 security 时默认匿名，不提供登录能力。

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
import com.yulinlin.data.security.auth.*;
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

**密钥登录是验证一次后换取 Token/会话，不是每次请求传 X-Api-Key。**停用密钥不自动撤销已经发出的凭证。JWT 后续通过 UserStore.load(userId) 恢复权限，推荐绑定独立服务账号；不能只在认证时临时缩减权限，后续却加载更大的用户权限。需要每把密钥独立权限/即时撤销时，业务扩展 Token/会话恢复校验，不由 authType 自动实现。

HTTP 使用明确参数类，不允许客户端指定任意 Java 类型。两个接口共用统一入口：

```java
import com.yulinlin.data.security.annotation.*;
import com.yulinlin.data.security.auth.*;
import com.yulinlin.data.starter.domain.R;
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

登录公共协议位于 com.yulinlin.data.security.auth，JwtTokenCodec 位于 com.yulinlin.data.security.jwt，LoginInterceptor 位于 com.yulinlin.data.security.web。认证名称来自验证流程，不因 HTTP URL、类名或 Bean 名变化而变化。authType 不代替角色权限，也不自动实现多因素认证。

<a id="ai-security-user-加载用户信息"></a>
### 加载用户信息

```java
@Bean
public UserStore userStore(AccountService accounts) {
    return userId -> accounts.loadSecurityUser(userId);
}
```

UserStore.load 不验证密码、不签发 Token，不递归读取 SecurityContext。不存在/禁用用户返回 null 或抛 LoginException；基础设施错误正常抛出，不能返回默认用户，返回 ID 必须与查询 ID 相同。

JWT 认证器返回的安全用户直接用于当前登录，下一次请求才按 ID 重新加载；请求内复用快照。业务缓存需要自行处理角色/状态变更，refresh 不会替业务清理缓存。

<a id="ai-security-user-session-management"></a>
<a id="ai-security-user-会话管理与数量限制"></a>
### 会话管理与数量限制

框架不内置有状态会话实现：JWT 默认不参与，只有显式配置 `enabled: true` 才因不支持而启动报错；仅使用公共 security/匿名实现时默认不参与。需要会话管理时，自定义 `ISecurityManager` 并提供 `LoginSessionManager`，见下方[自定义与分布式](#ai-security-user-自定义与分布式)。

```yaml
yulinlin:
  security:
    session:
      enabled: true                 # 自定义有状态实现使用；JWT 不要设为 true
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
import com.yulinlin.data.security.session.*;

LoginSessionManager sessions = SecurityUtil.sessions(); // 也可直接注入
SessionPage mine = sessions.listSessions(SessionQuery.user(userId));
SessionPage first = sessions.listSessions(new SessionQuery(null, null, null, 20));
// userId=null 查询全局；需要 GLOBAL_QUERY 能力。后续用 first.nextCursor() 继续分页。
long count = sessions.countSessions(userId);
sessions.getSession(userId, sessionId); // Optional<LoginSessionView>
sessions.kickoutSession(userId, sessionId, "管理员操作");
sessions.kickoutAll(userId, "密码已重置");
// 需要实现声明 DEVICE_TYPE 能力：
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

不新增统一 Redis 配置或存储/锁 SPI。自定义实现自行选择存储。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-login-guard"></a>
<!-- source: doc/security/login-guard.md -->
<a id="ai-security-login-guard-登录防爆破"></a>
## 登录防爆破

[文档首页](../README.md) / [接口安全](../security/README.md)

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
- **客户端 IP**：与限流、黑名单使用同一个 `IpResolver`，部署在 Nginx 或网关之后时需要先配置 `trusted-proxies`，见[自定义 IP 获取](#ai-security-rate-limit-client-ip)；否则所有请求都来自代理 IP，IP 维度会很快把所有人锁住。不在 Web 请求线程内的登录没有 IP，只按账号计数。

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

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-jwt"></a>
<!-- source: doc/security/jwt.md -->
<a id="ai-security-jwt-无状态-jwt-登录"></a>
## 无状态 JWT 登录

[文档首页](../README.md) / [接口安全](../security/README.md)

最小接入和请求身份恢复；注销不会撤销已发出的 JWT。

前置阅读：[安全模块选型](#ai-security-modules)、[用户模型与 UserStore](#ai-security-user)。请求恢复与清理见[登录上下文](#ai-security-context)，自定义接入见[扩展专题](#ai-security-extension)。

<a id="ai-security-jwt-本页导航"></a>
### 本页导航

- [JWT 最小接入](#ai-security-jwt-jwt-最小接入)

<a id="ai-security-jwt-jwt-最小接入"></a>
### JWT 最小接入

引入 `com.yulinlin:yulinlin-security-jwt:4.0`，注册 [UserStore 与 LoginAuthenticator](#ai-security-user)。统一调用 `SecurityUtil.login(new PasswordLogin(username, password, "web"))` 或 `login(new ApiKeyLogin(apiKey, "server"))`，分别由对应参数类型的业务认证器验证凭证。业务已完成外部身份验证时，也可调用 `login(new UserIdLogin(userId, "web"))`，默认通过 UserStore 检查用户可用性；不能向客户端开放任意 ID 登录。自定义登录方式同样注册 LoginAuthenticator，无需修改 JWT 模块。再配置：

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

以上请求约定为 `Authorization: Bearer <token>`。仅更换请求头或去掉 Bearer 前缀时，调整 `auth` 配置即可，不需要自定义拦截器；修改后重启生效。完整规则见[配置 Token 请求头](#ai-security-context-token-header)。

默认使用 HS256 签名，Token 包含用户 ID、设备类型、认证来源、唯一凭证标识和有效期，不保存密码或完整用户资料。authType 取成功认证器的 name，不接收客户端自报值。请求必须通过签名、签发者、时间及用户可用性校验。`ttl` 默认 2h，允许 1s～365d。JWT 是签名而非加密，不要加入密码等秘密资料。

登录响应包含 authType，后续使用 `SecurityContext.getAuthType()` 或 `SecurityUtil.getAuthType()` 读取。缺少 deviceType/authType 的 Token 一律拒绝；不根据当前请求猜测或补齐认证方式。

默认配置下本模块提供**纯无状态 JWT**，没有服务端登录记录、Token 黑名单或按用户撤销能力。注销后客户端应删除 Token，但已发出的 Token 仍可能有效。需要防止 Token 被偷后冒用时，可按端开启环境绑定（国家和业务指定的请求头，默认语言、时区）、浏览器 HttpOnly Cookie + CSRF、短 access token + refresh 轮换（开启后注销立即撤销该设备的 Token），三项默认关闭，见 [JWT 防盗用](#ai-security-jwt-hardening)。保持签名密钥和校验配置稳定即可在应用重启后使用未过期 JWT，前提是 `UserStore` 仍允许该用户访问。

JWT 默认不参与统一会话管理，不需要额外配置 `yulinlin.security.session.enabled=false`。显式 false 也允许；显式 true 会在启动时提示不支持，JWT 不需要注册会话管理器。

本模块保留 `JwtProperties`、`JwtTokenCodec`、`LoginAuthenticator` 和 `UserStore` 扩展点；自定义 Codec 时不强制提供默认 Codec 的 secret。不同实现的配置归属与冲突规则见[原生配置与统一策略](#ai-security-native-config)，不要把有状态数量上限当作 JWT 撤销能力。

业务 API Key 与 JWT 签名 secret 是不同凭证。密钥登录只在签发时验证 API Key，JWT 不保存原密钥或独立密钥权限；停用/轮换 API Key 不会自动撤销已签发 JWT。后续权限以 UserStore 为准，建议密钥绑定独立服务账号，不能只在认证时临时缩减同一用户的权限。

只需要注销后立即失效时，开启 [refresh 轮换](#ai-security-jwt-hardening-refresh-轮换)即可；需要会话分页、踢人等完整在线状态管理时，使用[自定义安全实现](#ai-security-extension-自定义有状态登录)，不要把纯 JWT 的注销当成服务端撤销。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-jwt-hardening"></a>
<!-- source: doc/security/jwt-hardening.md -->
<a id="ai-security-jwt-hardening-jwt-防盗用环境绑定cookie-与-refresh-轮换"></a>
## JWT 防盗用：环境绑定、Cookie 与 refresh 轮换

[文档首页](../README.md) / [接口安全](../security/README.md)

让 Token 被偷后难以冒用：绑定国家和业务指定的请求头（默认语言、时区），浏览器改用 HttpOnly Cookie，短 access token 配合 refresh 轮换。三项默认全部关闭，可按 deviceType 分端开启。

前置阅读：[无状态 JWT 登录](#ai-security-jwt)、[登录上下文](#ai-security-context)。客户端 IP 与可信代理见[限流与 IP 黑名单](#ai-security-rate-limit)。

<a id="ai-security-jwt-hardening-本页导航"></a>
### 本页导航

- [三项能力与默认值](#ai-security-jwt-hardening-三项能力与默认值)
- [完整配置示例](#ai-security-jwt-hardening-完整配置示例)
- [环境绑定](#ai-security-jwt-hardening-环境绑定)
- [Cookie 与 CSRF](#ai-security-jwt-hardening-cookie-与-csrf)
- [refresh 轮换](#ai-security-jwt-hardening-refresh-轮换)
- [刷新与注销接口](#ai-security-jwt-hardening-刷新与注销接口)
- [客户端对接](#ai-security-jwt-hardening-客户端对接)
- [校验失败时收到什么](#ai-security-jwt-hardening-校验失败时收到什么)
- [升级与兼容](#ai-security-jwt-hardening-升级与兼容)

<a id="ai-security-jwt-hardening-三项能力与默认值"></a>
### 三项能力与默认值

| 能力 | 解决什么问题 | 开关 | 默认 |
| --- | --- | --- | --- |
| 环境绑定 | Token 被拿到别的国家，或绑定的请求头（默认语言、时区，可自定义）不同的设备上使用时失效 | `binding.enabled`，可按端覆盖 | 关闭 |
| Cookie | 浏览器的 Token 放进 HttpOnly Cookie，脚本（含 XSS）读不到；写请求校验 CSRF | `cookie.enabled` + `cookie.device-types` | 关闭 |
| refresh 轮换 | access token 只活 15 分钟；refresh token 每用一次换一枚新的，旧的被再次使用时作废该设备全部 Token；注销即失效 | `refresh.enabled` | 关闭 |

三项相互独立，可以只开其中一项。全部关闭时与原来的纯无状态 JWT 完全一致，不需要改任何代码或配置。

<a id="ai-security-jwt-hardening-完整配置示例"></a>
### 完整配置示例

以“安卓 App 用请求头、浏览器（H5 与 PC）用 Cookie”为例，登录时分别传 `deviceType` 为 `android` 和 `web`：

```yaml
yulinlin:
  security:
    limit:
      trusted-proxies: 10.0.0.0/8      # 经过 Nginx/网关时必须配置，否则拿不到真实客户端 IP
    jwt:
      secret: ${YULINLIN_JWT_SECRET}
      refresh:
        enabled: true
        access-ttl: 15m                # access token 有效期
        ttl: 30d                       # 一次登录最长 30 天，从登录时算起，轮换不会延长
        idle-timeout: 7d               # 超过 7 天没刷新即失效
        store: auto                    # auto：有 StringRedisTemplate 用 Redis，否则内存；也可写 memory / redis
        header: X-Refresh-Token        # 请求头端（安卓）刷新时传 refresh token 的请求头
      binding:
        enabled: true                  # 全局开启，任一项变化即失效
        country: true                  # 国家由服务端按 IP 判断
        # country-header: CF-IPCountry # 可选：读取可信代理写入的国家码
        headers:                       # 绑定哪些请求头由业务决定；不写时默认为下面两项
          - name: Accept-Language
            match: language            # exact（默认，原值比较）/ language / time-zone
          - name: X-Time-Zone
            match: time-zone
        devices:                       # 按 deviceType 覆盖；未写的项继承上面的值
          android:
            headers:                   # 写了 headers 就整体替换全局列表
              - name: Accept-Language
                match: language
              - name: X-Time-Zone
                match: time-zone
              - name: X-App-Channel    # 例如安卓额外绑定渠道号
          web:
            enabled: true
      cookie:
        enabled: true
        device-types: [web]            # 只有这些端用 Cookie，其余端仍用请求头
        access-name: YL_AT
        refresh-name: YL_RT
        csrf-name: YL_CSRF             # 前端可读，写请求把它的值放进 csrf-header
        csrf-header: X-CSRF-Token
        path: /
        refresh-path: /                # 建议改成刷新接口路径，如 /auth/refresh
        secure: true
        same-site: Lax                 # Strict / Lax / None（None 必须 secure）
        # domain: example.com
```

所有项修改后重启生效。启动时会检查配置：例如开启国家绑定却没有国家识别方式、Cookie 模式没写 `device-types`、`same-site=None` 却没有 `secure`，都会直接启动失败并提示原因。

<a id="ai-security-jwt-hardening-环境绑定"></a>
### 环境绑定

签发时记录国家和 `headers` 中列出的请求头，之后每个请求重新读取并比对，**任何一项变化**都判为失效。签发时没取到的值记为“没有”，之后变成“有”也算变化。

- **国家**：服务端按客户端 IP 判断，客户端不用上报，规范成 ISO 3166-1 两位大写（如 `CN`）。`country: false` 关闭。
- **请求头**：绑定哪些头完全由业务配置，最多 16 个，名称不区分大小写。每个头选一种比较方式：

| match | 比较方式 | 适合 |
| --- | --- | --- |
| `exact`（默认） | 去掉首尾空白后原值比较；Token 里只保存哈希，不保存原值 | App 渠道、设备型号、客户端版本等自定义头 |
| `language` | 按 `Accept-Language` 规则取权重最高的一项，规范成 `zh-CN` 这样的标签 | `Accept-Language` |
| `time-zone` | 按 IANA 时区规范化（如 `Asia/Shanghai`，`UTC` 与 `Z` 视为相同），非法值视为“没有” | 客户端上报的时区头 |

不写 `headers` 时默认绑定 `Accept-Language`（language）和 `X-Time-Zone`（time-zone）。写 `headers: []` 表示只绑定国家。`devices.<端>.headers` 写了就整体替换全局列表，不写则继承。同名头出现多次时按顺序拼接后比较；单个头超过 1024 字符视为“没有”。

绑定的头要选客户端每次都会带、而且同一设备上不会变的值。像客户端版本号这种升级就会变的头，绑定后用户每次升级都要重新登录。

客户端 IP 使用与限流、黑名单相同的 `IpResolver`，遵守 `trusted-proxies`。

**国家识别必须由业务接入**，框架不内置 IP 库。二选一：

```java
@Bean
CountryResolver countryResolver(GeoIpService geo) {
    // 返回两位国家码，识别不了返回 null；查询服务故障应抛异常，不要返回 null
    return (clientIp, request) -> geo.countryCode(clientIp);
}
```

`GeoIpService` 为示意的业务类，可以用 MaxMind GeoLite2、ip2region 或自有服务实现。如果入口在 Cloudflare、CloudFront 等会写国家码请求头的代理后面，也可以不写代码，配置 `binding.country-header: CF-IPCountry`；该请求头只在 TCP 直连方属于 `trusted-proxies` 时读取，`trusted-proxies` 为空时启动失败。

只想绑定请求头时，把 `country` 设为 `false`。没有当前 Web 请求（例如在定时任务里校验 Token）时无法比对，按失效处理。

<a id="ai-security-jwt-hardening-cookie-与-csrf"></a>
### Cookie 与 CSRF

`device-types` 中的端登录后，Token 不再出现在响应体（`LoginResult.token` 与 `refreshToken` 为 `null`），而是通过 `Set-Cookie` 下发：

- access Cookie、refresh Cookie：`HttpOnly`、`Secure`、`SameSite` 按配置，脚本读不到。
- CSRF Cookie：非 HttpOnly，前端读取后在**写请求**（GET、HEAD、OPTIONS、TRACE 以外的方法）的 `X-CSRF-Token` 请求头里带上。CSRF 值的哈希签在 Token 里，与本次登录绑定，伪造或拿别的登录的值都会被拒绝。

请求时拦截器先读 `Authorization` 请求头，没有再读 access Cookie。Token 的来源必须与它所属的端一致：Cookie 端的 Token 放进请求头、请求头端的 Token 放进 Cookie，都会被拒绝。

开启 Cookie 后框架会自动使用 `JwtLoginInterceptor`。如果业务自定义了 `LoginInterceptor`，必须继承 `JwtLoginInterceptor`，否则启动失败。Cookie 端登录必须在 Web 请求里进行（需要写响应头）。

前端与后端跨域部署时，需要 CORS 允许凭证（`allowCredentials`）并放行 `X-CSRF-Token` 和绑定用到的自定义请求头（如 `X-Time-Zone`），前端请求设置 `credentials: 'include'`；跨站部署还需要 `same-site: None`。

<a id="ai-security-jwt-hardening-refresh-轮换"></a>
### refresh 轮换

- 登录时同时签发 access token（默认 15 分钟）和 refresh token。请求头端从 `LoginResult.refreshToken` 取得 refresh token；Cookie 端放在 refresh Cookie 里。
- refresh token 每用一次就作废，换发一组新的 access + refresh token。
- 已经用过的 refresh token 再次出现，说明它被复制过：框架作废**该设备这次登录**的全部 Token（包括还没过期的 access token），其他设备不受影响。
- 一次登录最长 `ttl`（默认 30 天，从登录算起）；超过 `idle-timeout`（默认 7 天）没刷新也会失效。
- 开启后每个请求会检查所属登录是否已被撤销，`logout()` 也会立即撤销该设备的全部 Token。

**存储**：refresh token 只在服务端保存哈希。默认 `store: auto`，项目里有 `StringRedisTemplate`（引入 `spring-boot-starter-data-redis`）时使用 Redis，否则使用单机内存。内存存储在重启后全部失效，只适合单实例。多实例部署必须使用 Redis，或注册自己的 `RefreshTokenStore` Bean（自定义 Bean 优先）。Redis 键前缀通过 `refresh.redis-key-prefix` 配置，默认 `yulinlin:jwt:refresh:`。

同一个 refresh token 被两个请求同时使用时，只有一个能成功，另一个按“重复使用”处理并作废该设备的登录。客户端必须保证同一时间只发起一次刷新（见下方示例）。

<a id="ai-security-jwt-hardening-刷新与注销接口"></a>
### 刷新与注销接口

框架不自动注册接口，业务在 Controller 里调用 `JwtSecurityManager`：

```java
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final JwtSecurityManager jwt;

    public AuthController(JwtSecurityManager jwt) {
        this.jwt = jwt;
    }

    /** Cookie 端读 refresh Cookie（需带 X-CSRF-Token）；请求头端读 X-Refresh-Token 请求头。 */
    @ApiPublic
    @PostMapping("/refresh")
    public LoginResult refresh() {
        return jwt.renew();
    }

    @ApiPublic
    @PostMapping("/logout")
    public void logout() {
        jwt.logout();
    }
}
```

安卓也可以把 refresh token 放在请求体里，然后调用 `jwt.renew(refreshToken)`。刷新时同样校验环境绑定；环境变化的刷新请求会作废该设备的登录。

<a id="ai-security-jwt-hardening-客户端对接"></a>
### 客户端对接

**浏览器（H5 与 PC）**：access 与 refresh Token 由浏览器自动携带，脚本只需处理时区、CSRF 和刷新。

```javascript
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
const readCookie = name => document.cookie.split('; ').find(c => c.startsWith(name + '='))?.slice(name.length + 1);
let refreshing = null;

async function api(url, options = {}) {
  const send = () => fetch(url, {
    ...options,
    credentials: 'include',
    headers: { ...options.headers, 'X-Time-Zone': timeZone, 'X-CSRF-Token': readCookie('YL_CSRF') ?? '' },
  });
  let response = await send();
  if (response.status === 401) {
    // 同一时间只刷新一次，避免同一个 refresh token 被并发使用而导致整个登录被作废
    refreshing ??= fetch('/auth/refresh', {
      method: 'POST', credentials: 'include',
      headers: { 'X-Time-Zone': timeZone, 'X-CSRF-Token': readCookie('YL_CSRF') ?? '' },
    }).finally(() => { refreshing = null; });
    if ((await refreshing).ok) response = await send();
    else location.href = '/login';
  }
  return response;
}
```

浏览器会自动发送 `Accept-Language`；登录请求同样要带 `X-Time-Zone`。绑定了其他自定义头时，在同一处一并加上。

**安卓**：Token 仍放在 `Authorization` 请求头，同时上报绑定的请求头（OkHttp 默认不带 `Accept-Language`）。

```java
OkHttpClient client = new OkHttpClient.Builder()
        .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                .header("Accept-Language", Locale.getDefault().toLanguageTag())
                .header("X-Time-Zone", TimeZone.getDefault().getID())
                .header("Authorization", "Bearer " + tokenStore.accessToken())
                .build()))
        // 401 时用 refresh token 换新 Token；方法加锁，保证同时只刷新一次
        .authenticator((route, response) -> tokenStore.refreshOnce(response))
        .build();
```

`tokenStore` 为示意的 App 内部类，负责把 Token 保存在 EncryptedSharedPreferences 等安全存储里，并在刷新时以 `X-Refresh-Token` 请求头调用刷新接口。登录和刷新请求同样要带全部绑定的请求头。

**清空数据或重装**：浏览器清空 Cookie、App 清除数据或重装后，本地 Token 随之消失，用户重新登录即可，服务端不需要处理。旧 Token 如果之前被复制，仍受环境绑定和 refresh 轮换的约束。

严格模式下，用户出国、切换 VPN 节点、修改系统语言或时区（或其他绑定头的值变化），都需要重新登录。

<a id="ai-security-jwt-hardening-校验失败时收到什么"></a>
### 校验失败时收到什么

绑定或轮换校验失败时抛出 `TokenRejectedException`（继承 `LoginException`），处理方式与 Token 过期相同：受保护接口返回 401，公开接口按匿名放行。刷新接口里 `renew()` 抛出的异常如果没有被业务的全局异常处理器接管，MVC 直接返回 401；接管 `LoginException` 的项目请同样返回 401。需要区分提示时读取 `reason()`：

| reason | 含义 |
| --- | --- |
| `ENVIRONMENT_CHANGED` | 国家或绑定的请求头变化；`detail()` 为 `country` 或变化的请求头名称 |
| `CSRF_INVALID` | Cookie 端的写请求缺少或带错 CSRF 值 |
| `TOKEN_SOURCE_MISMATCH` | Token 的传递方式与该端配置不符 |
| `SESSION_REVOKED` | 所属登录已注销或被撤销，或 Token 签发于开启 refresh 之前 |
| `REFRESH_INVALID` | refresh token 不存在或格式错误 |
| `REFRESH_EXPIRED` | 超过最长有效期或闲置时间 |
| `REFRESH_REUSED` | 已用过的 refresh token 再次出现，该设备的全部 Token 已作废 |

异常消息和日志不包含 Token、CSRF 值或具体的环境值。

<a id="ai-security-jwt-hardening-升级与兼容"></a>
### 升级与兼容

- 三项全部默认关闭，升级后行为不变。
- 某个端开启环境绑定后，该端之前签发的 Token 全部失效；开启 refresh 后，之前签发的 access token 全部失效。用户需要重新登录一次。
- `LoginResult` 新增 `refreshToken`、`refreshExpiresAt` 两个字段，未开启 refresh 时为 `null`；原有四参数构造方法保留。
- 自定义 `JwtTokenCodec` 时，开启任一项都需要支持绑定声明，见[自定义 Token 生成与解析](#ai-security-token-codec)；否则登录时报错。
- 环境、CSRF 哈希和登录标识以明文签在 JWT 里，只防篡改、不加密，不要依赖它们保密。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-token-codec"></a>
<!-- source: doc/security/token-codec.md -->
<a id="ai-security-token-codec-自定义-token-生成与解析"></a>
## 自定义 Token 生成与解析

[文档首页](../README.md) / [接口安全](../security/README.md)

替换 JwtTokenCodec，统一生成与解析协议。

前置阅读：[安全模块选型](#ai-security-modules)、[用户模型与 UserStore](#ai-security-user)。请求恢复与清理见[登录上下文](#ai-security-context)，自定义接入见[扩展专题](#ai-security-extension)。

<a id="ai-security-token-codec-本页导航"></a>
### 本页导航

- [自定义 Token 生成与解析](#ai-security-token-codec-自定义-token-生成与解析-1)

<a id="ai-security-token-codec-自定义-token-生成与解析-1"></a>
### 自定义 Token 生成与解析

```java
package com.example.security;

import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.jwt.JwtTokenCodec;
import com.yulinlin.data.security.jwt.TokenInfo;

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
    Instant expiresAt,
    Map<String, String> bindings // 框架绑定声明；保留六参数构造方法，bindings 为空
) {}
```

开启[环境绑定、Cookie 或 refresh 轮换](#ai-security-jwt-hardening)任意一项时，框架改为调用 `generate(user, deviceType, authType, bindings)`。自定义 Codec 需要覆盖这个方法，把 `bindings` 原样签入 Token，并在 `parse` 返回的 `TokenInfo.bindings()` 中原样还原；框架签发后会回读比对，不一致时登录失败。只实现三参数 `generate` 的 Codec 在三项都关闭时照常可用，开启后登录会报错提示。开启 refresh 时 access token 有效期由自定义 Codec 自行决定，建议与 `refresh.access-ttl` 保持一致。

- 每次新登录生成唯一 tokenId；解析结果必须与生成时的 userId、deviceType 和 authType 一致，不能更换身份或认证来源。authType 来自成功认证的 LoginAuthenticator.name()，必须受签名保护。唯一标识不代表框架会保存登录记录或提供撤销功能。
- parse 必须完成验签等真实性校验；无效 Token 返回 null 或抛 `LoginException`。外部依赖故障应正常抛出，不能绕过验证。
- 签发时间不能在未来，过期时间必须晚于签发时间且未过期。自定义 Codec 以返回的 expiresAt 决定会话到期，不自动再套一层配置 ttl。
- deviceType、authType 必须存在且有效；缺少时拒绝，不默认补成 password 或 user-id。authType 为 1～64 位字母、数字、点、下划线、冒号或短横线，且以字母或数字开头。
- 提供自定义 Codec 后，无需默认 Codec 的 secret/issuer；签名策略由自定义实现负责。它不负责存储、注销、加载用户或设置线程上下文。

如果只想手动生成/解析，可注入 `JwtTokenCodec` 调用上述方法；它不设置请求上下文，也不验证账号密码或业务密钥，只能由可信服务端代码使用，不应封装成接收任意 userId 的公开登录接口。正常登录调用 `SecurityUtil.login(LoginRequest)`，通过对应认证器验证后获得登录结果和当前身份。业务已完成外部验证时可使用 `UserIdLogin`，见[可信 ID 登录](#ai-security-user-根据用户-id-登录)。手动签发的 JWT 满足相同验签、时间、认证信息和用户检查时也可被接受，不需要服务端登记。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-extension"></a>
<!-- source: doc/security/extension.md -->
<a id="ai-security-extension-自定义安全实现与拦截器"></a>
## 自定义安全实现与拦截器

[文档首页](../README.md) / [接口安全](../security/README.md)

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
| 仅修改默认 Token 请求头或前缀 | `yulinlin.security.auth.token-header` / `token-prefix` | 配置即可，不需要提供拦截器 Bean；见[请求头配置](#ai-security-context-token-header) |
| 自定义凭证读取与请求身份恢复 | LoginInterceptor | 提供一个 Bean，自动替换并注册 |
| 完整自定义登录或接入已有认证体系 | ISecurityManager | 提供一个 Bean，按需要配套 LoginInterceptor |

认证示例见[用户模型](#ai-security-user)，Token 协议见[自定义 Token](#ai-security-token-codec)。只需要修改一项能力时，不必替换整个安全管理器。

<a id="ai-security-extension-自定义有状态登录"></a>
### 自定义有状态登录

需要注销后立即失效等服务端登录状态时，实现自己的 ISecurityManager（见下方[自定义有状态登录](#ai-security-extension-自定义有状态登录)）。security-jwt 是无状态实现，不能通过增加缓存配置自动变成有状态登录。

自定义有状态实现需要明确以下约定：

- 登录成功前保存可靠的登录记录，明确每个 Token 与登录记录的对应关系。
- 请求时验证凭证、有效期、登录记录和用户状态；存储故障不能当作验证成功。
- 注销时撤销对应登录记录，并清理当前请求身份。按用户撤销、重置密码失效等能力由业务自行定义。
- 多实例使用共享状态；需要跨重启恢复时还要配置持久化。丢失登录记录不能自动降级为无状态放行。
- 明确请求身份恢复和清理的责任，避免上一次请求的身份影响下一次请求。

如果只改变签名算法、密钥来源或 Token 格式，替换 JwtTokenCodec 即可；它不负责登录记录或注销撤销。

<a id="ai-security-extension-自定义登录拦截器"></a>
### 自定义登录拦截器

仅修改请求头名称或前缀时，先使用[Token 请求头配置](#ai-security-context-token-header)。需要同时读取多个请求头、Cookie、参数或完整替换身份恢复行为时，再提供下面的拦截器。

业务提供 LoginInterceptor Bean，框架就使用它；没有自定义 Bean 时使用默认实现。无需手动重复注册。Bean 返回类型应声明为 LoginInterceptor 或其具体实现；通常只提供一个，存在多个时用 @Primary 明确选择。

自定义 Bean 需要复用请求头配置时，应注入容器中的 `SecurityAuthProperties`。不要自行 `new SecurityAuthProperties()`：普通对象不会自动绑定 YAML，只会使用默认值。继承默认 Token 拦截器时也必须传入配置对象。

下面示例用于 security-jwt，或完全使用 SecurityContext 管理请求身份的自定义安全实现：展示完整的凭证读取与验证流程，客户端通过 X-Token 发送原始凭证。该示例自行读取请求头，不使用 auth 配置；仅需 X-Token 时使用配置即可。

```java
import com.yulinlin.data.security.auth.*;
import com.yulinlin.data.security.web.LoginInterceptor;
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

这是替换整个请求身份恢复行为，不只是新增一个请求头。manager.resolveSession 必须完成真实凭证验证；此示例不能直接替换 Sa-Token、Spring Security 等同时维护外部身份的请求处理。它们应保留模块默认凭证约定，或通过完整自定义接入统一管理两侧身份。不要将客户端传入的 userId 直接写入上下文。

框架负责自动注册和清理 SecurityContext，包括拒绝请求、异常、请求完成及异步切换。自定义实现若还维护其他请求状态，必须自行清理；基础设施异常正常传播，不能伪装成验证成功。

MVC 静态资源由框架统一放行，不调用自定义 LoginInterceptor 的 preHandle、postHandle、afterCompletion 或异步切换回调，仍清理框架上下文。无需在自定义拦截器内重复判断静态资源；需要对所有请求记录日志等通用功能时，使用独立组件。静态资源按实际处理器识别，不按 URL 后缀绕过 Controller 鉴权。

公开接口也照常解析有效 Token，不要因为方法或类标记 `@ApiPublic` 就提前返回。`preHandle` 验证凭证失败时抛出 `LoginException`：框架只对最终允许匿名的入口按匿名继续，对受保护入口返回 401。类、接口、父类及方法的鉴权要求按同一套[权限规则](#ai-security-authorization)判断。

不要先 `sendError` 或输出错误 JSON 再抛异常。自定义拦截器直接返回 false、已提交响应、已设置错误状态、抛出其他异常时，框架不会替它改成匿名成功；数据库、缓存或网络故障不能包装成 `LoginException`。公开登录接口内部的账号密码认证失败仍正常报错，不在这项兼容范围内。

不需要启用开关，也不要重复注册同一个拦截器。只替换 Token 算法时，应使用 JwtTokenCodec，不必修改拦截器。

<a id="ai-security-extension-接入外部安全框架"></a>
### 接入外部安全框架

已有认证体系（包括 Sa-Token、Spring Security、OAuth2 / SSO 等）只需引入公共 security，提供 ISecurityManager；如果已有请求身份恢复机制，再提供 LoginInterceptor 对接已验证身份。框架不内置 Spring Security 适配模块。不要同时引入多个登录模块。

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

以上代码只用于已经完成认证的实现内部，不能包装成接收任意 userId 的公开登录接口。safeUser 不得携带密码、API Key 等凭证。authType 来自成功认证器的 name；已有外部身份没有可信来源时可以为 null，不猜测为 password。JWT 凭证要求有效的认证来源，不能随意省略。

resolveSession 验证失败可返回 null 或抛 LoginException；login 失败应抛异常，不返回 null 冒充成功。使用默认 Token 拦截器时，恢复结果中的 Token 必须与请求 Token 一致。

已有外部上下文时，可由管理器直接读取其当前已验证身份；若业务还要读取 SecurityContext，自定义 LoginInterceptor 应同步设置它。自定义请求状态由业务负责在成功、拒绝、异常及异步切换时清理。不要仅清理 SecurityContext 就宣称已退出外部登录。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。

---

<a id="ai-security-context"></a>
<!-- source: doc/security/context.md -->
<a id="ai-security-context-登录上下文生命周期"></a>
## 登录上下文生命周期

[文档首页](../README.md) / [接口安全](../security/README.md)

业务只读取当前用户、Token 和认证来源；请求结束由框架清理上下文。

MCP 等已完成独立认证的服务端入口可通过 `SecurityContext.callAs(LoginSession, Callable)` 在同步回调内建立可信身份作用域；退出或抛异常后恢复此前上下文，不创建会话、不继承到子线程。它只供可信服务端适配使用，不能直接接受客户端提交的用户对象。作用域内只影响框架公开的 SecurityContext/SecurityUtil，不替换 Spring Security 原生 Authentication；原生方法安全仍按自身规则检查。参见 [MCP 接入](mcp.md#ai-mcp-integration)。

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
import com.yulinlin.data.security.auth.*;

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

<a id="ai-security-context-token-header"></a>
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
- 自定义 `LoginInterceptor` 或接入的外部框架可以有自己的凭证约定；原生凭证无效时不应再尝试另一份身份。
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

[文档首页](../README.md) / [接口安全](../security/README.md)

ApiLogin、ApiRole、ApiPerm、ApiPublic 和默认匿名行为。

<a id="ai-security-authorization-本页导航"></a>
### 本页导航

- [鉴权声明注解](#ai-security-authorization-鉴权声明注解)
- [默认匿名安全管理器](#ai-security-authorization-默认匿名安全管理器)

<a id="ai-security-authorization-鉴权声明注解"></a>
### 鉴权声明注解

`com.yulinlin.data.security.annotation` 提供以下四个公共注解，与 ApiCrypto、ApiLimit 命名统一。权限判断以 ISecurityManager 提供的当前用户、角色和权限为准；注解不负责登录、查询账号表或刷新用户资料。

| 注解 | 声明含义 | 参数 |
| --- | --- | --- |
| `@ApiLogin` | 调用方必须登录 | 无 |
| `@ApiRole("admin")` | 调用方必须登录并拥有指定角色 | 必填 `String[] value`；`any` 默认 false |
| `@ApiPerm("user:query")` | 调用方必须登录并拥有指定权限 | 必填 `String[] value`；`any` 默认 false |
| `@ApiPublic` | 允许匿名访问；有效 Token 仍恢复身份，无效 Token 按匿名处理 | 无 |

四个注解均可放在 Controller 或 Service 的类、接口和公共方法上。解析支持接口声明、实现类、父类、重写方法、泛型桥接和继承的 default 方法。角色和权限默认按大小写精确匹配，不解释通配符或 SpEL，也没有 admin 自动越权；`any=false` 表示全部满足，`any=true` 表示满足任意一个。

通过容器管理的 Bean 调用时生效，例如：

```java
import com.yulinlin.data.security.annotation.ApiLogin;
import com.yulinlin.data.security.annotation.ApiPerm;
import com.yulinlin.data.security.annotation.ApiPublic;
import com.yulinlin.data.security.annotation.ApiRole;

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

完整 Controller、Service 和权限声明案例见 [Admin RBAC](practice.md#ai-practice-rbac)。

---

下一步：返回[接口安全主题目录](../security/README.md)按需选择相关专题。
