# 排障、文档与 AI 维护约定

[文档首页](../README.md) / [内部维护](README.md)

静态检查与授权执行边界，测试源码布局和文档生成。

## 本页导航

- [常见排障](#常见排障)
- [验收与文档维护](#验收与文档维护)
- [版本号](#versioning)
- [测试代码布局](#测试代码布局)
- [AI 使用约定](#ai-使用约定)

## 常见排障

| 症状 | 处理 |
| --- | --- |
| NoSuchMethodError | 比对编译/运行时 lang、core、jdbc 来源和版本；不能只替换部分 JAR |
| 默认 Session Bean | MySQL 为 mysqlSession、PostgreSQL 为 postgresqlSession，组名 mysql/postgresql；业务声明同名 Bean 时默认创建退让 |
| 多组默认不明确 | 设置 datasource.default-group 或显式请求组；primary 不自动优先 |
| 原始 SQL 参数绑定为 null | Map 键使用裸名，SQL 保留 #{name} |
| 私有反射访问失败 | 检查模块 opens 和支持模型，不用吞异常绕过 |
| PostgreSQL 提示 MySQL 函数 | 工厂配错，或原始 SQL 按 MySQL 语法编写 |
| Git push publickey 认证错误 | 是远端认证问题，不等同于本地 commit 失败；检查实际 SSH 客户端和密钥，不修改业务代码 |

日期格式、字段命名、JSON、原生类型、库版本和代理行为需要在目标环境验证。

## 验收与文档维护

回归测试按模块放在各自的 `src/test/java`。性能结果、口径与复现方法见[本地数据库性能报告](../operations/local-benchmark.md)。

| 层次 | 位置 |
| --- | --- |
| 条件、Wrapper、事务注解、过滤器 | `core` |
| SQL 解析、执行日志、事务资源、JSON 边界、EXPLAIN | `jdbc` |
| 方言、日期编码、聚合、索引提示 | `mysql`、`postgresql`、`h2` |
| 查询缓存与行级失效 | `cache-core`、`cache-caffeine`、`cache-ehcache`、`cache-redis`（需要 Redis） |
| ES 查询边界与原生命令 | `elasticsearch` |
| MCP 协议、令牌、工具 | `mcp-api`、`mcp-server`、`mcp-auth`、`mcp-store-orm`、`mcp-spring-boot-starter`、`mcp-tools-data`、`mcp-tools-script`、`mcp-tools-ops`（设计见 [MCP v2 架构设计](mcp-design-v2.md)） |
| 限流、IP、登录防爆破 | `security` |
| 真实 PostgreSQL | `postgresql` 中的 `*IntegrationTest`，需显式提供测试库 URL，默认跳过 |

使用独立测试配置和隔离资源，不默认读取生产连接或修改业务表。性能测试与正确性回归分开，不用固定毫秒数作业务测试的成功断言。

<a id="test-layout"></a>
<a id="versioning"></a>
### 版本号

根 pom、各模块的 parent 和 `yulinlin-bom` 的版本统一写成 `${revision}`，取值只在 `.mvn/maven.config`（`-Drevision=4.0`）。发版时只改这一处，或在命令行用 `-Drevision=x.y` 覆盖；flatten-maven-plugin 在 install/deploy 时把实际版本写回产物 pom。新增模块的 parent 版本同样写 `${revision}`，需要对外发布的模块同时加入 `bom/pom.xml`。

### 测试代码布局

测试随被测模块维护：单元测试、模块集成回归和测试辅助类放在该模块的 `src/test/java`，测试配置与数据放在该模块的 `src/test/resources`，不放进 `src/main/java`。例如 core 的过滤器测试放 core，H2 的 JDBC 回归放 h2，风控规则测试放 security-risk。

admin 保留示例应用的集成验证、人工事务验证和风控历史回放等业务案例；不作为所有库模块测试的统一宿主。跨模块测试按主要验证的模块归属，所需其他模块以测试依赖引入；验证整个 admin 应用的场景放在 admin。JMH 保留在 `admin/src/jmh/java`，按已有性能测试 profile 隔离。

JUnit、Mockito 及仅用于测试的数据库、缓存模块由所属模块在 pom.xml 中声明 `test` 范围依赖，按实际需要引入，不要求库模块依赖 admin 或完整 Spring Boot 测试环境。已有测试调整归属时保留 Java 包名，核对包级访问、资源路径、依赖和文档链接，不在多个模块复制同一组回归用例。需要真实数据库的测试使用显式配置和隔离环境，不能将全部测试直接指向生产库。

文档按“大主题导航 → 独立小专题”维护，小专题是唯一正文源。清单和 AI 导出范围位于 [topics.json](../topics.json)，其中 `ai: true` 的主题参与业务 AI 指南导出，`core: true` 的页面会放进每一份主题文件；内部实现、监控和完整性能报告按需另读。新增页面时同步修改主题 README、清单及必要的任务索引，不新增平行正文。内部维护 AI 先读[组件边界](architecture.md)，涉及具体接入再补充[扩展流程](extension.md)。维护依赖、签名、异常、null、线程/事务、复制与资源语义；示例标明完整类、方法体片段、业务占位和前置条件。

安全模块文档只暴露公开 API、配置、业务示例和必要使用边界；不写内部实现类、第三方框架调用链及存储结构。模块选型保留无状态/有状态、注销、重启和多实例等业务差异，不能为隐藏实现而省略限制或承诺尚未提供的能力。首页、AI 导航与导出遵守同一规则。

文档脚本需要 PowerShell 7 与 Node.js 18+。在文档任务授权范围内，仓库根目录执行：

```powershell
./doc/build-ai-docs.ps1
./doc/build-ai-docs.ps1 -Check
```

脚本按清单为每个 `ai: true` 主题生成 `doc/ai/<主题 id>.md`，每份都包含 `core: true` 的核心页面，另外生成 `doc/ai/core.md` 和索引 `doc/AI接入指南.md`。跨页链接在同一文件内转为锚点，指向其他主题的转为对应主题文件加锚点，未导出的页面和源码链接按相对路径保留。静态检查包含页面清单、相对路径、章节锚点及代码围栏；`-Check` 只校验，不写入文件。脚本不启动应用、不编译、不运行测试，不证明示例业务正确。维护时保留稳定的小专题路径，移动文件要同步修改入站链接；AI 指南不作为第二份手写正文。

文档约定：

- **固定锚点**：被其他页面链接的章节，在标题上一行加 `<a id="英文-id"></a>`，入站链接使用这个 id；改标题不会断链。
- **AI 规则**：给 AI 的硬性规则只写在 [AI 使用规则](../start/ai-rules.md)，按模块分组写成“必须 / 禁止”条目；llms.txt 只做导航。
- **只写现状**：文档只描述当前行为，用现在时直接写“默认只信任连接地址”，不写“改为”“不再”“已移除”“旧版”“升级时”。改动历史留在 git 提交记录；发布正式版本、有外部用户后再增加 CHANGELOG。

### AI 使用约定

AI 先读[版本和模块选择](../start/modules.md)，再按任务读所需小专题；框架扩展先读[组件边界](architecture.md)，再读[实现流程](extension.md)。不能套用 MyBatis-Plus、JPA、Spring Data 的接口，不能凭方法名发明参数。

默认执行边界：修改源码或文档后只做静态阅读检查，不主动执行编译、打包、单元测试、集成测试、JMH、Spring YAML 属性绑定测试或 `git diff --check`。只有用户在当前任务中明确要求时，才执行对应命令；没有执行的验证不得写成“已通过”。本文及其他专题已有的测试结果均为历史记录，不代表后续改动已经重新验证。

生成业务代码前提供表结构、模型基类、主键/where、会话 group 和事务边界。自定义 SQL 提供目标数据库；HTTP 提供接口样例而非真实密钥；复制任务提供引用关系及类型需求。未验证应明确说明，不把统计或性能结论超出样本外推。

---

下一步：返回[内部维护主题目录](README.md)按需选择相关专题。
