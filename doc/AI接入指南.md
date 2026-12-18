# yulinlin-data AI 接入指南

> 自动生成，不要手工编辑。

给无法读取仓库的 AI 使用：按任务从 `doc/ai/` 目录选择主题文件上传。每个主题文件都自带核心规则（AI 使用规则、模块选择），不需要额外上传；任务跨多个主题时同时上传几个文件。能读取仓库的 AI 直接读 [llms.txt](../llms.txt)。

没有包含全部主题的单个文件：合在一起会超过多数模型能有效使用的上下文长度。

| 文件 | 内容 | 大小 |
| --- | --- | --- |
| [core.md](ai/core.md) | AI 使用规则、模块选择 | 约 9 千字符 |
| [start.md](ai/start.md) | 快速开始：技术选型与开发成本对比 | 约 15 千字符 |
| [datasources.md](ai/datasources.md) | 数据源：MySQL 接入、SQLite 接入、自动建表、列类型与索引、H2 接入、本地数据库选型、PostgreSQL 接入、Elasticsearch 接入、多数据源与默认组、数据源配置速查 | 约 66 千字符 |
| [orm.md](ai/orm.md) | ORM 开发：实体映射与最小模型、插入、更新与删除、查询条件、分页与结果、全文检索与高亮、SQL JOIN、自定义 SQL、统计分析、请求与结果过滤器、Repository 接口 | 约 72 千字符 |
| [relations.md](ai/relations.md) | 关联与事务：事务与提交后回调、关联查询、懒加载与批量预加载、代理自动更新 | 约 30 千字符 |
| [write-sync.md](ai/write-sync.md) | 批量与同步：增量同步、人工全量同步与续传、批量与多连接写入、EntityCounter 聚合插入与更新、延迟写队列 | 约 32 千字符 |
| [cache.md](ai/cache.md) | 缓存：缓存选择与公共配置、Caffeine 内存缓存、Ehcache 持久化缓存、Redis 与可选本地缓存、缓存序列化、ORM 查询缓存、CacheClient 业务缓存、缓存 Key、失效与一致性 | 约 34 千字符 |
| [security.md](ai/security.md) | 接口安全：安全模块选型、原生配置与统一策略、接口加密与前端对接、自定义接口加解密、限流与 IP 黑名单、行为风控与异步存储、用户模型与安全管理器、登录防爆破、无状态 JWT 登录、JWT 防盗用：环境检测、Cookie 与 refresh 轮换、自定义 Token 生成与解析、自定义安全实现与拦截器、登录上下文生命周期、登录、角色与权限注解 | 约 107 千字符 |
| [mcp.md](ai/mcp.md) | MCP 接入：MCP 快速接入、MCP 业务工具、MCP 提示词模板、MCP 令牌管理、MCP AI 运维、MCP 数据工具、MCP 配置与协议、MCP 扩展点 | 约 88 千字符 |
| [tools.md](ai/tools.md) | 常用工具：lang 定位与类型目录、HTTP 请求、上传与下载、HTTP 执行器规范与替换、反射复制与深克隆、JSON 转换、日期、数字与字符串工具、轻量缓存与资源池、线程、调度与事件、Lambda、泛型与包扫描、序列化、元组与扩展 SPI | 约 46 千字符 |
| [practice.md](ai/practice.md) | 项目实践：项目开发规范、公共实体与页面参数、通用 Service 与树服务、完整 CRUD 分层案例、Admin RBAC 与 JWT 登录案例 | 约 54 千字符 |
