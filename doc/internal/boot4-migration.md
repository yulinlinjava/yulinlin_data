# 4.0 业务迁移说明（Spring Boot 4.1）

[文档首页](../README.md) / [内部维护](README.md) / [4.0 迁移规划](boot4-plan.md)

**状态：`4.0` 分支的候选说明，随迁移验证更新。** 本页列出业务从 3.x（Boot 3.5、Jackson 2）升级到 4.0（Boot 4.1、Jackson 3）时需要改动的依赖、代码和配置，以及已经验证过的组合。

<a id="baseline"></a>
## 版本基线

| 项目 | 3.x | 4.0 |
| --- | --- | --- |
| JDK | 25 | 25 |
| Spring Boot | 3.5.16 | 4.1.3（4.0.x 开源维护 2026-12-31 结束，不作为基线） |
| Spring Framework | 6.2 | 7.0 |
| Jackson | 2.x（`com.fasterxml.jackson`） | 3.1（`tools.jackson`），注解仍为 `com.fasterxml.jackson.annotation` |
| 框架制品版本 | `3.0` | `4.0`，同一应用内所有 `com.yulinlin` 模块使用同一版本 |

`security-sa-token`、`oracle`、`generate` 已在 4.0 移除。`security-risk` 暂不随 4.0 发布。

<a id="dependencies"></a>
## 依赖坐标

| 3.x 写法 | 4.0 写法 | 说明 |
| --- | --- | --- |
| 父 POM `spring-boot-starter-parent:3.5.x` | `spring-boot-starter-parent:4.1.x` | 框架根 POM 不再向子模块统一引入 `spring-boot-starter`，各模块声明自己用到的依赖 |
| `spring-boot-starter-web` | `spring-boot-starter-webmvc` | 旧名称在 Boot 4 中已弃用 |
| `spring-boot-starter-aop` | `spring-boot-starter-aspectj` | Boot 4 中旧名称已移除 |
| `druid-spring-boot-3-starter` | `druid-spring-boot-4-starter` | 自动配置类改为 `com.alibaba.druid.spring.boot4.autoconfigure.DruidDataSourceAutoConfigure` |
| `com.fasterxml.jackson.core:jackson-databind` | `tools.jackson.core:jackson-databind` | `jackson-core`、`dataformat-*`、`module-*` 同样换组，版本由 Boot 管理 |
| `com.networknt:json-schema-validator:2.x` | `3.0.x` | 3.x 基于 Jackson 3 |

`security-jwt` 依赖的 `jjwt-jackson` 仍使用 Jackson 2，只在签发和解析令牌时使用，不影响应用的 JsonMapper。

### 框架模块坐标与包名

