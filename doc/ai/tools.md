# yulinlin-data AI 指南：常用工具

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「常用工具」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 3.5.x（建议 3.5.5 以上，暂不支持 Boot 4）、制品 3.0。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [lang 定位与类型目录](#ai-tools-catalog)
- [HTTP 请求、上传与下载](#ai-tools-http)
- [HTTP 执行器规范与替换](#ai-tools-http-executor)
- [反射复制与深克隆](#ai-tools-reflection)
- [JSON 转换](#ai-tools-json)
- [日期、数字与字符串工具](#ai-tools-value)
- [轻量缓存与资源池](#ai-tools-local-cache)
- [线程、调度与事件](#ai-tools-concurrency)
- [Lambda、泛型与包扫描](#ai-tools-types)
- [序列化、元组与扩展 SPI](#ai-tools-serialization)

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

<a id="ai-tools-catalog"></a>
<!-- source: doc/tools/catalog.md -->
<a id="ai-tools-catalog-lang-定位与类型目录"></a>
## lang 定位与类型目录

[文档首页](../README.md) / [常用工具](../tools/README.md)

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
    <artifactId>yulinlin-lang</artifactId>
    <version>4.0</version>
</dependency>
```

`lang` 不是零依赖 JAR：JSON API 使用 Jackson，注解、泛型扫描与 AOP 扩展使用 Spring/AspectJ。若项目已经引入完整框架，无需重复声明。

本页把 API 分为三类：

- 业务工具：`JsonUtil`、`ReflectionUtil`、`DateTime`、`Page`、`StringUtil` 等，可直接调用。
- 轻量基础设施：`ExpiryMap`、`SmartCache`、`ResourcePool`、事件和线程工具，调用方需要管理生命周期与并发边界。
- 框架扩展 SPI：AOP、JSON 格式器、代理和安全响应接口，只有扩展框架时才实现或直接调用。

<a id="ai-tools-catalog-lang-公开类型目录"></a>
### lang 公开类型目录

下面按包列出全部公开类型，便于外部 AI 判断准确入口。标为 `@Deprecated` 的类型不要使用。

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
| `lang.util` | DateTime、Page、StringUtil、RandomUtil、Snowflake、WeightedSelector、SegmentLock、ThreadUtil、ListString、CodeObject、Currency、Money、Coin、ClassUtil、ScanUtils、BaseGeneric、GenericClass、GenericField、GenericMethod | 通用值、并发、扫描和泛型工具 |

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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-http"></a>
<!-- source: doc/tools/http.md -->
<a id="ai-tools-http-http-请求上传与下载"></a>
## HTTP 请求、上传与下载

[文档首页](../README.md) / [常用工具](../tools/README.md)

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

依赖：`com.yulinlin:yulinlin-http-client:4.0`（独立模块，不依赖 ORM core；starter 已传递引入），配置前缀 `yulinlin.http`。

公共类型在 `com.yulinlin.data.http`：HttpRequestClient、HttpRequest、HttpUtil、HttpResponse、HttpFile、HttpRequestException。上层调用同步阻塞；默认由 RestClientHttpExecutor 使用 Spring RestClient + JDK HttpClient 执行，用户提供 HttpExecutor Bean 即可替换。

下面是完整 Service。复用客户端，每次调用创建新的请求对象；地址是示例，需替换为自己的服务：

```java
package demo.service;

import tools.jackson.core.type.TypeReference;
import com.yulinlin.data.http.HttpRequestClient;
import com.yulinlin.data.http.HttpResponse;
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
import com.yulinlin.data.http.HttpUtil;
import com.yulinlin.data.http.HttpResponse;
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
import com.yulinlin.data.http.HttpFile;
import com.yulinlin.data.http.HttpUtil;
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

所需导入：`org.springframework.context.annotation.Bean`、`org.springframework.beans.factory.annotation.Qualifier`、`org.springframework.web.client.RestClient`、`tools.jackson.databind.ObjectMapper`、`com.yulinlin.data.http.HttpRequestProperties`、`com.yulinlin.data.http.HttpExecutor`、`com.yulinlin.data.http.RestClientHttpExecutor` 和 Duration。外部提供的 transport 由业务/容器管理，执行器不会关闭它。

`RestClientHttpExecutor.create(...)`、`HttpRequestClient.create(...)` 和静态 `HttpRequestClient.withTimeout(builder, mapper, timeout)` 明确创建默认实现并安装框架 JDK 请求工厂，不查找 Spring 的自定义执行器；保留 builder 的消息转换器、默认请求头、拦截器等，但**不沿用另一种 requestFactory 的网络设置**。日常业务使用注入的客户端或 HttpUtil；不要通过这些工厂绕过已选定的执行器。

已配置好的 Apache/其他 RestClient 可使用 `new RestClientHttpExecutor(restClient, mapper)` 注册为 Bean，或保留旧写法 `new HttpRequestClient(restClient, mapper)`（第三个参数可提供正文大小限制）。它们完整保留原工厂，但超时必须在原客户端配置。再使用请求 `.timeout(...)` 或超时视图会明确报错，不会悄悄替换代理或证书。

默认执行器内部使用 exchange() 统一处理状态和大小限制，不执行 RestClient 的 defaultStatusHandler；需要该扩展语义的业务直接使用原 RestClient，或在取得工具响应/异常后自行处理。完全更换底层实现的协议、示例和资源归属见[HTTP 执行器规范与替换](#ai-tools-http-executor)。

用户提供 URL 时校验协议、目的地址与内网访问策略，防止 SSRF；不要无差别记录 token、cookie、密码及错误响应体。

---

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-http-executor"></a>
<!-- source: doc/tools/http-executor.md -->
<a id="ai-tools-http-executor-http-执行器规范与替换"></a>
## HTTP 执行器规范与替换

[文档首页](../README.md) / [常用工具](../tools/README.md) / [HTTP 基础用法](#ai-tools-http)

统一调用方式，默认使用现有 RestClient 实现；业务方只替换 HttpExecutor，不重写链式工具类。类型均位于 `com.yulinlin.data.http`，第一版继续复用 Spring 的 HttpMethod、HttpHeaders、MediaType，不额外增加一套同义类型。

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

所需导入：`org.springframework.web.client.RestClient`、`tools.jackson.databind.ObjectMapper` 和本包的 HttpExecutor、RestClientHttpExecutor、HttpRequestProperties。传入自定义 JDK HttpClient 的完整 SSL/代理配置案例见[自定义客户端与生命周期](#ai-tools-http-自定义客户端与生命周期)。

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

下一步：[HTTP 基础用法](#ai-tools-http) / [工具目录](../tools/README.md)。

---

<a id="ai-tools-reflection"></a>
<!-- source: doc/tools/reflection.md -->
<a id="ai-tools-reflection-反射复制与深克隆"></a>
## 反射复制与深克隆

[文档首页](../README.md) / [常用工具](../tools/README.md)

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
- 基于 MethodHandle；Kryo 不是 lang 的克隆后端。
- 性能实测必须看相同模型、粒度和环境；历史 JMH 数据在 [内部维护](../operations/clone-benchmark.md#历史克隆基准)，不作当前通用排名。

---

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-json"></a>
<!-- source: doc/tools/json.md -->
<a id="ai-tools-json-json-转换"></a>
## JSON 转换

[文档首页](../README.md) / [常用工具](../tools/README.md)

常用 JSON 转换方式与泛型类型。

<a id="ai-tools-json-本页导航"></a>
### 本页导航

- [JSON 转换](#ai-tools-json-json-转换-1)

<a id="ai-tools-json-json-转换-1"></a>
### JSON 转换

```java
import tools.jackson.core.type.TypeReference;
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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-value"></a>
<!-- source: doc/tools/value.md -->
<a id="ai-tools-value-日期数字与字符串工具"></a>
## 日期、数字与字符串工具

[文档首页](../README.md) / [常用工具](../tools/README.md)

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

`Money` 固定两位缩放，`Coin` 固定一位缩放，编码按十进制字面值截断（`Money.of(0.29)` 编码为 `29`，`1.239` 为 `123`），自动建表时存为整数列；两者都继承 `Currency<Double>` 并实现 `CodeObject<Long>`。由于内部是 `Double`，不适合要求严格十进制精度、超大金额或复杂舍入的财务场景，这些场景使用 `BigDecimal`。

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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-local-cache"></a>
<!-- source: doc/tools/local-cache.md -->
<a id="ai-tools-local-cache-轻量缓存与资源池"></a>
## 轻量缓存与资源池

[文档首页](../README.md) / [常用工具](../tools/README.md)

ExpiryMap、SmartCache 与 ResourcePool，不等同于 ORM 缓存。

<a id="ai-tools-local-cache-本页导航"></a>
### 本页导航

- [轻量缓存与资源池](#ai-tools-local-cache-轻量缓存与资源池-1)
- [ExpiryMap](#ai-tools-local-cache-expirymap)
- [SmartCache](#ai-tools-local-cache-smartcache)
- [ResourcePool](#ai-tools-local-cache-resourcepool)

<a id="ai-tools-local-cache-轻量缓存与资源池-1"></a>
### 轻量缓存与资源池

这些类不替代 [ORM 查询缓存](cache.md#ai-cache-query)。它们只管理当前 JVM 内的普通对象。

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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-concurrency"></a>
<!-- source: doc/tools/concurrency.md -->
<a id="ai-tools-concurrency-线程调度与事件"></a>
## 线程、调度与事件

[文档首页](../README.md) / [常用工具](../tools/README.md)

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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-types"></a>
<!-- source: doc/tools/types.md -->
<a id="ai-tools-types-lambda泛型与包扫描"></a>
## Lambda、泛型与包扫描

[文档首页](../README.md) / [常用工具](../tools/README.md)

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

`BaseGeneric`、`GenericClass`、`GenericField`、`GenericMethod` 是链式泛型模型；只需要解析类型时优先用 `GenericUtil`。`GenericClass.newInstance` 同样使用 `ClassValue` 缓存，不阻止类加载器卸载。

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

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。

---

<a id="ai-tools-serialization"></a>
<!-- source: doc/tools/serialization.md -->
<a id="ai-tools-serialization-序列化元组与扩展-spi"></a>
## 序列化、元组与扩展 SPI

[文档首页](../README.md) / [常用工具](../tools/README.md)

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
| DateTimeJsonFormat、MoneyJsonFormat、CoinJsonFormat | Jackson serializer/deserializer 工厂 | 通常直接注册 YulinlinSimpModule |
| LongAdderJsonFormat、DoubleAdderJsonFormat | Adder JSON 数值格式 | 通常直接注册 YulinlinSimpModule |
| DateTimeStrJsonSerializer、EnumSerializer、EnumFormat | 可选展示/枚举格式 | 必须显式配置，不会由默认模块自动启用 |
| IEnum | label/value 枚举约定 | ORM EnumCoder 会优先持久化 value |
| CryptoDataResponse | 响应 data 可被安全模块替换的契约 | starter 的 R 已实现；普通项目按需实现 |

---

下一步：返回[常用工具主题目录](../tools/README.md)按需选择相关专题。
