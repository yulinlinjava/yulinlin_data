package com.yulinlin.data.cache.redis;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheLookup;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
import com.yulinlin.data.core.cache.CacheRowChange;
import com.yulinlin.data.core.cache.RowScope;
import com.yulinlin.data.core.cache.CacheValueType;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStringCommands;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.core.types.Expiration;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** Redis L2 query cache with an optional decoded-object Caffeine L1. */
public final class RedisQueryCache implements QueryCache {
    @Override public String providerName() { return "redis"; }

    private static final Logger log = LoggerFactory.getLogger(RedisQueryCache.class);
    private static final String GLOBAL_VERSION = "@global";
    private static final String APPLICATION_GLOBAL_VERSION = "@application:global";
    private static final String APPLICATION_NAMESPACE_PREFIX = "@application:namespace:";
    /** 本地 L1 为每张表缓存的条件值作用域个数；淘汰后只是重新向 Redis 读取。 */
    private static final int MAX_LOCAL_PARTITION_VALUES = 4096;
    /** 每个主键行最多绑定的条件值个数；超出时先让已绑定的全部失效再重新开始。 */
    private static final int MAX_ROW_BINDINGS = 4096;
    /** 行最后修改序号的保留时间；回源超过它的一半时放弃写缓存。 */
    private static final long LAST_MODIFIED_TTL_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final long MAX_LOAD_NANOS = Duration.ofMillis(LAST_MODIFIED_TTL_MILLIS / 2).toNanos();
    private static final String EVENT_VERSION = "v";
    private static final String EVENT_PARTITION = "p";

    /*
     * 按主键行失效的 Redis 数据结构，同一张表的 Key 共用一个 hash tag，Cluster 下落在同一槽位：
     *   base:rs                          元数据 hash：seq（单调序号，首次用 Redis TIME 播种）、epoch（播种值）、
     *                                    writes（写入次数）、table（整表版本）、pk（主键字段）、f:<字段>（字段代数）
     *   base:rv:<epoch>:<table>:<字段>:<代数>:<值>   条件值版本，进入缓存 Key；删除或代数变化后旧条目不可达
     *   base:b:<行>                       行绑定：包含这一行的条件值版本键，行被修改时全部删除
     *   base:m:<行>                       行最后修改序号，回源后登记时与水位线比较
     * 元数据丢失时 epoch 改变，所有旧版本键自然不可达。
     */

    /** 取得条件值版本和回源前的水位线，一次往返完成。 */
    private static final RedisScript<List> SCOPE_ROWS = new DefaultRedisScript<>("""
            local meta = KEYS[1]
            if redis.call('HEXISTS', meta, 'seq') == 0 then
              local t = redis.call('TIME')
              local seed = string.format('%.0f', tonumber(t[1]) * 1000000 + tonumber(t[2]))
              redis.call('HSET', meta, 'seq', seed, 'epoch', seed)
            end
            if ARGV[4] ~= '' then redis.call('HSETNX', meta, 'pk', ARGV[4]) end
            redis.call('HSETNX', meta, 'f:' .. ARGV[1], '0')
            local r = redis.call('HMGET', meta, 'epoch', 'table', 'f:' .. ARGV[1], 'seq', 'writes', 'pk')
            local epoch, tv, gen, w, writes, pk = r[1], r[2] or '0', r[3], r[4], r[5] or '0', r[6] or ''
            local vkey = ARGV[5] .. ':rv:' .. epoch .. ':' .. tv .. ':' .. ARGV[1] .. ':' .. gen .. ':' .. ARGV[2]
            local v = redis.call('GET', vkey)
            if v then
              if ARGV[3] ~= '0' then redis.call('PEXPIRE', vkey, ARGV[3]) end
            else
              v = string.format('%.0f', redis.call('HINCRBY', meta, 'seq', 1))
              if ARGV[3] == '0' then redis.call('SET', vkey, v) else redis.call('SET', vkey, v, 'PX', ARGV[3]) end
            end
            return {epoch, tv, gen, v, w, writes, pk, vkey}
            """, List.class);

