# Redis 与可选本地缓存

[文档首页](../README.md) / [缓存](README.md)

Redis 连接、L1 开关、同步与异步写入。

## 本页导航

- [Redis 共享缓存与可选 Caffeine L1](#redis-共享缓存与可选-caffeine-l1)

## Redis 共享缓存与可选 Caffeine L1

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>cache-redis</artifactId>
    <version>3.0</version>
</dependency>
```

模块使用 Spring Boot 默认的 Lettuce 和 `RedisConnectionFactory`，不需要业务代码创建 `RedisClient`。默认调用链为 `Caffeine L1 → Redis L2 → 数据源`；关闭 L1 后为 `Redis → 数据源`。

```yaml
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379

yulinlin:
  cache:
    ttl: 10m
    ttl-in-key: false
    clear-on-write: true
    redis:
      key-prefix: video:prod
      write-mode: async
      batch-size: 128
      serializer: smile
      maximum-entry-size-mb: 16
      record-statistics: false
      caffeine:
        enabled: true
        maximum-size: 10000
```

| 配置 | 默认值 | 作用 |
| --- | --- | --- |
| `key-prefix` | `dev` | 隔离不同系统、环境和版本的 Redis Key；默认用于本地开发，生产环境建议显式设置为“项目名:环境” |
| `write-mode` | `async` | `async` 先写 L1，再由虚拟线程写 Redis；`sync` 在当前线程完成 Redis 写入 |
| `batch-size` | `128` | 一次 Redis Pipeline 最多提交多少条；收到第一条任务就立即提交当前已有任务，不会等队列凑满 128 条 |
| `serializer` | `smile` | Redis Value 格式：`smile`、`json` 或 `kryo`；JSON 系列使用 Jackson Blackbird |
| `maximum-entry-size-mb` | `16` | 单条序列化结果上限；超出后跳过缓存，避免大列表占满 Redis 和异步队列 |
| `record-statistics` | `false` | 是否记录 L1/Redis 命中、未命中、写入失败和异步丢弃统计；默认关闭热点计数 |
| `caffeine.enabled` | `true` | 是否启用进程内 L1；关闭后每次缓存读取和版本判断都访问 Redis |
| `caffeine.maximum-size` | `10000` | L1 最大条目数，ORM 查询与 `CacheClient` 共用 |
| `caffeine.broadcast` | `true` | 失效时通过 Redis Pub/Sub 通知其他实例，使其 L1 立即改用新版本 |
| `caffeine.version-refresh` | `1s` | 本地版本号的租约；到期后重新读取 Redis 共享版本，是广播丢失时多实例之间的最长陈旧时间。设为 `0` 表示每次都读 Redis 版本 |

`async`只用于写入普通缓存值。删除、namespace 失效、按主键行失效和清空操作始终同步写 Redis，避免旧缓存继续可达。后台线程取到第一条任务后立即 `drainTo` 当时已经存在的任务，并使用 Pipeline 批量发送；`batch-size`是单批上限，不是等待阈值。异步队列满时仅跳过该条 Redis L2 写入，查询仍可回源，不做重试。

多实例部署时，L1 通过两种方式跟上其他实例的写入：

- 广播：某个实例提交后递增 Redis 中的版本，并通过 `<key-prefix>:meta:events` 频道通知其他实例；收到消息的实例立即推进本地版本，旧 L1 条目随即不可达，通常在毫秒级生效。
- 版本租约：本地版本号最多使用 `version-refresh`（默认 1 秒）就重新读取 Redis。订阅断线、重连期间漏掉的消息由租约兜底，因此多实例之间的陈旧时间不超过一个租约。

这不是强一致协议：广播与租约之间仍可能有短暂窗口，事务外要求绝对实时的查询使用 `CacheMode.NONE`，或关闭 L1（`caffeine.enabled=false`）让每次读取都按 Redis 版本判断。

版本读取会合并：普通查询用一次 `HMGET` 取全局版本和所有相关表版本；单条件查询用一个 Lua 脚本取得条件值版本和回源前的写入水位，未命中回源后再用一个脚本登记结果行；每次写入用一个脚本完成条件值失效、行释放和字段失效。L1 租约内复用条件值作用域，不访问 Redis。同一张表的元数据、条件值版本、行绑定和行修改记录的 Key 共用 `{...}` hash tag，Redis Cluster 下脚本涉及的 Key 位于同一槽位。

按主键行失效在 Redis 中的数据结构（`<key-prefix>:meta:partition:{表}` 开头）：`:rs` 元数据 hash，`:rv:...` 条件值版本，`:b:<行>` 行绑定集合，`:m:<行>` 行修改序号。升级到这一版本时，同一个 `key-prefix` 下的所有实例需要一起升级；滚动升级期间新旧实例混跑时，旧实例的写入不会让新实例的行级条目失效。不能一起升级时，为新版本换一个 `key-prefix`。

L1 与 Redis 使用同一个解析后的 TTL，但 Redis 命中后重新放入 L1 会从当前时间重新计算该 TTL，因此 L1 最晚可能比 Redis 条目多存活一个 TTL。这只影响按 TTL 自然过期的数据（例如绕过 ORM 直接改库的数据）；经 ORM 写入触发的失效会通过版本号立即生效。需要严格以 Redis 过期时间为准时关闭 L1。

Redis 中保存的是 Smile/JSON/Kryo 原始字节，不做 Base64。缓存值带有版本、序列化格式和 TTL 信封，因此修改 `serializer` 后仍能读取未过期的旧格式条目。使用 `smile` 或 `json` 时，实体和业务缓存对象必须符合 Jackson 反序列化要求。

---

下一步：返回[缓存主题目录](README.md)按需选择相关专题。
