# yulinlin-data 4.0 迁移规划

[文档首页](../README.md) / [内部维护](README.md)

**状态：`4.0` 分支已切到 Spring Boot 4.1.3 与 Jackson 3（阶段 1–2 已提交），阶段 3–7 的行为验证进行中。** 4.0.x 开源维护 2026-12-31 结束，基线改为 4.1.x。 2026-12-17 依据提交 `4bf5651` 和工作区的 MCP 协议改动整理。当前可用版本以[模块选择与版本](../start/modules.md)为准。

**首版目标**是在 JDK 25、Spring Boot 4.1.x 上保留 ORM 的实体、Wrapper、事务入口与配置。**`security` 只定义协议，`security-jwt` 提供可选的轻量无状态实现。** 业务也可自行实现协议。先证明已有数据可以读写、业务扩展可以接入，再决定是否同时声明支持 Boot 4.1.x。

[分支与范围](#scope) · [实施顺序](#stages) · [关键改造](#changes) · [安全协议](#security-contract) · [验收矩阵](#verification) · [发布与回退](#release)

<a id="scope"></a>
## 分支与范围

| 维护线 | 框架制品 | 构建基线 | 维护范围 |
| --- | --- | --- | --- |
| `3.x` | `3.0` | JDK 25、Boot 3.5.16、Jackson 2 | 修复现有问题，保留 Boot 3 接入方式 |
| `4.x`（`4.0` 分支，验证后作为新的 `main`） | 制品版本 `4.0` | JDK 25、Boot 4.0.x、Spring Framework 7、Jackson 3 | 迁移与后续功能开发，单独验证 Boot 4.1.x |

1. **确定起点。** 盘点时 `3.x` 指向 `4bf5651`，本地 `main` 指向较早的 `a276f52`。建分支前复核提交差异，将工作区内 MCP 缓存提示、测试和文档整理成独立提交，确认两条线都包含这项修复。记录实际分支起点的提交号。
2. **隔离版本。** 保留的模块沿用 Maven 坐标和 Java 业务包名，靠制品版本区分。同一个应用内的 `com.yulinlin` 模块使用相同版本。共用修复按提交同步，Boot 适配代码分别维护。
3. **控制范围。** 保留 Model/Wrapper、Repository、`RouteSession`、`EntitySession`、保存点、代理更新、计数器、方言和自动建表语义，沿用 ORM 配置及默认值。安全实现及其配置按[安全协议](#security-contract)迁移。此次不重写 ORM，不扩展 MCP 协议能力，不增加新的业务存储实现。
4. **标出例外。** 直接在 Java 签名中使用 Jackson 2 的扩展需要迁移类型并重新编译。对外 JSON、数据库字段和 MCP 消息格式分别验收，不能以 Java 编译通过推断兼容。

<a id="stages"></a>
## 实施顺序

每个阶段独立提交。完成后在最后一列补充提交号、验证环境和结果，遇到阻塞时写明未通过的场景。

| 阶段 | 工作内容 | 完成条件 | 进度 |
| --- | --- | --- | --- |
| 0. 模块精简（仍在 Boot 3.5） | 移除 `security-sa-token`、`oracle`、`generate` 及旧 `mcp-data`、`mcp-script`；版本号改为 4.0；同步文档 | 构建清单与文档不再引用已删模块；业务在 Boot 3.5 上验证可用 | 已提交 `5cf9874`，未编译、未测试；`security-risk` 待重新设计 |
| 1. 固定基线 | 确定分支起点，留存 3.x 的依赖树、业务样例和脱敏数据，再调整父 POM 和模块版本 | 3.x 样例可以复现，4.x 各模块解析到同一套内部制品，列出待迁移依赖 | 已提交 `e3a559c`、`9983731`、`fba2ce8`：内部依赖改用 `${project.version}`，`security-risk` 暂不参与构建，父 POM 升到 Boot 4.1.3，根级 starter 拆到各模块，换包的自动配置类同步修改。3.x 依赖树与样例留存未做 |
| 2. 公共 JSON | 从 `lang` 的编解码模块入手，调整 `core` 的 HTTP 与 JSON 入口，核对 `common` 的传递依赖和 `starter` 的装配顺序 | 独立使用、Boot 默认装配、业务自定义 mapper 三种场景均符合格式约定 | 已提交 `3d359ea`：全部改用 Jackson 3，starter 改为注册模块交给 Boot 的 JsonMapper。JDK 25 全量编译通过，984 个单测 3 个失败（Boot 3.5 基线同样失败）。三种接入场景的 JSON 格式对比未做 |
| 3. ORM 与数据源 | 迁移 `jdbc`、各数据库、`elasticsearch`、`repository`、`data-sync` 的依赖及自动配置 | 本地库和外部数据源均按配置装配，事务只进入一次，历史 JSON 字段可回读 | 过滤器类名已随 `fba2ce8` 更新，`OrmTransactionAutoConfigurationTest` 通过。`f53d267` 起在真实 MySQL 8.0、PostgreSQL 16、SQLite 文件库、Elasticsearch 9.5.8、Redis 7 上跑 Boot 4 端到端测试，全量通过；同时修复 Repository 方法名解析和 ES 读写值编码。`254b842`、`ecd9d5c` 把 BigDecimal、Money/Coin 自动建成数值列。历史 JSON 回读待验证 |
| 4. 缓存、安全协议与监控 | 分离安全协议与可选 JWT 实现（Sa-Token 已在阶段 0 移除）。适配缓存编解码、Web MVC 和 SQL 监控 | 仅协议、JWT、业务自定义三种接入方式分别验证，受保护入口有实际鉴权。明确缓存共用或隔离方案 | 编译和单测通过（Redis/Ehcache 编解码已改用 Jackson 3）。跨版本缓存读取、安全协议与 JWT 拆分待做 |
| 5. MCP | 按 API、协议与认证、存储、Starter、工具模块的顺序迁移 | 自定义扩展能编译，客户端能发现与调用工具，权限和错误响应保持一致 | 编译和单测通过，networknt 升到 3.0.9。客户端联调待做 |
| 6. 应用验证 | 检查 `admin` 和最小业务工程，执行 Boot 4.0.x 回归 | 完成下方验收矩阵，记录未覆盖的外部服务，验证回退 | 待实施；`admin` 主代码可编译，测试依赖本地未入库的 `UserInfoEntity` |
| 7. 发布准备 | 用同一份 4.0 候选制品验证 Boot 4.1.x，整理依赖、配置和 SPI 变更说明 | 单独记录每个 Boot 版本的结果，发布文档只列已验证范围 | 待实施 |

<a id="changes"></a>
## 关键改造

### 收窄依赖

- [根 POM](../../pom.xml) 当前直接向所有子模块引入 `spring-boot-starter`。先按模块补齐直接使用的依赖，再移除根级通用 Starter。保留父 POM 统一管理第三方版本和编译插件。内部模块相互引用用 `${project.version}`，子模块的 `parent.version` 单独同步。
- 遵循 [Boot 4 的模块和 Starter 划分](https://docs.spring.io/spring-boot/4.0/reference/using/build-systems.html)。MVC 应用使用 `spring-boot-starter-webmvc`，需要 AspectJ 的模块使用 `spring-boot-starter-aspectj`。核对 JDBC、Redis、RestClient、校验器和测试模块的直接依赖，避免基础模块额外带入 Web 容器。
- `admin` 核对 Druid 数据源由谁创建，能独立建池的场景优先使用核心包，同步检查开发配置中的 Boot 3 排除项。保留 `monitor` 的 SQL 检测能力。

<a id="security-contract"></a>
### 安全协议与可选 JWT 实现

4.0 保留 `com.yulinlin:yulinlin-security` 和 `com.yulinlin:yulinlin-security-jwt`。依赖方向为 `security-jwt → security`，JJWT 依赖只由 JWT 实现引入。**`security-sa-token` 已在阶段 0 从 4.x 构建和发布清单移除。**

| 接入方式 | 引入模块 | 生效范围 |
| --- | --- | --- |
| 只使用安全协议 | `security` | 提供接口、数据模型、注解和异常。无默认登录实现，不要求密钥、会话存储或 Web 环境 |
| 使用轻量 JWT | `security-jwt` | 自动包含协议。业务提供 `UserStore`、所需的 `LoginAuthenticator` 和签名配置，JWT 模块负责签发、校验和身份恢复 |
| 对接已有认证体系 | `security` | 业务实现 `ISecurityManager`，可自行接入 Sa-Token、Spring Security 或已有登录服务。按需实现 `LoginSessionManager` |

**JWT 的职责边界**

- 保留 `yulinlin.security.jwt.*` 配置与 `JwtTokenCodec` 扩展点。业务提供自定义 Codec 时不强制要求默认签名密钥。业务提供 `ISecurityManager` 时 JWT 自动配置整体退让。
- 认证器调度、令牌处理与请求身份绑定所需的运行逻辑放在 JWT 实现侧。协议包不依赖 JWT，不负责自动装配。迁移时核对 JJWT 的 JSON 依赖，避免影响应用默认的 Jackson 3 配置。
- JWT 不建会话表，不依赖 Redis，不提供在线会话查询、强制下线或设备数限制。注销清理当前身份，客户端删除令牌，已签发令牌仍可能在到期前有效。显式要求启用统一会话管理时，JWT 实现应提示配置冲突。

**公共协议分工**

| 能力 | 框架定义 | 业务方负责 |
| --- | --- | --- |
| 认证与身份 | `ISecurityManager`、`IUserDetails`、`LoginRequest`、`LoginResult`、`LoginSession`、`UserStore`、`LoginAuthenticator` | 验证业务凭证、加载用户和权限，选用 JWT 或自行管理登录生命周期 |
| 鉴权 | `@ApiLogin`、`@ApiPerm`、`@ApiRole`、`@ApiPublic` 的声明与含义 | 接入已有鉴权体系，执行注解检查并处理拒绝结果 |
| 可选会话管理 | `LoginSessionManager`、查询与分页模型、`sessionId` 及能力声明 | 会话存储、有效期、设备上限、查询、计数与踢下线。无状态实现可不提供会话管理 |
| 接口保护 | `CryptoCodec`、`CryptoContext`、`IpResolver`、`LoginAttemptGuard`、相关注解与异常 | 算法、密钥、可信代理、限流计数、黑名单、防爆破及 Web 拦截 |
| 可选行为风控 | `security-risk` 独立保留 `RiskService`、`RiskDetector`、`RiskControl`、`BehaviorStore` 和事件模型等协议 | 检测规则、阈值、封禁策略、事件持久化与回放 |

**接入约定**

1. 启用登录时只允许一个生效的 `ISecurityManager`。仅使用 ORM 时无需登录实现。协议包不自动创建安全管理器、注册切面、建表或启动后台任务。
2. 声明注解本身不会执行检查。业务负责接入实际执行链。`admin` 示例要演示业务如何执行登录和权限检查、在事务提交后刷新用户身份。缺少必要实现时不注册受保护入口或启动报错，不得用空实现放行。
3. 核对 `ISecurityManager` 默认方法、`SecurityContext` 和 `SecurityUtil` 的依赖。请求身份由所选实现绑定和清理。MCP 协议端点可单独通过业务 `AccountResolver` 解析账号。工具调用结束或抛错时都要恢复原身份。管理和审计接口仅在接入业务身份与授权检查后启用。
4. 业务迁移时先对照 3.x 实际使用的 `yulinlin.security.*` 和原生配置，把有效期、会话上限、撤销、密钥、限流和风控策略交给对应实现。逐项验证已有令牌能否继续使用，必要时安排重新登录。协议包不自动接管原配置。

### 统一 JSON，保留业务定制

静态盘点覆盖根 POM 的 32 个常规模块，其中 16 个模块、78 个生产源码文件直接引用 Jackson 2 核心、数据绑定或扩展包。统计不含测试、基准 profile 和仅引用注解的文件。

- 依据 [Spring Boot 4 迁移指南](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)，迁移数据绑定和核心类型到 `tools.jackson.*`，保留 `com.fasterxml.jackson.annotation` 注解包。检查构建器、异常处理及模块注册，避免全局替换包名前缀。
- [Starter 配置](../../starter/src/main/java/com/yulinlin/data/starter/YulinlinStarterConfig.java) 当前直接创建 `@Primary ObjectMapper`。目标是由 [Boot 管理默认 JsonMapper](https://docs.spring.io/spring-boot/4.0/reference/features/json.html)，框架提供日期、金额和计数类型的编解码模块。业务自建 mapper 时保留其配置，并提供显式注册框架模块的接入示例。
- [JsonUtil](../../lang/src/main/java/com/yulinlin/data/lang/json/JsonUtil.java) 保留常用调用方式和无 Spring 环境的默认实现。接入 Boot 后核对 HTTP、ORM 与工具类使用的配置。用自定义日期格式和命名策略验证业务覆盖生效，同时检查持久化字段名称是否发生变化。
- 逐项核实 ES 客户端、Smile、Blackbird 的依赖版本。第三方内部仍使用 Jackson 2 时，记录依赖路径并隔离其 mapper，避免把两代 `JsonNode` 混用于同一接口。

### 优先检查自动配置过滤器

Boot 4 的 [DataSourceAutoConfiguration](https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/jdbc/autoconfigure/DataSourceAutoConfiguration.html) 和 [DataSourceTransactionManagerAutoConfiguration](https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/jdbc/autoconfigure/DataSourceTransactionManagerAutoConfiguration.html) 位于 `org.springframework.boot.jdbc.autoconfigure`。以下过滤器按全限定类名比较字符串，编译器无法发现旧字符串失效。

| 检查入口 | 失效后可能出现的现象 | 要验证的行为 |
| --- | --- | --- |
| [ORM 事务过滤器](../../jdbc/src/main/java/com/yulinlin/data/jdbc/OrmTransactionAutoConfigurationFilter.java) | Boot 额外注册 JDBC 事务管理器，重复拦截 `@Transactional` | 默认场景由 ORM 切面接管一次，方法退出后释放事务上下文 |
| [H2 过滤器](../../h2/src/main/java/com/yulinlin/data/jdbc/h2/H2OnlyAutoConfigurationFilter.java)、[SQLite 过滤器](../../sqlite/src/main/java/com/yulinlin/data/jdbc/sqlite/SqliteOnlyAutoConfigurationFilter.java) | 仅使用本地文件库时多出默认数据源 | 本地模式不额外建池，显式指定外部数据源时保留业务配置 |

同时核对 `AutoConfiguration.imports`、`spring.factories`、`@AutoConfiguration` 的先后顺序、条件注解和 YAML 排除项。沿用现有[组件职责](architecture.md)及[事务边界](transactions.md)。

### MCP 保留协议与扩展边界

[ToolDefinition](../../mcp-api/src/main/java/com/yulinlin/data/mcp/api/tool/ToolDefinition.java)、`ArgumentBinder` 和 `MethodHandler` 对外使用 `JsonNode`。迁移这类接口时提供最小自定义工具和处理器的编译示例。同步调整 [mcp-api 依赖白名单](../../mcp-api/pom.xml)，保留无 Spring 运行时依赖的约束。[Schema 校验器](../../mcp-server/src/main/java/com/yulinlin/data/mcp/server/schema/SchemaValidator.java) 按 [networknt 升级说明](https://github.com/networknt/json-schema-validator/blob/master/doc/upgrading.md) 评估 3.x，核对字段路径和错误码。

依照[现有协议约定](../mcp/configuration.md)，由框架统一补充响应元数据，提示词、资源、工具及存储继续由业务扩展提供。未注册的能力保持不可用。

<a id="verification"></a>
## 验收矩阵

以下为计划验证项。建议先用 3.x 生成固定输入和预期输出，4.x 复用同一批样例。测试放在所属模块，真实数据库使用隔离环境，执行边界见[维护约定](maintenance.md)。

| 场景 | 通过条件 | 现有入口或待补用例 |
| --- | --- | --- |
| 业务工程接入 | 最小工程只引入所需模块，沿用原实体、Wrapper 和配置完成 CRUD。业务自定义 Bean 可替换默认实现 | 补独立消费工程，分别使用 Boot 4.0.x、4.1.x 管理依赖 |
| 金额与时间 | `Money`、`Coin` 仍为数字，日期时间的显示值、精度与基线一致。泛型集合、空值和历史 JSON 可读。对比 HTTP 输出和数据库读回值 | 补双向样本，覆盖 `serverTimezone=GMT` 与应用时区不同的 MySQL 场景 |
| 事务与数据源 | 事务深度为 1，嵌套失败可回滚到保存点，外层失败全部回滚。H2、SQLite 分别验证本地模式和外部 URL 共存 | [OrmTransactionAutoConfigurationTest](../../jdbc/src/test/java/com/yulinlin/data/jdbc/OrmTransactionAutoConfigurationTest.java)、`H2TransactionFailureTest`，补真实自动发现用例 |
| ORM 和数据库 | H2、MySQL、PG 核对建表、补列、参数绑定、分页、`selectEach`、代理更新和计数器。SQLite、Oracle、ES 按实际支持能力回归 | PG 覆盖保存点恢复。没有实测环境的后端单列为未验证 |
| 缓存与同步 | Redis、Ehcache 分别做 3.x 写 4.x 读及反向读取，检查 JSON、Smile、Kryo 的格式标识和 TTL。核对提交后失效、回滚及同步任务 | `RedisRowCacheTest`、`EhcacheRowCacheTest`、`SyncTransactionScopeTest`，补跨版本样本 |
| 安全协议与业务适配 | 单独引入 `security` 不带 JJWT 或 Sa-Token。业务实现能独立完成登录、拒绝访问、注销、请求身份清理与可选会话操作 | 补协议契约测试和业务适配样例，覆盖缺少实现、重复实现、无权限及未接入注解执行链 |
| 可选 JWT | 无会话库也能登录和恢复身份。过期、签名错误及用户停用时拒绝认证。自定义管理器生效时不要求 JWT 配置 | 补充 [JWT 配置测试](../../security-jwt/src/test/java/com/yulinlin/data/security/jwt/NativeConfigurationTest.java)，覆盖自定义 Codec、自动配置退让、会话开关冲突与注销边界 |
| 管理入口与监控 | 未接入业务鉴权时，Admin 受保护接口与 MCP 管理接口不可访问。业务 SQL 风险检测和框架 DDL 豁免保持一致 | 补有无业务鉴权的集成用例，保留 `SqlRiskAutoConfigurationTest` |
| MCP | 自定义工具和资源能注册，令牌可见范围、Schema、错误码保持一致。现代协议检查缓存提示，旧协议无新增字段 | `SpiStabilityTest`、[McpModernProtocolTest](../../mcp-spring-boot-starter/src/test/java/com/yulinlin/data/mcp/boot/McpModernProtocolTest.java)，补客户端自动与 legacy 模式联调 |

<a id="release"></a>
## 发布与回退

- [ ] 记录候选制品、Git 提交、JDK、Boot 补丁版本、数据库与驱动版本，逐项附验证结果。Boot 4.0.x 和 4.1.x 分开记录，后者未通过时只声明前者。
- [ ] 列出安全实现迁移清单，核对受保护接口、凭证和会话在升级及回退时的行为。业务未接管的安全策略需在放量前解决。
- [ ] 发布前用隔离库验证 **3.x 写入 → 4.x 读取和更新 → 3.x 再读取**。若旧应用读不回新数据，先解决格式兼容或准备并演练数据恢复方案，暂停混合部署。
- [ ] 缓存双向读取未通过时，使用独立命名空间或独立缓存实例。跨版本写入期间需同步失效，无法保证时暂时关闭相关缓存，避免各版本读到过期数据。
- [ ] 先在单个业务应用小范围验证。出现重复事务、意外建池、数据解析失败或授权结果变化时停止放量，切回整套 3.x 制品及配套配置，核对写入数据、缓存和关键接口。
- [ ] 交付业务迁移说明（草稿见 [4.0 业务迁移说明](boot4-migration.md)），列出依赖坐标、需要重新编译的扩展点、配置差异、已验证组合与已知限制。确认支持范围后再同步更新版本说明、接入示例和 AI 指南。
