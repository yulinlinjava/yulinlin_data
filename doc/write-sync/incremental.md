# 增量同步

[文档首页](../README.md) / [批量与同步](README.md)

轻量异步同步、实体规则、状态恢复及一致性限制。

补齐历史数据请阅读[人工全量与主键续传](full.md)，按要求业务停写后操作。

## 本页导航

- [数据源增量同步](#数据源增量同步)
- [实体通配符](#实体通配符)
- [执行语义](#执行语义)
- [状态与人工恢复](#状态与人工恢复)
- [一致性与第一版边界](#一致性与第一版边界)

## 数据源增量同步

`data-sync` 是可选模块。增量模式把经过框架 RouteSession 的写请求，在源事务提交成功后异步重放到目标组；复用 `INode`，不把 MySQL SQL 原文发送给 PostgreSQL。另提供 MySQL/PostgreSQL 全量 API，按主键分页复制，并在目标库保存检查点。

当前采用**轻量同步：日常增量正常运行，全量只在人工维护时调用**。启动只校验数据源组并启动增量消费，不扫描实体或执行全量。内部暂停的是增量消费者，不是业务接口或数据库写权限；全量前必须由业务停写，不能把暂停消费当作不停写同步方案。

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-data-sync</artifactId>
    <version>4.0</version>
</dependency>
```

先按[多数据源注册](../datasources/routing.md)配置 MySQL、PostgreSQL 两个数据源。`source` / `target` 是框架注册的 **group**，不是 Spring DataSource Bean 名；规则内未注册组会阻止同步模块启动。业务表需通过原有 Schema 配置或迁移脚本准备；全量 API 只自动创建自身的进度表。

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

### 实体通配符

`entities` 按写请求 `fromClass.getName()` 匹配并按类缓存结果；增量模式不扫描实体包。表达式是 Java 完整类名，不是表名：

| 表达式 | 含义 |
| --- | --- |
| `com.example.video.VideoEntity` | 指定类 |
| `com.example.video.*` | 当前包内的类，不跨包 |
| `com.example.video.**` | 当前包及子包内的类 |
| `com.example.*.entity.**` | 中间一级包通配，entity 下递归 |
| `com.example.video.*Entity` | 当前包下以 Entity 结尾的类 |

`**` 必须独占一个包段；多个表达式命中同一类只生成一个规则任务。不同规则可以分别转发到不同目标。规则名称不能重复，同一 source/target 应合并在一条规则内；entities 为空、源目标相同、capacity 非正数均启动报错。实体来自继承父类、DTO 或业务投影时，匹配的仍是本次请求的实际 fromClass，不会自动改成其父类。

### 执行语义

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

### 状态与人工恢复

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

### 一致性与第一版边界

- 这叫**请求级单向增量同步**，不是 CDC/数据库复制。只捕获 RouteSession 写入，不捕获数据库客户端、触发器、原生 JDBC 或其他应用直接改库。
- 增量本身不补历史；可在停写窗口用全量 API 准备初始数据。相同条件在不同库可能命中不同记录，受初始数据、同步延迟、比较规则、排序和时间表达式影响。
- 每条规则仅保证任务入队顺序，不保证源端并发事务内部的执行顺序。一个源事务中的多次请求是多个目标事务，不保证跨请求原子性；目标再次被其他业务修改也可能产生差异。
- 内置存储是进程内有界队列；源提交到入队之间、进程崩溃和关闭时都可能丢任务，没有持久化历史、exactly-once 或跨库回滚保证。capacity 限制节点数，不限制单个字段字节数，也不覆盖提交前事务持有的快照。
- 关闭只停止接收/调度，不强行打断正在执行的目标事务；剩余内存任务记录警告，不承诺排空。重新启动不会自动恢复失败状态与积压，需人工对账。
- 不做双向冲突处理，也不做级联转发：A→B 的重放不会触发 B→C。需要多个目标时直接配置 A→B、A→C。
- 全量是按实体主键复制/覆盖，不删除目标额外记录，不是完整数据库备份；只提供人工 API，不提供启动自动全量、创建时间筛选、在线一致性快照或自动对账。全量检查点不等于增量队列具备持久化可靠性。

模块回归位于 data-sync/src/test/java；[事务范围测试](../../data-sync/src/test/java/com/yulinlin/data/sync/SyncTransactionScopeTest.java)覆盖嵌套回滚、提交后入队、独立写入及查询/写入拦截分离。内存回归不等于真实 MySQL/PostgreSQL 服务端组合验证。

---

下一步：返回[批量与同步主题目录](README.md)按需选择相关专题。
