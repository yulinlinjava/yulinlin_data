# 缓存 Key、失效与一致性

[文档首页](../README.md) / [缓存](README.md)

按主键行失效、表命名空间、多数据源隔离及并发边界。

## 本页导航

- [Key 规则](#key-规则)
- [失效和一致性](#失效和一致性)
- [单条件按主键行失效](#单条件按主键行失效)
- [并发与对象边界](#并发与对象边界)

## Key 规则

Key 在 `core` 中统一生成，不依赖某一种数据库最终 SQL：

```text
MurmurHash3-x64-128(
    版本
  + 路由后的 group/cluster
  + Session 类型
  + entityClass/fromClass
  + 查询类型
  + 完整 INode 元数据
  + 实际 TTL
  + 全局版本与依赖表版本
)
```

元数据直接流入128位哈希器，不构建完整中间字符串。`CacheKey` 在内存中只保存两个 `long`；Caffeine 直接使用该对象作为 Key，Ehcache/Redis 持久化或日志输出时才按需生成 `v2:` 开头的32位十六进制文本。实体反射字段通过 `ClassValue` 缓存，不会在每次查询时重新扫描、排序。

`CommandNode` 的 SQL、参数名、参数类型和值都属于 INode 元数据。因此相同 SQL 的不同参数不会共用结果；MySQL、PostgreSQL、SQLite、H2、Elasticsearch 以及第三方 `AbstractSession` 实现都使用同一规则。Map 参数按键排序，参数插入顺序不会造成无意义的 Key 差异。

缓存命中时不会访问数据源，因此数据库模块的 `log=true` 不会打印 SQL。排障时可将 `com.yulinlin.data.cache.QueryCache` 调整为 DEBUG，查看 `HIT`、`MISS`、`REFRESH`、等待后命中以及事务/行锁绕过等事件；日志只记录哈希 Key，不记录缓存值。需要确认物理 SQL 时使用 `CacheMode.REFRESH` 或暂时关闭该次查询缓存。

分页内部的 `count` 使用独立的逻辑 Key：普通查询只保留 `from/join + where`，因此不同页码、页大小、排序、返回字段、高亮和行锁会复用同一个总数；聚合查询还会保留 `aggregations + metrics + having`，避免不同分组统计误命中。普通列表 Key 仍然包含分页和排序。未知的第三方 Wrapper 不做字段裁剪，继续使用完整节点生成 Key，以正确性优先。

数据源 group 必须进入 Key。同一个实体和条件在 `mysql`、`pgsql` 或其他 group 中不会串缓存；同一个逻辑 group 下的负载均衡节点可以共享逻辑 Key。

## 失效和一致性

缓存始终受 TTL 约束。引入缓存 Provider 后，标准 `insert/update/delete` 未指定策略时继承 `yulinlin.cache.clear-on-write`，默认在提交成功后清理相关查询缓存：

```java
int affected = ModelUpdateWrapper
        .newInstance("mysql", patch)
        .execute();

int deleted = ModelDeleteWrapper
        .newInstance("mysql", SysUser.class)
        .eq("status", 0)
        .clearCache(false) // 明确接受 TTL 窗口内的旧结果时，关闭本次清理
        .execute();
```

写操作只提供一个请求级 API：

| API | 行为 |
| --- | --- |
| 不调用 `clearCache(...)` | 继承 Provider 配置 `yulinlin.cache.clear-on-write` |
| `clearCache(true)` | 本次写入提交成功后清理相关查询缓存，覆盖全局 `false` |
| `clearCache(false)` | 本次写入不清理查询缓存，覆盖全局 `true` |

### 单条件按主键行失效

这是缓存 Provider 的内置能力，始终自动开启，不需要配置，也没有额外 API。只有已经调用 `cache(...)` 或使用 `@JoinCache` 的查询才会进入缓存；它不会让普通查询自动启用缓存。

单表、单个等值条件的缓存查询会记住结果里包含哪些主键行。之后的写入只让“结果可能变化”的缓存失效，其他缓存继续命中：

```java
List<SysUser> alice = ModelSelectWrapper.newInstance("mysql", SysUser.class)
        .eq("username", "Alice")
        .cache()
        .selectList();
```

以 `id` 为主键、已缓存 `id = 1`、`id = 2`、`username = '123456'`（结果是 id=1）、`username = 'other'`（结果是 id=2）为例：

| 写入 | 失效的缓存 | 保留的缓存 |
| --- | --- | --- |
| `update ... set status = ? where id = 1` | 结果包含 id=1 的：`id = 1`、`username = '123456'`；以及所有 `status = ?` 条件 | `id = 2`、`username = 'other'` |
| `update ... set username = ? where id = 2` | 结果包含 id=2 的；以及所有 `username = ?` 条件（改名可能让任何用户名查询的结果变化） | `id = 1` |
| `insert (id=5, username='abc', status=1)` | `id = 5`、`username = 'abc'`、`status = 1` 这三个条件值；自增主键（插入时没给 id）时再加上所有空结果的缓存；插入时没给值的字段（由数据库默认值决定）整体失效 | 其他条件值 |
| `delete ... where id = 1` | 结果包含 id=1 的 | 其他 |
| `update/delete ... where status = 2`（非主键条件） | `status = 2` 本身；不知道改了哪些行，其他字段的条件全部失效 | `status` 的其他值 |
| 多条件、`in`、范围、自定义 SQL、无法解析的写入 | 这张表的全部条件缓存 | 无 |

没有写入时这些缓存一直有效，直到 TTL 到期或被淘汰。用实体对象整体更新（`ModelUpdateWrapper.newInstance(user)`）时，SET 包含所有非空字段，即使值没变也按“修改了这些字段”处理；只想精确失效时，只设置真正修改的字段，例如 `ModelUpdateWrapper.newInstance(SysUser.class).field("status", 1).eq("id", 1)`。

识别规则：

- 查询必须是单表、非行锁，并且有效条件只有一个 `Eq`；框架工厂产生的空 `And/Or` 包装会被忽略。同一张表可以同时有多个字段的条件缓存，不再因为出现第二个字段而整表降级。
- 条件字段只识别普通列名或当前表已验证的别名前缀；JSON 路径、函数、引号字段和未知前缀直接按整表处理。
- 字段名先走实体的 `JoinField`/驼峰映射，条件值先走当前 Session 的 Coder；映射或编码结果无法安全识别时同样按整表处理。
- 结果实体必须恰好有一个 `@JoinMeta(primaryKey = true)` 字段才能登记具体行。没有主键、联合主键，或结果超过 64 行时，这条缓存登记为“依赖整张表”，这张表的任何写入都会让它失效。空结果登记为“空”，插入未知主键的行时失效。
- 更新、删除只有一个 `Eq` 时按上表处理；条件字段是主键时只影响这些行。
- 列表、分页、Count、聚合等缓存仍按表失效，不受本功能影响。
- 状态按 `Session 类型 + group + 物理表` 隔离；同表对应多个实体类时共享同一判断。主键字段以第一次登记为准，主键不一致的实体查询按“依赖整张表”处理。

回源期间的并发写入：查询在访问数据库前记下这张表的写入水位，回源后登记结果行时检查这些行有没有在水位之后被修改过、条件值版本有没有变化；任一不满足就不写缓存，这次查询的结果照常返回给调用方。依赖整张表或空结果的条目则要求回源期间这张表没有任何写入。

内存占用有上限：Caffeine、Ehcache 每张表最多保留 8192 个条件值版本、8192 个行绑定和 8192 个行修改记录，淘汰时一律按保守方向处理（淘汰行绑定前先让它关联的条件失效，忘记行修改记录时提高最低水位）。Redis 中条件值版本、行绑定都随查询 TTL 过期，行修改记录保留 10 分钟，回源超过 5 分钟的结果不写缓存。

分区 Key 仍保留完整查询信息，因此不同分页、排序、投影和 TTL 不会错误命中；条件值版本只负责让同一个条件值下的这些条目一起失效。没有引入缓存模块，或第三方 Provider 未实现 `scopeRows/registerRows/invalidateRows` 时，会安全回退为整表失效。

实体查询和写入优先从过滤器增强后的 `INode`、From/Join/Store 提取实际表名，节点无法识别表时才回退到 `@JoinTable`、`@JoinTableList`。动态分表不会同时混入注解中的原始逻辑表，Key、表级 TTL 和失效范围使用最终物理表；显式 `cacheNamespaces(...)` 始终追加。原始 SQL 不做表名猜测，有动态表或隐藏依赖时须显式声明实际命名空间。自定义 SQL 没有实体或节点表信息时，启用清理会退化为清理全部 ORM 查询缓存并输出警告：

```java
ExecuteRequest<Object> write = ExecuteRequest.newInstance(
        "update sys_user set status=#{status} where id=#{id}",
        Map.of("status", 1, "id", 7)
);
write.setSession("mysql");
int affected = write.clearCache(true).execute();
```

自定义查询若没有带 `@JoinTable` 的 `fromClass`，可用 `cacheNamespaces("sys_user", "sys_role")` 声明依赖表。这样任一表失效时，该复杂 SQL、JOIN 或聚合结果都会同时失效。

延迟写队列在真正写入成功后才清理，不在入队时清理。相同 `Session + 操作类型 + fromClass` 的请求合并时使用三态规则：任一请求显式 `true`，合并组就是 `true`；全部显式 `false`，合并组才是 `false`；包含未指定且没有 `true` 时保持未指定，执行时继承全局配置。

失效采用“命名空间版本号”，不会遍历百万级 Key：普通查询 Key 携带 `Session 类型 + group + 表名` 的版本快照；单条件查询携带表版本和对应条件值版本。写入成功后只递增相关版本，旧 Key 立即不可达，随后按自身 TTL 自然回收。Ehcache 的普通 namespace 版本会持久化；分区条目在进程重启后使用新的运行期版本，不会重新命中重启前的旧分区结果。Redis 会把普通版本和分区版本都保存在共享 Redis 元数据中；关闭 L1 时，各节点每次都读取共享版本。

事务规则：

- 普通单次写入在底层 Session 提交成功后按 `clearCache` 策略清理。
- `RouteSession` 多数据源事务会合并重复表名，只在最外层提交成功后统一清理。
- 多数据源提交中途失败、结果无法确定时会保守清理待处理缓存；最多多一次回源，不保留可能已提交数据的旧缓存。
- Spring 事务在 `afterCommit` 阶段清理；回滚或提交失败不清理。
- 活动事务内的查询直接访问数据源，不读取也不写入全局查询缓存，防止未提交结果在回滚后残留；事务内使用 `CACHE_ONLY` 会直接报告缓存不可用。
- `lock()` 行锁查询始终访问数据库，不会因为 `cache()` 命中而跳过加锁。
- 查询回源期间若并发发生更新，旧查询只能写入旧版本 Key，不能重新污染新版本缓存；单条件查询回源后还要登记结果行，结果行在回源期间被修改时直接放弃写缓存。

即使有主动失效，也应把 TTL 设置为业务可接受的最大兜底陈旧时间。事务外要求绝对强一致的查询使用 `CacheMode.NONE`。

## 并发与对象边界

同一个 Key 回源时使用分段锁和二次检查，降低缓存到期瞬间的重复查询。缓存保存查询增强前的数据；返回给业务前会复制模型并创建当前调用需要的统一实体代理，旧事务代理不会被保存复用。

Ehcache 默认使用 JSON 字节保存结果，Redis 默认使用 Smile 字节保存结果；选择 JSON/Smile 时实体应符合 Jackson 的反序列化要求。连接、流、Statement、ResultSet 等资源对象不能作为缓存查询结果。

---

下一步：返回[缓存主题目录](README.md)按需选择相关专题。