    /**
     * 回源后登记结果包含的行。条件值版本已变、或结果中任一行在水位线之后被修改过时返回 0，调用方不写缓存。
     * 无法确定行的结果（过大、无主键、空结果）要求回源期间本表没有任何写入。
     */
    private static final RedisScript<Long> REGISTER_ROWS = new DefaultRedisScript<>("""
            local meta = KEYS[1]
            local r = redis.call('HMGET', meta, 'epoch', 'table', 'f:' .. ARGV[6], 'writes')
            if r[1] ~= ARGV[3] or (r[2] or '0') ~= ARGV[4] or r[3] ~= ARGV[5] then return 0 end
            if redis.call('GET', ARGV[1]) ~= ARGV[2] then return 0 end
            local base = ARGV[11]
            local ttl = tonumber(ARGV[10])
            local function bind(row)
              local k = base .. ':b:' .. row
              local existed = redis.call('EXISTS', k) == 1
              if existed and redis.call('SCARD', k) >= tonumber(ARGV[12]) then
                for _, m in ipairs(redis.call('SMEMBERS', k)) do redis.call('DEL', m) end
                redis.call('DEL', k)
                existed = false
              end
              redis.call('SADD', k, ARGV[1])
              if not existed then
                if ttl > 0 then redis.call('PEXPIRE', k, ttl) end
              else
                local current = redis.call('PTTL', k)
                if ttl == 0 then redis.call('PERSIST', k)
                elseif current >= 0 and current < ttl then redis.call('PEXPIRE', k, ttl) end
              end
            end
            if ARGV[9] ~= 'rows' then
              if (r[4] or '0') ~= ARGV[8] then return 0 end
              if ARGV[9] == 'any' then bind('*') else bind('#empty') end
              return 1
            end
            local w = tonumber(ARGV[7])
            for i = 13, #ARGV do
              local m = redis.call('GET', base .. ':m:' .. ARGV[i])
              if m and tonumber(m) > w then return 0 end
            end
            for i = 13, #ARGV do bind(ARGV[i]) end
            return 1
            """, Long.class);

    /** 应用一次写入：精确失效条件值，标记并释放被修改的行，按需整体失效字段（字段代数加一）。 */
    private static final RedisScript<Long> INVALIDATE_ROWS = new DefaultRedisScript<>("""
            local meta = KEYS[1]
            if redis.call('EXISTS', meta) == 0 then return 0 end
            local base = ARGV[1]
            local seq = string.format('%.0f', redis.call('HINCRBY', meta, 'seq', 1))
            redis.call('HINCRBY', meta, 'writes', 1)
            local r = redis.call('HMGET', meta, 'epoch', 'table', 'pk')
            local epoch, tv, pk = r[1], r[2] or '0', r[3] or ''
            local function release(row)
              local k = base .. ':b:' .. row
              for _, m in ipairs(redis.call('SMEMBERS', k)) do redis.call('DEL', m) end
              redis.call('DEL', k)
            end
            local i = 5
            for j = 1, tonumber(ARGV[4]) do
              local field, value = ARGV[i], ARGV[i + 1]
              i = i + 2
              local gen = redis.call('HGET', meta, 'f:' .. field)
              if gen then
                redis.call('DEL', base .. ':rv:' .. epoch .. ':' .. tv .. ':' .. field .. ':' .. gen .. ':' .. value)
              end
              if field == pk then
                redis.call('SET', base .. ':m:' .. value, seq, 'PX', ARGV[2])
                release(value)
              end
            end
            release('*')
            local nf = tonumber(ARGV[i])
            i = i + 1
            for j = 1, nf do
              if redis.call('HEXISTS', meta, 'f:' .. ARGV[i]) == 1 then redis.call('HINCRBY', meta, 'f:' .. ARGV[i], 1) end
              i = i + 1
            end
            local keyField = ARGV[3]
            local inserted = nil
            if keyField == '' then
              inserted = {}
              local ni = tonumber(ARGV[i])
              i = i + 1
              for j = 1, ni do inserted[ARGV[i]] = true; i = i + 1 end
            end
            for _, name in ipairs(redis.call('HKEYS', meta)) do
              if string.sub(name, 1, 2) == 'f:' then
                local field = string.sub(name, 3)
                if inserted == nil then
                  if keyField ~= pk and field ~= keyField then redis.call('HINCRBY', meta, name, 1) end
                elseif not inserted[field] then
                  if field == pk then release('#empty') else redis.call('HINCRBY', meta, name, 1) end
                end
              end
            end
            return 1
            """, Long.class);

