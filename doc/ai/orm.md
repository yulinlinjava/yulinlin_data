# yulinlin-data AI 指南：ORM 开发

> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。

本文件包含核心规则和「ORM 开发」主题。任务涉及多个主题时，同时上传对应的几个文件。

适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。

代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。

## 本文件目录

- [AI 使用规则](#ai-start-ai-rules)
- [模块选择与版本](#ai-start-modules)
- [实体映射与最小模型](#ai-orm-entity)
- [插入、更新与删除](#ai-orm-crud)
- [查询条件、分页与结果](#ai-orm-query)
- [全文检索与高亮](#ai-orm-search)
- [SQL JOIN](#ai-orm-join)
- [自定义 SQL](#ai-orm-raw-sql)
- [统计分析](#ai-orm-analytics)
- [请求与结果过滤器](#ai-orm-filters)
- [Repository 接口](#ai-orm-repository)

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
| 接口式 Repository（方法名推导查询） | repository，见 [Repository](#ai-orm-repository) |
| 实体基类、Model Wrapper、树和 ID | common |
| 示例或基准 | admin，不作为业务依赖 |

框架不提供 MongoDB 模块；文档型数据建议使用 PostgreSQL 的 jsonb 整字段存储，见 [PostgreSQL JSON 整字段存储](datasources.md#ai-datasources-postgresql-json-整字段存储)。

依赖应来自团队制品仓库或同一份源码的发布产物，不假设已发布 Maven Central。同组模块保持相同版本和构建来源。Lombok 示例需要业务项目提供 Lombok 与注解处理；不使用它时手写 getter/setter。

只需要 HTTP 工具时单独引入 http-client，它只依赖 lang、spring-web 和 Jackson，不会带入 ORM 自动配置；core 不依赖 spring-web。只使用公共 JDBC Session 时，数据库模块不强制依赖 common/starter。

---

下一步：返回[快速开始主题目录](../start/README.md)按需选择相关专题。

---

<a id="ai-orm-entity"></a>
<!-- source: doc/orm/entity.md -->
<a id="ai-orm-entity-实体映射与最小模型"></a>
## 实体映射与最小模型

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

定义 DemoUser，后续 CRUD 示例沿用这个模型。

<a id="ai-orm-entity-本页导航"></a>
### 本页导航

- [最小实体和配套表](#ai-orm-entity-最小实体和配套表)

<a id="ai-orm-entity-最小实体和配套表"></a>
### 最小实体和配套表

以下完整类放在 `demo/domain/DemoUser.java`，提供无参构造和 getter/setter。IdEntity 提供 String 主键及插入前的应用侧 ID 生成。

```java
package demo.domain;

import com.yulinlin.data.common.domain.IdEntity;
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

MySQL/PostgreSQL/SQLite/H2 若已按[Schema 专题](datasources.md#ai-datasources-schema)配置启动扫描，DemoUser 由应用启动阶段创建/校验；否则必须提前准备。下列 DDL 只在自己的示例数据库执行，不把它当作生产迁移脚本：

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

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-crud"></a>
<!-- source: doc/orm/crud.md -->
<a id="ai-orm-crud-插入更新与删除"></a>
## 插入、更新与删除

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

完整 CRUD Service，以及写入和查询缓存的交互。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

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
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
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

大批量才考虑 `.batch()`；连接数量、提交大小和原子性限制见[批量与多连接写入](write-sync.md#ai-write-sync-batch-批量与多连接写入)。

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

普通数字和 `BigDecimal` 保留数字参数，`BigInteger` 精确转换为 `BigDecimal`；`AtomicInteger/AtomicLong/LongAdder/DoubleAdder` 在 SQL 参数生成时取值。其他自定义 `Number` 使用已注册的编码器，编码结果必须是 JDBC 支持的数字，否则在执行 SQL 前报错。此规则针对普通更新 Wrapper，不改变 [EntityCounter](write-sync.md#ai-write-sync-counter) 的独立类型限制，也不会自动迁移现有数据库列类型。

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

写 Wrapper 只提供 `clearCache(boolean)` 控制缓存清理。一般业务保留默认 `true`；只有明确接受数据在 TTL 内短暂陈旧时才关闭。回滚或执行失败不清理缓存。`clear-on-write` 属于可选缓存 Provider；未引入 `cache-caffeine`、`cache-ehcache` 或 `cache-redis` 时不会启用该配置，写路径也不会解析失效 namespace。详细规则见[查询缓存专题](cache.md#ai-cache-invalidation-失效和一致性)。

---

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-query"></a>
<!-- source: doc/orm/query.md -->
<a id="ai-orm-query-查询条件分页与结果"></a>
## 查询条件、分页与结果

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

使用 Wrapper 与查询条件对象构建页面查询。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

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
| useIndex("idx_name", ...) | 仅 H2 生效，支持普通/分组查询、分页及派生 count；MySQL、PostgreSQL 等其他后端忽略合法提示、不报不支持错误，继续由数据库自动选择索引，详见 [H2 索引提示](datasources.md#ai-datasources-h2-index-hint) |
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

Model 层只有实体泛型 `E`：`ModelConditionWrapper<E>`、各 `BaseModel...Wrapper<E>` 和各 `Model...Wrapper<E>` 都不暴露条件实现类型或自身类型。通过普通方法覆写返回具体 Wrapper，查询条件后仍可调用 `selectList()`／`selectPage()`／`exist()`，更新和删除条件后仍可调用 `execute()`；条件构建和执行逻辑仍复用基类。

```java
ModelSelectWrapper<DemoUser> query = ModelSelectWrapper.newInstance(DemoUser.class)
        .eq(DemoUser::getStatus, 1)
        .orderBy(order -> order.orderByAsc("username"))
        .page(1, 15);
boolean exists = query.exist();
```

`where`、`and`、`or`、`not` 和分组 `having` 的 Model 回调统一接收 `IConditionWrapper<E>`；底层 Wrapper 的 `where`／`having` 也支持复用这个接口类型的消费者。Model 查询的排序回调接收 `BaseModelSelectWrapper<E>`；`apply` 回调接收 `ISelectWrapper<E>` 或 `IGroupWrapper<E>`，查询 `fieldMeta` 接收 `IAsFieldListWrapper<E>`，不要求调用方指定具体实现类型。

布尔条件语义：条件接口的无参 `and()`／`or()`／`not()` 返回新建子组；消费者重载返回父条件，便于继续追加同级条件。`and(已有条件)` 合并已有条件树，可以接收 `IConditionWrapper<?>`；Lambda 属性方法仍按实体 `E` 检查类型。`struct()` 用于构建条件结构，`meta(...)` 用于元数据。

条件变量统一声明为 `IConditionWrapper<E>`，例如 `new ConditionManager<E>().eq(...)` 的结果用 `IConditionWrapper<E>` 接收，不要声明为 `ConditionManager<E>`。Model Wrapper 的显式工厂调用写成 `ModelSelectWrapper.<E>newInstance(...)`，通常直接省略类型参数。自定义子类若新增专有链式方法，可自行覆写所需方法并返回子类类型。

<a id="ai-orm-query-底层-wrapper-与工厂"></a>
### 底层 Wrapper 与工厂

底层查询、分组、插入、更新、删除接口统一为 `ISelectWrapper<E>`、`IGroupWrapper<E>`、`IInsertWrapper<E>`、`IUpdateWrapper<E>`、`IDeleteWrapper<E>`。字段、更新字段、投影、指标和聚合组件同样只有实体类型 `E`，调用方不需要传入实现类型。对应抽象实现和内置具体实现也只有 `E`。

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

共用能力接口保留简单返回类型参数，例如 `ITableWrapper<R>`、`IPageWrapper<R>`、`ISortWrapper<E, R>`、`IWhereWrapper<E, R>`、`IHavingWrapper<E, R>`、`IJoinWrapper<E, R>` 和 `IMetaNode<R>`。这里的 `R` 只表示所属 Wrapper 的返回类型，没有递归泛型约束。内置具体类用协变返回 `SelectWrapper<E>` 等具体类型。

工厂显式类型参数只传实体；回调参数使用上表的接口类型。公共接口不承诺返回某个指定的条件／字段实现，但支持注册自定义 Wrapper 工厂、继承抽象实现及覆写组件创建方法。自定义子类需要自己的链式返回类型时覆写相应方法。

传入已有条件的查询重载 `select.where(condition)` 会把条件加入查询，保留原条件树。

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

JDBC 普通查询的 `count()` 和 `selectPage()` 总数直接使用 `COUNT(1)`，保留查询的 FROM、JOIN/ON 和 WHERE，不额外包装子查询。例如对 DemoUser 按状态计数，SQL 结构如下（省略方言的标识符引号）：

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

<a id="ai-orm-query-explain-plan"></a>
<a id="ai-orm-query-查看执行计划"></a>
#### 查看执行计划

`ModelSelectWrapper`、`ModelGroupWrapper` 和 `QueryRequest` 提供 `explain()`、`explainCount()`，返回 `List<Map<String, Object>>`。**H2、MySQL、PostgreSQL 支持这两个入口，均只发送普通 `EXPLAIN`，不启用 `ANALYZE`。** 其他内置后端明确报不支持，不会回退执行原查询。

下面沿用 [DemoUser 模型](#ai-orm-entity)；把组名改为 `h2` 或 `postgresql` 即可查看对应数据源的计划：

```java
import com.yulinlin.data.common.model.ModelSelectWrapper;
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

业务页面查询优先定义 `XxxPo extends PagePo`，在子类业务字段上声明 `@JoinWhere`，一次复用条件、分页与排序。完整的 `PayChannelPo`、Controller 和 `ISuperService.page(po)`示例见[Common 业务开发：页面查询对象](practice.md#ai-practice-models-页面查询对象pagepo--joinwhere)。本节只解释对象条件如何转换为 WHERE，也适用于不分页的独立查询 DTO。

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

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-search"></a>
<!-- source: doc/orm/search.md -->
<a id="ai-orm-search-全文检索与高亮"></a>
## 全文检索与高亮

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

统一 match/highlight API、中文分词和数据库差异。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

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

只有同一查询中实际出现原生 `match(field, ...)` 的字段才调用 `ts_headline`。单独写 `highlight()`、字段未声明 `fullText=true`、原始 SQL查询，都会返回普通原字段。计数只解析 WHERE，不生成高亮表达式。公共高亮标记与片段设置在 `yulinlin.postgresql.highlight`，PostgreSQL 专属摘要长度在 `yulinlin.postgresql.full-text`；pg_jieba 的安装和完整 YAML 见[PostgreSQL 中文全文检索](datasources.md#ai-datasources-postgresql-postgresql-中文全文检索)。

MySQL、SQLite、H2 当前把 `match()` 解释为 `%关键词%` LIKE，并忽略 `highlight()`；这只是兼容回退，大表检索应改用 PostgreSQL 原生全文能力或 Elasticsearch。Elasticsearch 的 `match()` 使用原生 MatchQuery。

---

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-join"></a>
<!-- source: doc/orm/join.md -->
<a id="ai-orm-join-sql-join"></a>
## SQL JOIN

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

SQL 联表查询；与应用侧 JoinQuery 关联加载区分。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

<a id="ai-orm-join-本页导航"></a>
### 本页导航

- [SQL JOIN](#ai-orm-join-sql-join-1)

<a id="ai-orm-join-sql-join-1"></a>
### SQL JOIN

SQL JOIN 与[应用侧 JoinQuery](relations.md#ai-relations-query) 不是同一功能。以下完整投影类假设 sys_user、sys_dept 表存在，列名与示例一致；使用 Lombok 生成访问方法：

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

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-raw-sql"></a>
<!-- source: doc/orm/raw-sql.md -->
<a id="ai-orm-raw-sql-自定义-sql"></a>
## 自定义 SQL

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

QueryRequest 和 ExecuteRequest 的参数化原始 SQL。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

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

自定义 SQL 不触发建表，`setFromClass` 也不承担 Schema 初始化。MySQL/PostgreSQL/SQLite/H2 的结构只由启动扫描处理；原始 SQL 涉及但没有扫描实体的表，应由迁移脚本创建。`entityClass` 仅决定查询结果如何解码。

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

<a id="ai-orm-raw-sql-json-raw-sql"></a>
<a id="ai-orm-raw-sql-json-字段与原生-sql"></a>
#### JSON 字段与原生 SQL

JDBC ORM 的职责是字段映射、参数编解码、SQL 执行和结果映射。Map、List、对象与 JSON 的整字段编解码；可以用 `.field("payloadData", value)` 替换整个 JSON 字段，再通过普通实体查询读取。

框架不做 JSON 路径查询和 JSON 局部更新：

- `.eq("payload->name", value)`、`.field("payload->name", value)` 等字段名路径语法在 JDBC 解析时直接报错，包括投影、条件、排序、聚合及更新；不会忽略条件、降级成整字段操作或生成路径 SQL。值中包含 `->` 不受影响。
- 字段解析只看字段名，不根据比较值推断 JSON 类型；自定义方言实现 `NameParse.resolve(name, params)`。
- 条件 Wrapper 只提供普通字段与 AND/OR/NOT 分组，没有 `nested(...)` 入口。
- JSON 路径读写用下面的参数化原生 SQL。

ES 同样不把点路径条件改写成 nested 查询。需要 ES nested 查询时，使用 [ES 原生查询命令](datasources.md#ai-datasources-elasticsearch-native-command)，或直接使用 Elasticsearch 原生客户端；详见 [ES 查询能力边界](datasources.md#ai-datasources-elasticsearch-查询能力边界)。

数据库自身的 JSON 操作仍可通过 `QueryRequest` / `ExecuteRequest` 执行。以下是 **PG 专用**示例，表和实体沿用 [PG JSON 整字段存储](datasources.md#ai-datasources-postgresql-json-整字段存储)：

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

这里的路径和 SQL 由开发者明确编写，业务值用 `#{...}` 绑定；不要把前端输入拼接进 SQL，也不要用 `${...}` 传业务值。局部写入的新值显式 JSON 序列化：字符串、数字、对象的 JSON 类型由调用方决定，框架不猜测。PG 的 `jsonb_set` 不自动补中间父路径，SQL NULL 文档也不自动变为对象；这些由业务和数据库原生规则决定。其他数据库需要自己的 SQL，不进行跨库翻译。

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
| Elasticsearch | JSON 字符串、`Map` 或 `JsonNode` | 只支持查询，见 [ES 原生查询命令](datasources.md#ai-datasources-elasticsearch-native-command) |

ES 命令的参数：值恰好是 `"#{名称}"` 的字符串节点会被替换成参数值。替换发生在 JSON 节点上，不做文本拼接，参数里的引号不会改变命令结构。缺少参数，或传入了命令中没有用到的参数，都会报错。

---

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-analytics"></a>
<!-- source: doc/orm/analytics.md -->
<a id="ai-orm-analytics-统计分析"></a>
## 统计分析

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

指标、分组、日期筛选和统计结果模型。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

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

指标接口提供 `count`、`distinctCount`、`sum`、`avg`、`min`、`max` 及对应 `field(MetricsEnum, ...)` 入口。需要嵌套文档统计时使用目标后端原生能力，不将普通字段聚合当成嵌套聚合。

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
import com.yulinlin.data.common.model.ModelGroupWrapper;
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
import com.yulinlin.data.common.model.ModelGroupWrapper;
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
import com.yulinlin.data.common.model.ModelGroupWrapper;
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

H2 2.3.232 对计算型分组键直接用于 HAVING 的处理存在兼容问题，简单地把别名展开成原表达式也可能报“列必须出现在 GROUP BY 中”。H2 解析器按以下规则生成 SQL：

- `GROUP BY` 使用完整分组表达式，避免结果别名与原列同名时误按原列分组。
- HAVING 中的分组键别名转换为 `MIN(分组表达式)`。分组表达式在同组内取值相同，因此值和 `NULL` 语义保持不变；不会把条件提前到 WHERE。
- HAVING 中的指标别名还原为原聚合表达式，例如 `SUM(metrics)`、`COUNT(...)`，不会生成 `MIN(SUM(...))` 这类嵌套聚合。
- 排序继续使用输出别名，分页发生在 HAVING 过滤之后；分组计数也复用相同的 HAVING 规则。

以上转换只针对 H2 自动生成的别名条件，不修改实体属性或源数据，也不改变 MySQL / PostgreSQL / SQLite 的别名策略。手写 `expression(...)` 是目标数据库的原生 SQL，不会自动重写其中的别名。

[H2 HAVING 回归测试](../../h2/src/test/java/com/yulinlin/data/jdbc/h2/parse/group/H2HavingAliasTest.java)在 H2 内存库执行生成的 SQL，覆盖注解与链式入口、全部日期维度、数值区间、原值分组、全部指标类型、原列同名别名、多个分组维度、WHERE / HAVING 区分、嵌套条件、NULL、排序分页、分组计数、参数绑定及请求间隔离。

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

H2 先将源值和步长都转换为 `DECFLOAT`，再按下式计算。这里的 `r` 是带源值符号的余数，不是数学上的非负模：

```text
v = CAST(column AS DECFLOAT)
r = MOD(v, CAST(step AS DECFLOAT))
upper = v - r + CASE WHEN r < 0 THEN 0 ELSE step END
```

负数且不在整边界时，去掉负余数已经得到上界；余数为 0 时（包括负整边界、零、正整边界）必须再加一步长。两侧均转为 `DECFLOAT` 是必要的，因为 H2 的 `MOD` 结果类型取决于除数类型，只转换源值仍可能丢失小数余数。这里不使用二进制 `DOUBLE` 或固定小数位截断；类型与函数说明见 [H2 数值类型](https://www.h2database.com/html/datatypes.html#decfloat_type)、[H2 MOD](https://www.h2database.com/html/functions.html#mod)。

例如步长 `10` 时 `-1 → 0`、`9 → 10`、`19 → 20`、`9.99 → 10`、`-10.01 → -10`，`NULL` 保持 `NULL`。

PostgreSQL 采用同一余数公式，但 `v = CAST(column AS numeric)`、`r = MOD(v, step)`，不用除法，避免边界附近的商被舍入：步长 `3` 时，`2.99999999999999999999` 返回 `3`，恰好 `3` 返回 `6`。高精度负数、极大整数和 NULL 遵循同样的数学规则。

[PostgreSQL 集成测试](../../postgresql/src/test/java/com/yulinlin/data/jdbc/postgresql/PostgresqlAggregationIntegrationTest.java)在真实 PostgreSQL 18 上覆盖正负边界、高精度小数、极大整数、600 组固定种子随机数值/步长、六种日期分组、HAVING 别名与源列同名、分页排序及分组计数。运行方式见 [PostgreSQL 回归测试](datasources.md#ai-datasources-postgresql-运行-postgresql-回归测试)；未提供测试库 URL 时会跳过集成用例。

回归覆盖：[MySQL 季度测试](../../mysql/src/test/java/com/yulinlin/data/jdbc/mysql/parse/group/MysqlQuarterAggregationTest.java)覆盖全部月份、季度切换、跨年和闰日，并比较注解与链式查询；日期边界 SQL 在 H2 MySQL 兼容模式运行，不等同于真实 MySQL 服务集成验证。[H2 区间测试](../../h2/src/test/java/com/yulinlin/data/jdbc/h2/parse/group/H2IntervalAggregationTest.java)在 H2 内存库执行实际生成 SQL，覆盖正负整边界、小数、高精度数值、大整数、不同步长、无效步长、`NULL`、组合查询、分组键排序与指标 HAVING。

H2 分组键在 HAVING 中的写法、生成规则与回归测试见上面的 [H2 的 HAVING 别名处理](#ai-orm-analytics-h2-的-having-别名处理)。

以上示例假定日期值已经处于期望的统计时区。日期分组 API 没有统一的时区参数，不负责替所有数据库统一时区；带时区类型、数据库会话时区与存储方式需按具体模块验证。TEXT 日期须统一格式与时区，H2 / PostgreSQL 的当前解析器会转为 `TIMESTAMP`；TEXT 数字的比较、排序和聚合不能直接当作原生数值列。自定义函数和表达式始终按目标库语法编写。

实现核对入口：[注解默认值](../../core/src/main/java/com/yulinlin/data/core/anno/JoinAggregations.java)、[链式接口](../../core/src/main/java/com/yulinlin/data/core/wrapper/IAggregationsWrapper.java)、[MySQL 日期](../../mysql/src/main/java/com/yulinlin/data/jdbc/mysql/parse/group/DateParse.java)、[MySQL 区间](../../mysql/src/main/java/com/yulinlin/data/jdbc/mysql/parse/group/IntervalParse.java)、[PostgreSQL 日期](../../postgresql/src/main/java/com/yulinlin/data/jdbc/postgresql/parse/group/DateParse.java)、[PostgreSQL 区间](../../postgresql/src/main/java/com/yulinlin/data/jdbc/postgresql/parse/group/IntervalParse.java)、[H2 日期](../../h2/src/main/java/com/yulinlin/data/jdbc/h2/parse/group/DateParse.java)、[H2 区间](../../h2/src/main/java/com/yulinlin/data/jdbc/h2/parse/group/IntervalParse.java)、[SQLite 支持边界](../../sqlite/src/main/java/com/yulinlin/data/jdbc/sqlite/SqliteParseManager.java)、[Elasticsearch 日期](../../elasticsearch/src/main/java/com/yulinlin/data/elasticsearch/parse/group/DateParse.java)、[Elasticsearch 区间](../../elasticsearch/src/main/java/com/yulinlin/data/elasticsearch/parse/group/IntervalParse.java)、[Elasticsearch 结果转换](../../elasticsearch/src/main/java/com/yulinlin/data/elasticsearch/util/AggregationUtil.java)。

---

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-filters"></a>
<!-- source: doc/orm/filters.md -->
<a id="ai-orm-filters-请求与结果过滤器"></a>
## 请求与结果过滤器

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

查询和写入使用独立接口，对象后置增强统一使用 `afterRow`，全部由 RouteSession 调用。

示例基础模型见[实体映射与最小模型](#ai-orm-entity)，数据库配置见[数据源](../datasources/README.md)。

<a id="ai-orm-filters-本页导航"></a>
### 本页导航

- [请求与结果增强（过滤器）](#ai-orm-filters-请求与结果增强过滤器)
- [查询拦截与对象增强](#ai-orm-filters-查询拦截与对象增强)
- [写入拦截](#ai-orm-filters-写入拦截)
- [流式查询与过滤器](#ai-orm-filters-流式查询与过滤器)
- [按实体匹配与自定义管理器](#ai-orm-filters-按实体匹配与自定义管理器)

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

<a id="ai-orm-filters-按实体匹配与自定义管理器"></a>
### 按实体匹配与自定义管理器

查询使用 `IQueryFilter.beforeQuery/afterRow`，写入使用 `IWriteFilter.beforeWrite/afterWrite`；整列表处理（排序、汇总等）在业务拿到查询结果后进行。需要按实体匹配时，直接在查询或写入过滤器中实现 test：

```java
@Override
public boolean test(String group, com.yulinlin.data.core.request.BaseRequest request) {
    Class<?> type = request.getEntityClass();
    return type != null && DemoUser.class.isAssignableFrom(type);
}
```

此例匹配 DemoUser 及其子类；只匹配某个具体类型可使用 `type == DemoUser.class`。这里的 entityClass 是返回/操作对象类型；要按底层映射实体筛选，则使用 request.getFromClass()。

afterRow、afterWrite 都返回 void，不能替换整个 List/Page 或改写 count/影响行数。列表和流式共享同一个 `IQueryFilter.afterRow`：RouteSession 对 List/Page 中的非 null 对象逐条调用管理器 afterRow，保留原容器、total 和 extra；count 和执行计划不经过对象增强。

直接自定义 IFilterManager 时分别实现 beforeQuery、beforeWrite、afterRow、afterWrite：前置方法默认返回原请求，两个后置方法默认无操作。`checkSelectEach(String group, QueryRequest<?> request)` 默认允许，自定义管理器若依赖关联加载或额外 SQL，可覆盖该方法并抛出异常。替换管理器后，过滤器和 InitFilter 的执行由自定义实现负责；一般直接注册过滤器 Bean，无需替换管理器。

---

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。

---

<a id="ai-orm-repository"></a>
<!-- source: doc/orm/repository.md -->
<a id="ai-orm-repository-repository-接口"></a>
## Repository 接口

[文档首页](../README.md) / [ORM 开发](../orm/README.md)

方法查询、缓存注解、多数据源与 Service 职责。

示例使用的基础模型见[实体映射与最小模型](#ai-orm-entity)；数据库配置见[数据源](../datasources/README.md)。

<a id="ai-orm-repository-本页导航"></a>
### 本页导航

- [Repository 接口](#ai-orm-repository-repository-接口-1)
- [方法名规则](#ai-orm-repository-方法名规则)
- [Service 与 Repository 的职责边界](#ai-orm-repository-service-与-repository-的职责边界)

<a id="ai-orm-repository-repository-接口-1"></a>
### Repository 接口

Repository 根据方法名生成普通 Wrapper 查询。引入模块后自动启用，无需扫描注解：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-repository</artifactId>
    <version>4.0</version>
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

<a id="ai-orm-repository-方法名规则"></a>
#### 方法名规则

方法名由前缀和条件组成，条件写成“字段名 + 条件关键字”，多个条件用 `And` / `Or` 连接：

| 前缀 | 操作 | 参数 | 返回 |
| --- | --- | --- | --- |
| `findBy`、`selectBy`、`searchBy`、`find` | 查询 | 按条件顺序 | `List<E>` 返回列表，其他类型返回单个对象或 null |
| `deleteBy`、`removeBy` | 按条件删除 | 按条件顺序 | 影响行数 |
| `updateBy` | 按条件更新 | 第一个参数是要写入的实体，之后按条件顺序 | 影响行数 |
| `insert`、`update` | 插入、按主键更新（`BaseRepository` 自带） | 实体或集合 | 影响行数 |

条件关键字：`Eq`、`Ne`、`Gt`、`Gte`、`Lt`、`Lte`、`Like`、`LikeRight`、`Match`、`In`、`Between`、`IsNull`。字段名写 Java 属性名、首字母大写，例如 `findByCreateTimeGte`。

```java
public interface DemoUserRepository extends BaseRepository<DemoUser> {
    List<DemoUser> findByStatusEqAndAgeGte(Integer status, Integer age);

    // And 优先于 Or：(name like 'a%' and age > ?) or age is null
    List<DemoUser> findByNameLikeRightAndAgeGtOrAgeIsNull(String prefix, Integer age);

    // Not 放在条件前面，只取反紧跟的一个条件：not(name = ?) and age >= ?
    List<DemoUser> findByNotNameEqAndAgeGte(String name, Integer age);

    int deleteByStatusEq(Integer status);

    // patch 中非空字段写入所有 status = ? 的行
    int updateByStatusEq(DemoUser patch, Integer status);
}
```

- `IsNull` 不消耗参数，其他关键字各消耗一个参数；`In` 传集合，`Between` 传两个元素的集合。
- 关键字按最长匹配，`Gte`、`Lte`、`LikeRight` 不会被拆成 `Gt`、`Lt`、`Like`。
- 方法名写错会在调用时直接报错，不会静默丢掉条件：例如字段后缺少关键字（`findByNameEqAge`）、参数个数不够、`Not` 后面没有条件。
- 字段名本身以 `And`、`Or`、`Not`、`In` 等关键字开头时（如 `order`、`index`、`notes`）会被误判，这类条件改用 Wrapper 或给方法传 `IConditionWrapper`。
- 子接口声明的删除、计数类方法（返回 `int`/`long`）从 `BaseRepository<E>` 的泛型取实体类型，接口不需要再写泛型。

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

下一步：返回[ORM 开发主题目录](../orm/README.md)按需选择相关专题。