4.0 起所有模块的 artifactId 加 `yulinlin-` 前缀（如 `starter` → `yulinlin-starter`、`mysql` → `yulinlin-mysql`），groupId 仍为 `com.yulinlin`。建议导入 `com.yulinlin:yulinlin-bom:4.0` 统一版本，用法见[模块选择与版本](../start/modules.md#统一版本bom)。

包名统一收敛到 `com.yulinlin.data.*`，业务代码需要批量替换 import：

| 3.x 包名 | 4.0 包名 |
| --- | --- |
| `com.yulinlin.jdbc`（含 `.h2`、`.mysql`、`.postgresql`、`.sqlite`） | `com.yulinlin.data.jdbc` |
| `com.yulinlin.elasticsearch` | `com.yulinlin.data.elasticsearch` |
| `com.yulinlin.sync` | `com.yulinlin.data.sync` |
| `com.yulinlin.repository` | `com.yulinlin.data.repository` |
| `com.yulinlin.common` | `com.yulinlin.data.common` |
| `com.yulinlin.starter` | `com.yulinlin.data.starter` |
| `com.yulinlin.monitor` | `com.yulinlin.data.monitor`（页面相关类在 `.web`） |
| `com.yulinlin.security`（含 `.jwt`、`.risk`） | `com.yulinlin.data.security` |
| `com.yulinlin.mcp` | `com.yulinlin.data.mcp` |
| `com.yulinlin.data.core.http` | `com.yulinlin.data.http`（新模块 `yulinlin-http-client`） |
| `com.yulinlin.data.core.cache` 中 cache-core 的类（`Cache`、`CacheClient`、`QueryCache` 等） | `com.yulinlin.data.cache` |

`com.yulinlin.data.core`、`com.yulinlin.data.lang` 不变。同时检查：
- 日志配置中按包名设置的级别，例如 `logging.level.com.yulinlin.jdbc` 改为 `logging.level.com.yulinlin.data.jdbc`。
- 按包名排除的自动配置、`@ComponentScan` 或切面表达式。
- Redis、Ehcache 等外部缓存中如果存有框架类型的序列化数据，升级后清空一次。

<a id="code"></a>
## 需要重新编译的扩展点

直接在 Java 签名中使用 Jackson 类型的业务代码都要改包名并重新编译。

| 扩展点 | 4.0 变化 |
| --- | --- |
| 自定义序列化器 | `JsonSerializer`/`JsonDeserializer`/`SerializerProvider` 改为 `ValueSerializer`/`ValueDeserializer`/`SerializationContext`，方法不再声明 `IOException` |
| 异常处理 | `JsonProcessingException`/`JsonMappingException` 改为非受检的 `JacksonException`/`DatabindException`。只包住 Jackson 调用的 `catch (IOException)` 无法编译，需要改成 `JacksonException` |
| `JsonNode` | `fields()`/`fieldNames()` 改为 `properties()`/`propertyNames()`，`TextNode` 改为 `StringNode`，`asText()`/`isTextual()` 改为 `asString()`/`isString()`（旧名称已弃用） |
| `ObjectMapper` 配置 | mapper 不可变，`configure`/`registerModule`/`setDateFormat` 移到 `JsonMapper.builder()`；`copy()`/`copyWith()` 改用 `rebuild()` |
| MCP 自定义工具 | `ToolDefinition`、`ArgumentBinder`、`MethodHandler` 中的 `JsonNode`/`ObjectMapper` 均为 `tools.jackson` 类型 |
| `HttpResponse.bodyAs` 等 | 构造参数和返回中的 `ObjectMapper` 为 `tools.jackson` 类型 |

`JsonUtil` 新增两个方法：
- `JsonUtil.configure(builder)`：业务自建 mapper 时注册框架的日期、金额和计数类型编解码，以及默认日期格式。
- `JsonUtil.copySettings(from, builder)`：把已有 mapper 的模块和常用配置复制到 Smile 等其他格式的 Builder。

<a id="json"></a>
## JSON 默认行为

- `starter` 不再创建 `@Primary ObjectMapper`。框架以 `YulinlinSimpModule` Bean 的形式注册编解码，由 Boot 管理的 `JsonMapper` 自动加载。`JsonUtil` 绑定容器中唯一的 mapper。业务若定义了多个 mapper，`JsonUtil` 保留自身的默认实现。
- Boot 管理的 `JsonMapper` 使用 Jackson 3 的默认行为，与 3.x 的差异主要有：
  - 字段按字母顺序输出（`MapperFeature.SORT_PROPERTIES_ALPHABETICALLY` 默认开启）。依赖字段顺序的客户端或签名逻辑需要核对。
  - 基本类型字段收到 `null` 时报错（`DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES` 默认开启）。
  - 需要沿用 Jackson 2 行为时，在业务配置中设置 `spring.jackson.use-jackson2-defaults=true`。
- 没有 Spring 环境时 `JsonUtil` 自带的 mapper，以及 Redis、Ehcache 缓存编解码，仍按 Jackson 2 的默认行为创建，保证旧缓存可以读回。

<a id="config"></a>
## 配置差异

`spring.autoconfigure.exclude` 及代码中按字符串引用的自动配置类需要改为 Boot 4 的包名：

| 3.x | 4.0 |
| --- | --- |
| `org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration` | `org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration` |
| `org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration` | `org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration` |
| `org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration` | `org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration` |
| `org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration` | `org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration` |
| `org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration` | `org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration` |
| `org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration` | `org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration` |
| `com.alibaba.druid.spring.boot3.autoconfigure.DruidDataSourceAutoConfigure` | `com.alibaba.druid.spring.boot4.autoconfigure.DruidDataSourceAutoConfigure` |

Boot 只对类路径上存在、但不是自动配置的类报错。写错或沿用旧类名的排除项会被静默忽略，需要逐项核对。框架内的 ORM 事务过滤器和 H2、SQLite 本地模式过滤器已同步更新。

`yulinlin.*` 配置项和默认值在 4.0 中没有变化。

<a id="verified"></a>
## 已验证组合

2026-12-17，JDK 25.0.5、Boot 4.1.3、Jackson 3.1.8，提交 `3d359ea` 及其后续修正：

| 场景 | 结果 |
| --- | --- |
| 全量编译（`admin` 测试除外） | 通过 |
| 单元测试 | 984 个，3 个失败（`H2TransactionFailureTest` 2 个、`EsCommandTest` 1 个），Boot 3.5 基线上同样失败 |
| PostgreSQL 16.15 集成测试（驱动 42.7.14） | 65 个通过 |
| Redis 7.0.15 集成测试（Lettuce 7.5） | 43 个通过 |
| Redis 缓存跨版本读取 | JSON、Smile、Kryo 三种格式，3.x 写 4.0 读、4.0 写 3.x 读均通过 |
| `admin` 以 H2 启动 | 启动无告警，只建一个连接池，JWT 登录、身份恢复、未登录和无权限拒绝正常 |

<a id="limits"></a>
## 已知限制

- MySQL、SQLite、Elasticsearch 未在真实服务上回归，Ehcache 跨版本读取未单独测试（编解码实现与 Redis 相同）。
- Boot 4.2 尚未验证。
- `admin` 初始管理员登录后角色和权限为空，所有受保护接口返回 403。Boot 3.5 基线上也是这样，不是本次升级引起的。
- `admin` 的测试引用了未入库的 `UserInfoEntity`，在干净检出中无法编译。