    /** 整表分区失效：表版本进入版本键路径，递增后旧条目全部不可达。 */
    private static final RedisScript<Long> INVALIDATE_TABLE = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
            redis.call('HINCRBY', KEYS[1], 'table', 1)
            redis.call('HINCRBY', KEYS[1], 'seq', 1)
            redis.call('HINCRBY', KEYS[1], 'writes', 1)
            return 1
            """, Long.class);
    private static final int ASYNC_QUEUE_CAPACITY = 4096;

    private final QueryCacheProperties common;
    private final RedisCacheProperties properties;
    private final RedisValueCodec codec;
    private final RedisTemplate<String, byte[]> values;
    private final StringRedisTemplate metadata;
    private final HashOperations<String, String, String> hashes;
    private final Cache<String, LocalEntry> local;
    private final long maximumEntryBytes;
    private final String queryPrefix;
    private final String applicationPrefix;
    private final String versionKey;
    private final String partitionPrefix;
    private final boolean recordStatistics;
    private final Object redisMutationLock = new Object();
    /** L1 开启时缓存的版本号；超过租约时间重新读 Redis，并由其他节点的广播及时推进。 */
    private final ConcurrentMap<String, LeasedVersion> localVersions = new ConcurrentHashMap<>();
    private final ConcurrentMap<CacheNamespace, LocalRowState> localPartitions = new ConcurrentHashMap<>();
    private final long versionLeaseNanos;
    private final String eventChannel;
    private final RedisMessageListenerContainer eventListener;
    private final ConcurrentMap<String, Long> writeEpochs = new ConcurrentHashMap<>();
    private final AtomicLong writeSequence = new AtomicLong();
    private final AtomicLong failureToken = new AtomicLong(System.nanoTime());
    private final AtomicLong lastDropWarningNanos = new AtomicLong();
    private final ArrayBlockingQueue<WriteTask> writeQueue;
    private final Thread writeWorker;
    private volatile boolean acceptingWrites = true;

    private final LongAdder localHits = new LongAdder();
    private final LongAdder redisHits = new LongAdder();
    private final LongAdder misses = new LongAdder();
    private final LongAdder puts = new LongAdder();
    private final LongAdder oversizedEntries = new LongAdder();
    private final LongAdder serializationFailures = new LongAdder();
    private final LongAdder redisFailures = new LongAdder();
    private final LongAdder asynchronousDrops = new LongAdder();

    public RedisQueryCache(QueryCacheProperties common,
                           RedisCacheProperties properties,
                           RedisConnectionFactory connectionFactory,
                           com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.common = Objects.requireNonNull(common, "common");
        this.properties = Objects.requireNonNull(properties, "properties");
        this.codec = new RedisValueCodec(objectMapper, properties.getSerializer());
        this.maximumEntryBytes = megabytesToBytes(properties.getMaximumEntrySizeMb());
        this.recordStatistics = properties.isRecordStatistics();

        String prefix = properties.getKeyPrefix();
        this.queryPrefix = prefix + ":q:";
        this.applicationPrefix = prefix + ":a:";
        this.versionKey = prefix + ":meta:versions";
        this.partitionPrefix = prefix + ":meta:partition:";
        this.eventChannel = prefix + ":meta:events";
        this.versionLeaseNanos = ttlNanos(properties.getCaffeine().getVersionRefresh());

        this.values = valueTemplate(connectionFactory);
        this.metadata = new StringRedisTemplate(connectionFactory);
        this.metadata.afterPropertiesSet();
        this.hashes = metadata.opsForHash();
        this.local = properties.getCaffeine().isEnabled()
                ? localCache(properties.getCaffeine().getMaximumSize(), properties.isRecordStatistics())
                : null;

        if (properties.getWriteMode() == RedisWriteMode.ASYNC) {
            this.writeQueue = new ArrayBlockingQueue<>(ASYNC_QUEUE_CAPACITY);
            this.writeWorker = Thread.ofVirtual()
                    .name("yulinlin-redis-cache-writer")
                    .start(this::consumeWrites);
        } else {
            this.writeQueue = null;
            this.writeWorker = null;
        }
        this.eventListener = local != null && properties.getCaffeine().isBroadcast()
                ? subscribe(connectionFactory)
                : null;
    }

    /** 订阅其他节点的失效广播；连接失败时容器自行重试，期间靠版本租约兜底。 */
    private RedisMessageListenerContainer subscribe(RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) ->
                onEvent(new String(message.getBody(), StandardCharsets.UTF_8)), new ChannelTopic(eventChannel));
        container.afterPropertiesSet();
        container.start();
        return container;
    }

    private void onEvent(String event) {
        try {
            String[] parts = event.split("\n", 3);
            if (EVENT_VERSION.equals(parts[0]) && parts.length == 3) {
                long value = Long.parseLong(parts[2]);
                long now = System.nanoTime();
                localVersions.merge(parts[1], new LeasedVersion(value, now),
                        (current, received) -> received.value() >= current.value() ? received : current);
            } else if (EVENT_PARTITION.equals(parts[0]) && parts.length >= 2) {
                localPartitions.keySet().removeIf(namespace -> namespace.value().equals(parts[1]));
            }
        } catch (RuntimeException error) {
            log.warn("无法处理 Redis 缓存失效广播 event={}", event, error);
        }
    }

    private void publish(String event) {
        if (eventListener == null) return;
        try {
            metadata.convertAndSend(eventChannel, event);
        } catch (RuntimeException error) {
            redisFailure("发送缓存失效广播失败", eventChannel, error);
        }
    }

    @Override
    public boolean clearOnWrite() {
        return common.isClearOnWrite();
    }

    @Override
    public Duration resolveTtl(Duration requested, Set<CacheNamespace> namespaces) {
        return common.resolveTtl(requested, namespaces);
    }

    @Override
    public CacheKey scope(CacheKey key, Set<CacheNamespace> namespaces, Duration ttl) {
        List<CacheNamespace> sorted = namespaces.stream().sorted().toList();
        List<String> fields = new ArrayList<>(sorted.size() + 1);
        fields.add(GLOBAL_VERSION);
        for (CacheNamespace namespace : sorted) fields.add(namespace.value());
        long[] read = versions(fields);
        if (read == null) return failureScope(key, ttl);
        LinkedHashMap<CacheNamespace, Long> snapshot = new LinkedHashMap<>();
        for (int i = 0; i < sorted.size(); i++) snapshot.put(sorted.get(i), read[i + 1]);
        return key.scoped(read[0], snapshot, common.resolveKeyTtl(ttl));
    }

    /** 旧的按条件值作用域：没有登记行，无法按行失效，只能跟随整表版本。 */
    @Override
    public CacheKey scopePartition(CacheKey key, CachePartition partition, Duration ttl) {
        return scope(key, Set.of(partition.namespace()), ttl);
    }

    @Override
    public RowScope scopeRows(CacheKey key, CachePartition partition, String primaryKeyField, Duration ttl) {
        long[] global = versions(List.of(GLOBAL_VERSION));
        ScopeRead read = global == null ? null
                : local == null ? remoteScope(partition, primaryKeyField, ttl) : localScope(partition, primaryKeyField, ttl);
        // Redis 不可用：用一次性的 Key 直接回源，凭据为空，登记一定失败，不会写缓存
        if (read == null) return new RowScope(failureScope(key, ttl), null);
        CacheKey scoped = key.scopedPartition(global[0], read.tableVersion(), read.version(), common.resolveKeyTtl(ttl));
        boolean rowsUsable = primaryKeyField != null && primaryKeyField.equals(read.primaryKey());
        return new RowScope(scoped, new RowToken(partition, read, rowsUsable, System.nanoTime(), ttl));
    }

    @Override
    public boolean registerRows(RowScope scope, Set<String> rows) {
        if (!(scope.token() instanceof RowToken token)) return false;
        if (System.nanoTime() - token.scopedNanos() > MAX_LOAD_NANOS) return false;
        if (!token.rowsUsable() && rows != null && !rows.isEmpty()) rows = null;
        ScopeRead read = token.read();
        List<String> args = new ArrayList<>(12 + (rows == null ? 0 : rows.size()));
        args.add(read.valueVersionKey());
        args.add(Long.toString(read.version()));
        args.add(read.epoch());
        args.add(Long.toString(read.tableVersion()));
        args.add(read.generation());
        args.add(token.partition().field());
        args.add(Long.toString(read.watermark()));
        args.add(Long.toString(read.writes()));
        args.add(rows == null ? "any" : rows.isEmpty() ? "empty" : "rows");
        args.add(Long.toString(bindingTtlMillis(token.ttl())));
        args.add(partitionBase(token.partition().namespace()));
        args.add(Integer.toString(MAX_ROW_BINDINGS));
        if (rows != null) args.addAll(rows);
        try {
            Long result = metadata.execute(REGISTER_ROWS, List.of(partitionMetaKey(token.partition().namespace())),
                    args.toArray());
            return result != null && result == 1L;
        } catch (RuntimeException error) {
            redisFailure("登记缓存行失败", token.partition().namespace().value(), error);
            return false;
        }
    }

    @Override
    public CacheLookup get(CacheKey key, CacheValueType valueType) {
        return getEntry(queryPrefix + key.value(), bytes -> codec.decode(bytes, valueType));
    }

    @Override
    public void put(CacheKey key, CacheValueType valueType, Object value, Duration ttl) {
        putEntry(queryPrefix + key.value(), value, ttl, "query");
    }

    @Override
    public void invalidate(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) incrementVersion(namespace.value());
    }

    @Override
    public void invalidatePartitions(Set<CachePartition> partitions) {
        Set<CacheRowChange> changes = new java.util.LinkedHashSet<>();
        for (CachePartition partition : partitions) changes.add(CacheRowChange.bucketOnly(partition));
        invalidateRows(changes);
    }

    @Override
    public void invalidateRows(Set<CacheRowChange> changes) {
        Set<CacheNamespace> touched = new java.util.LinkedHashSet<>();
        for (CacheRowChange change : changes) {
            remoteInvalidateRows(change);
            touched.add(change.namespace());
        }
        for (CacheNamespace namespace : touched) {
            localPartitions.remove(namespace);
            publish(EVENT_PARTITION + "\n" + namespace.value());
        }
    }

    @Override
    public void invalidatePartitionTables(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) {
            try {
                metadata.execute(INVALIDATE_TABLE, List.of(partitionMetaKey(namespace)));
            } catch (RuntimeException error) {
                redisFailure("更新表分区版本失败", namespace.value(), error);
            }
            localPartitions.remove(namespace);
            publish(EVENT_PARTITION + "\n" + namespace.value());
        }
    }

    @Override
    public void invalidateAll() {
        incrementVersion(GLOBAL_VERSION);
        localPartitions.clear();
    }

    @Override
    public CacheLookup getApplication(String namespace, String key, Type valueType) {
        CacheKey cacheKey = applicationKey(namespace, key);
        return getEntry(applicationPrefix + cacheKey.value(), bytes -> codec.decode(bytes, valueType));
    }

    @Override
    public void putApplication(String namespace, String key, Object value, Duration ttl) {
        putEntry(applicationPrefix + applicationKey(namespace, key).value(), value, ttl, "application");
    }

    @Override
    public boolean containsApplication(String namespace, String key) {
        String physicalKey = applicationPrefix + applicationKey(namespace, key).value();
        if (local != null && local.getIfPresent(physicalKey) != null) return true;
        try {
            return Boolean.TRUE.equals(values.hasKey(physicalKey));
        } catch (RuntimeException error) {
            redisFailure("检查业务缓存失败", physicalKey, error);
            return false;
        }
    }

    @Override
    public boolean removeApplication(String namespace, String key) {
        String physicalKey = applicationPrefix + applicationKey(namespace, key).value();
        boolean localPresent = local != null && local.asMap().remove(physicalKey) != null;
        synchronized (redisMutationLock) {
            writeEpochs.put(physicalKey, writeSequence.incrementAndGet());
            if (writeQueue != null) writeQueue.removeIf(task -> task.key().equals(physicalKey));
            try {
                return Boolean.TRUE.equals(values.delete(physicalKey)) || localPresent;
            } catch (RuntimeException error) {
                redisFailure("删除业务缓存失败", physicalKey, error);
                return localPresent;
            }
        }
    }

    @Override
    public void invalidateApplication(String namespace) {
        incrementVersion(APPLICATION_NAMESPACE_PREFIX + namespace);
    }

    @Override
    public void clearApplication() {
        incrementVersion(APPLICATION_GLOBAL_VERSION);
    }

    public Stats stats() {
        return new Stats(localHits.sum(), redisHits.sum(), misses.sum(), puts.sum(),
                oversizedEntries.sum(), serializationFailures.sum(), redisFailures.sum(),
                asynchronousDrops.sum());
    }

    public void resetStatistics() {
        localHits.reset();
        redisHits.reset();
        misses.reset();
        puts.reset();
        oversizedEntries.reset();
        serializationFailures.reset();
        redisFailures.reset();
        asynchronousDrops.reset();
    }

    public long estimatedLocalSize() {
        return local == null ? 0L : local.estimatedSize();
    }

    public com.github.benmanes.caffeine.cache.stats.CacheStats localStats() {
        return local == null
                ? com.github.benmanes.caffeine.cache.stats.CacheStats.empty()
                : local.stats();
    }

    @Override
    public void close() {
        if (eventListener != null) {
            try {
                eventListener.stop();
                eventListener.destroy();
            } catch (Exception error) {
                log.warn("关闭 Redis 缓存失效订阅失败", error);
            }
        }
        acceptingWrites = false;
        if (writeWorker == null) return;
        writeWorker.interrupt();
        try {
            writeWorker.join(Duration.ofSeconds(5));
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        if (writeWorker.isAlive()) {
            writeWorker.interrupt();
            log.warn("Redis 缓存异步写线程未在 5 秒内完成，剩余任务数={}", writeQueue.size());
        }
    }

    private CacheLookup getEntry(String physicalKey, Decoder decoder) {
        if (local != null) {
            LocalEntry entry = local.getIfPresent(physicalKey);
            if (entry != null) {
                record(localHits);
                return CacheLookup.hit(entry.value());
            }
        }
        byte[] bytes;
        try {
            bytes = values.opsForValue().get(physicalKey);
        } catch (RuntimeException error) {
            redisFailure("读取缓存失败", physicalKey, error);
            record(misses);
            return CacheLookup.miss();
        }
        if (bytes == null) {
            record(misses);
            return CacheLookup.miss();
        }
        try {
            RedisValueCodec.Decoded decoded = decoder.decode(bytes);
            if (local != null) local.put(physicalKey,
                    new LocalEntry(decoded.value(), ttlNanos(decoded.ttl())));
            record(redisHits);
            return CacheLookup.hit(decoded.value());
        } catch (Exception error) {
            record(serializationFailures);
            record(misses);
            if (local != null) local.invalidate(physicalKey);
            synchronized (redisMutationLock) {
                try {
                    values.delete(physicalKey);
                } catch (RuntimeException deleteError) {
                    redisFailure("删除损坏缓存失败", physicalKey, deleteError);
                }
            }
            log.warn("缓存条目无法反序列化，已丢弃 key={}", physicalKey, error);
            return CacheLookup.miss();
        }
    }

    private void putEntry(String physicalKey, Object value, Duration requestedTtl, String kind) {
        Duration ttl = common.resolveTtl(requestedTtl);
        byte[] encoded;
        try {
            encoded = codec.encode(value, ttl);
        } catch (Exception error) {
            record(serializationFailures);
            log.warn("缓存条目无法序列化，已跳过 kind={} key={}", kind, physicalKey, error);
            return;
        }
        if (encoded.length > maximumEntryBytes) {
            record(oversizedEntries);
            log.warn("缓存条目超过大小限制，已跳过 kind={} key={} sizeBytes={} limitBytes={}",
                    kind, physicalKey, encoded.length, maximumEntryBytes);
            return;
        }
        if (local != null) local.put(physicalKey, new LocalEntry(value, ttlNanos(ttl)));
        record(puts);
        if (writeQueue == null) {
            writeSynchronously(new WriteTask(physicalKey, encoded, ttl, 0L));
            return;
        }
        long epoch = writeSequence.incrementAndGet();
        writeEpochs.put(physicalKey, epoch);
        if (!acceptingWrites || !writeQueue.offer(new WriteTask(physicalKey, encoded, ttl, epoch))) {
            writeEpochs.remove(physicalKey, epoch);
            record(asynchronousDrops);
            warnAsynchronousDrop(physicalKey);
        }
    }

    private void writeSynchronously(WriteTask task) {
        synchronized (redisMutationLock) {
            try {
                values.opsForValue().set(task.key(), task.value(), task.ttl());
            } catch (RuntimeException error) {
                redisFailure("写入缓存失败", task.key(), error);
            }
        }
    }

    private void consumeWrites() {
        ArrayList<WriteTask> buffer = new ArrayList<>(properties.getBatchSize());
        while (acceptingWrites || !writeQueue.isEmpty()) {
            try {
                WriteTask first = acceptingWrites
                        ? writeQueue.poll(250, TimeUnit.MILLISECONDS)
                        : writeQueue.poll();
                if (first == null) continue;
                buffer.add(first);
                writeQueue.drainTo(buffer, properties.getBatchSize() - 1);
                writePipeline(buffer);
                buffer.clear();
            } catch (InterruptedException ignored) {
                // close() interrupts the poll so the remaining queue can be drained immediately.
            } catch (RuntimeException error) {
                record(redisFailures);
                log.warn("Redis 缓存异步批量写入失败 batchSize={}", buffer.size(), error);
                buffer.clear();
            }
        }
    }

    private void writePipeline(List<WriteTask> tasks) {
        LinkedHashMap<String, WriteTask> latest = new LinkedHashMap<>();
        for (WriteTask task : tasks) latest.put(task.key(), task);
        synchronized (redisMutationLock) {
            List<WriteTask> current = latest.values().stream()
                    .filter(task -> writeEpochs.getOrDefault(task.key(), 0L) == task.epoch())
                    .toList();
            if (current.isEmpty()) return;
            StringRedisSerializer keySerializer = StringRedisSerializer.UTF_8;
            try {
                values.executePipelined((RedisCallback<Object>) connection -> {
                    for (WriteTask task : current) {
                        connection.stringCommands().set(
                                keySerializer.serialize(task.key()), task.value(),
                                Expiration.from(task.ttl()), RedisStringCommands.SetOption.UPSERT);
                    }
                    return null;
                }, RedisSerializer.byteArray());
            } finally {
                for (WriteTask task : current) writeEpochs.remove(task.key(), task.epoch());
            }
        }
    }

    private CacheKey applicationKey(String namespace, String key) {
        long[] read = versions(List.of(APPLICATION_GLOBAL_VERSION, APPLICATION_NAMESPACE_PREFIX + namespace));
        if (read == null) {
            long token = failureToken.incrementAndGet();
            return CacheKey.application(namespace, key, token, token);
        }
        return CacheKey.application(namespace, key, read[0], read[1]);
    }

    /**
     * 读取若干版本号：L1 开启时优先用租约内的本地值，其余字段用一次 HMGET 取回；失败返回 null。
     */
    private long[] versions(List<String> fields) {
        long[] result = new long[fields.size()];
        List<Integer> missing = new ArrayList<>(fields.size());
        long now = System.nanoTime();
        for (int i = 0; i < fields.size(); i++) {
            LeasedVersion leased = local == null ? null : localVersions.get(fields.get(i));
            if (leased != null && now - leased.loadedNanos() < versionLeaseNanos) result[i] = leased.value();
            else missing.add(i);
        }
        if (missing.isEmpty()) return result;
        List<String> requested = missing.stream().map(fields::get).toList();
        List<String> remote;
        try {
            remote = hashes.multiGet(versionKey, requested);
        } catch (RuntimeException error) {
            redisFailure("读取缓存版本失败", String.join(",", requested), error);
            return null;
        }
        long loaded = System.nanoTime();
        for (int j = 0; j < requested.size(); j++) {
            long value = number(remote == null ? null : remote.get(j));
            result[missing.get(j)] = value;
            if (local != null) {
                // 只前进不后退：广播或本节点写入可能已经推进到更新的版本。
                localVersions.merge(requested.get(j), new LeasedVersion(value, loaded),
                        (current, read) -> read.value() >= current.value() ? read
                                : new LeasedVersion(current.value(), loaded));
            }
        }
        return result;
    }

    private void incrementVersion(String field) {
        Long remote = null;
        try {
            remote = hashes.increment(versionKey, field, 1L);
        } catch (RuntimeException error) {
            redisFailure("更新缓存版本失败", field, error);
        }
        if (local != null) {
            Long remoteVersion = remote;
            long now = System.nanoTime();
            localVersions.compute(field, (ignored, current) -> {
                if (remoteVersion == null) {
                    // Redis 不可用时至少让本节点不再命中自己写之前的旧条目。
                    return current == null ? null : new LeasedVersion(current.value() + 1L, current.loadedNanos());
                }
                long value = current == null ? remoteVersion : Math.max(current.value() + 1L, remoteVersion);
                return new LeasedVersion(value, now);
            });
        }
        if (remote != null) publish(EVENT_VERSION + "\n" + field + "\n" + remote);
    }

    /**
     * L1 开启时在租约内复用条件值作用域，省掉一次 Redis 往返。复用的水位线和写入次数可能偏旧，
     * 只会让登记更保守；条件值版本的及时性由本节点写入时丢弃、其他节点的广播和租约共同保证。
     */
    private ScopeRead localScope(CachePartition partition, String primaryKeyField, Duration ttl) {
        long now = System.nanoTime();
        LocalRowState state = localPartitions.compute(partition.namespace(), (ignored, current) ->
                current == null || now - current.loadedNanos >= versionLeaseNanos
                        ? new LocalRowState(now) : current);
        String slot = partition.field() + ":" + partition.valueKey();
        synchronized (state) {
            ScopeRead cached = state.reads.get(slot);
            if (cached != null && (primaryKeyField == null || !cached.primaryKey().isEmpty())) return cached;
            ScopeRead remote = remoteScope(partition, primaryKeyField, ttl);
            if (remote != null && localPartitions.get(partition.namespace()) == state) state.reads.put(slot, remote);
            return remote;
        }
    }

    private ScopeRead remoteScope(CachePartition partition, String primaryKeyField, Duration ttl) {
        try {
            List<?> read = metadata.execute(SCOPE_ROWS, List.of(partitionMetaKey(partition.namespace())),
                    partition.field(), partition.valueKey(), String.valueOf(versionKeyTtlMillis(ttl)),
                    primaryKeyField == null ? "" : primaryKeyField, partitionBase(partition.namespace()));
            if (read == null || read.size() != 8) throw new IllegalStateException("分区版本脚本返回异常: " + read);
            return new ScopeRead(text(read.get(0)), Long.parseLong(text(read.get(1))), text(read.get(2)),
                    Long.parseLong(text(read.get(3))), Long.parseLong(text(read.get(4))),
                    Long.parseLong(text(read.get(5))), text(read.get(6)), text(read.get(7)));
        } catch (RuntimeException error) {
            redisFailure("读取缓存分区版本失败", partition.namespace().value(), error);
            return null;
        }
    }

    private void remoteInvalidateRows(CacheRowChange change) {
        List<String> args = new ArrayList<>();
        args.add(partitionBase(change.namespace()));
        args.add(Long.toString(LAST_MODIFIED_TTL_MILLIS));
        args.add(change.isInsert() ? "" : change.keyField());
        args.add(Integer.toString(change.buckets().size()));
        for (CachePartition bucket : change.buckets()) {
            args.add(bucket.field());
            args.add(bucket.valueKey());
        }
        args.add(Integer.toString(change.fields().size()));
        args.addAll(change.fields());
        if (change.isInsert()) {
            args.add(Integer.toString(change.insertedFields().size()));
            args.addAll(change.insertedFields());
        }
        try {
            metadata.execute(INVALIDATE_ROWS, List.of(partitionMetaKey(change.namespace())), args.toArray());
        } catch (RuntimeException error) {
            redisFailure("更新缓存分区版本失败", change.namespace().value(), error);
        }
    }

    /** 条件值版本键的 TTL 跟随查询 TTL；提前过期只会让下次读取换新版本（一次未命中），不会读到旧数据。 */
    private long versionKeyTtlMillis(Duration requestedTtl) {
        Duration ttl = common.resolveTtl(requestedTtl);
        try {
            return Math.max(1000L, ttl.toMillis());
        } catch (ArithmeticException ignored) {
            return 0L;
        }
    }

    /** 行绑定至少要活得和它保护的缓存条目一样久；多留一分钟覆盖异步写入的延迟。0 表示不过期。 */
    private long bindingTtlMillis(Duration requestedTtl) {
        long ttl = versionKeyTtlMillis(requestedTtl);
        return ttl == 0L ? 0L : ttl + Duration.ofMinutes(1).toMillis();
    }

    private CacheKey failureScope(CacheKey key, Duration ttl) {
        return key.scoped(failureToken.incrementAndGet(), Map.of(), common.resolveKeyTtl(ttl));
    }

    /** 同一张表的分区元数据、版本键、行绑定用同一个 hash tag，Redis Cluster 下脚本的 Key 落在同一槽位。 */
    private String partitionBase(CacheNamespace namespace) {
        return partitionPrefix + "{" + safe(namespace.value()) + "}";
    }

    private String partitionMetaKey(CacheNamespace namespace) {
        return partitionBase(namespace) + ":rs";
    }

    private static String text(Object value) {
        if (value instanceof byte[] bytes) return new String(bytes, StandardCharsets.UTF_8);
        return String.valueOf(value);
    }

    private static String safe(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private void redisFailure(String message, String key, RuntimeException error) {
        record(redisFailures);
        log.warn("{} key={}", message, key, error);
    }

    private void warnAsynchronousDrop(String key) {
        long now = System.nanoTime();
        long previous = lastDropWarningNanos.get();
        if (previous != 0L && now - previous < Duration.ofMinutes(1).toNanos()) return;
        if (lastDropWarningNanos.compareAndSet(previous, now)) {
            log.warn("Redis 缓存异步写队列已满或正在关闭，已跳过 L2 写入 key={} queueSize={}",
                    key, writeQueue.size());
        }
    }

    private void record(LongAdder counter) {
        if (recordStatistics) counter.increment();
    }

    private static long number(String value) {
        return value == null ? 0L : Long.parseLong(value);
    }

    private static long ttlNanos(Duration ttl) {
        try {
            return ttl.toNanos();
        } catch (ArithmeticException ignored) {
            return Long.MAX_VALUE;
        }
    }

    private static long megabytesToBytes(long megabytes) {
        try {
            return Math.multiplyExact(megabytes, 1024L * 1024L);
        } catch (ArithmeticException error) {
            throw new IllegalArgumentException("maximum-entry-size-mb is too large", error);
        }
    }

    private static RedisTemplate<String, byte[]> valueTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, byte[]> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(StringRedisSerializer.UTF_8);
        template.setValueSerializer(RedisSerializer.byteArray());
        template.setHashKeySerializer(StringRedisSerializer.UTF_8);
        template.setHashValueSerializer(RedisSerializer.byteArray());
        template.afterPropertiesSet();
        return template;
    }

    private static Cache<String, LocalEntry> localCache(long maximumSize, boolean recordStats) {
        Caffeine<String, LocalEntry> builder = Caffeine.newBuilder()
                .maximumSize(maximumSize)
                .expireAfter(new Expiry<String, LocalEntry>() {
                    @Override public long expireAfterCreate(String key, LocalEntry value, long currentTime) {
                        return value.ttlNanos();
                    }
                    @Override public long expireAfterUpdate(String key, LocalEntry value,
                                                            long currentTime, long currentDuration) {
                        return value.ttlNanos();
                    }
                    @Override public long expireAfterRead(String key, LocalEntry value,
                                                          long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                });
        if (recordStats) builder.recordStats();
        return builder.build();
    }

    public record Stats(long localHits, long redisHits, long misses, long puts,
                        long oversizedEntries, long serializationFailures,
                        long redisFailures, long asynchronousDrops) {
    }

    private record LocalEntry(Object value, long ttlNanos) {
    }

    private record WriteTask(String key, byte[] value, Duration ttl, long epoch) {
    }

    /** 一次条件值作用域读取的结果，同时是回源后登记的凭据。 */
    private record ScopeRead(String epoch, long tableVersion, String generation, long version,
                             long watermark, long writes, String primaryKey, String valueVersionKey) {
    }

    private record RowToken(CachePartition partition, ScopeRead read, boolean rowsUsable,
                            long scopedNanos, Duration ttl) {
    }

    private record LeasedVersion(long value, long loadedNanos) {
    }

    private static final class LocalRowState {
        private final long loadedNanos;
        private final Map<String, ScopeRead> reads = new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, ScopeRead> eldest) {
                return size() > MAX_LOCAL_PARTITION_VALUES;
            }
        };

        private LocalRowState(long loadedNanos) {
            this.loadedNanos = loadedNanos;
        }
    }

    @FunctionalInterface
    private interface Decoder {
        RedisValueCodec.Decoded decode(byte[] value) throws Exception;
    }
}
