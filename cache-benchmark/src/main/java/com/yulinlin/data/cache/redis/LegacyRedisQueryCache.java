package com.yulinlin.data.cache.redis;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.yulinlin.data.core.cache.CacheKey;
import com.yulinlin.data.core.cache.CacheLookup;
import com.yulinlin.data.core.cache.CacheNamespace;
import com.yulinlin.data.core.cache.CachePartition;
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
/** 升级前的 Redis 实现（单字段分区，第二个字段出现后整表降级），仅用于基准对比。 */
public final class LegacyRedisQueryCache implements QueryCache {
    @Override public String providerName() { return "redis"; }

    private static final Logger log = LoggerFactory.getLogger(LegacyRedisQueryCache.class);
    private static final String GLOBAL_VERSION = "@global";
    private static final String APPLICATION_GLOBAL_VERSION = "@application:global";
    private static final String APPLICATION_NAMESPACE_PREFIX = "@application:namespace:";
    /** 本地 L1 为每张表保留的条件值版本个数；淘汰后只是重新向 Redis 读取。 */
    private static final int MAX_LOCAL_PARTITION_VALUES = 4096;
    private static final String EVENT_VERSION = "v";
    private static final String EVENT_PARTITION = "p";

    /**
     * 读取分区版本，一次往返完成。条件值版本取自本表单调递增的序号（首次用 Redis TIME 播种），
     * 版本键带 TTL 自然回收；过期或失效后再次读取一定拿到新版本，因此不需要上限，也不会清空整表。
     */
    private static final RedisScript<List> SCOPE_PARTITION = new DefaultRedisScript<>("""
            local mode = redis.call('HGET', KEYS[1], 'mode')
            if not mode then
              redis.call('HSETNX', KEYS[1], 'mode', ARGV[1])
              mode = redis.call('HGET', KEYS[1], 'mode')
            end
            local tv = tonumber(redis.call('HGET', KEYS[1], 'table') or '0')
            if mode == '@table' then return {1, tv, 0} end
            if mode ~= ARGV[1] then
              redis.call('HSET', KEYS[1], 'mode', '@table')
              return {1, redis.call('HINCRBY', KEYS[1], 'table', 1), 0}
            end
            local v = redis.call('GET', KEYS[2])
            if v then
              if ARGV[2] ~= '0' then redis.call('PEXPIRE', KEYS[2], ARGV[2]) end
              return {0, tv, tonumber(v)}
            end
            if redis.call('HEXISTS', KEYS[1], 'seq') == 0 then
              local t = redis.call('TIME')
              redis.call('HSETNX', KEYS[1], 'seq', string.format('%.0f', tonumber(t[1]) * 1000000 + tonumber(t[2])))
            end
            local created = redis.call('HINCRBY', KEYS[1], 'seq', 1)
            local text = string.format('%.0f', created)
            if ARGV[2] == '0' then redis.call('SET', KEYS[2], text)
            else redis.call('SET', KEYS[2], text, 'PX', ARGV[2]) end
            return {0, tv, created}
            """, List.class);

    /** 失效单个条件值：删除其版本键，下次读取分配新版本；字段不一致时整表降级。 */
    private static final RedisScript<Long> INVALIDATE_PARTITION = new DefaultRedisScript<>("""
            local mode = redis.call('HGET', KEYS[1], 'mode')
            if (not mode) or mode == '@table' then return 0 end
            if mode == ARGV[1] then redis.call('DEL', KEYS[2]) return 1 end
            redis.call('HSET', KEYS[1], 'mode', '@table')
            redis.call('HINCRBY', KEYS[1], 'table', 1)
            return 2
            """, Long.class);

    /** 失效整张表的分区条目：表版本进入缓存 Key，递增后旧条目全部不可达，条件值版本键保留。 */
    private static final RedisScript<Long> INVALIDATE_PARTITION_TABLE = new DefaultRedisScript<>("""
            local mode = redis.call('HGET', KEYS[1], 'mode')
            if (not mode) or mode == '@table' then return 0 end
            redis.call('HINCRBY', KEYS[1], 'table', 1)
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
    private final ConcurrentMap<CacheNamespace, LocalPartitionState> localPartitions = new ConcurrentHashMap<>();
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

    public LegacyRedisQueryCache(QueryCacheProperties common,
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

    @Override
    public CacheKey scopePartition(CacheKey key, CachePartition partition, Duration ttl) {
        long[] global = versions(List.of(GLOBAL_VERSION));
        if (global == null) return failureScope(key, ttl);
        PartitionRead snapshot = local == null
                ? remotePartition(partition, ttl)
                : localPartition(partition, ttl);
        if (!snapshot.success()) return failureScope(key, ttl);
        if (snapshot.table()) return scope(key, Set.of(partition.namespace()), ttl);
        return key.scopedPartition(global[0], snapshot.tableVersion(),
                snapshot.partitionVersion(), common.resolveKeyTtl(ttl));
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
        for (CachePartition partition : partitions) {
            remoteInvalidatePartition(partition);
            LocalPartitionState state = localPartitions.get(partition.namespace());
            if (state != null) {
                synchronized (state) {
                    if (state.field != null && !state.field.equals(partition.field())) {
                        localPartitions.remove(partition.namespace(), state);
                    } else {
                        state.versions.remove(partition.valueKey());
                    }
                }
            }
            publish(EVENT_PARTITION + "\n" + partition.namespace().value());
        }
    }

    @Override
    public void invalidatePartitionTables(Set<CacheNamespace> namespaces) {
        for (CacheNamespace namespace : namespaces) {
            remoteInvalidatePartitionTable(namespace);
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

    private PartitionRead localPartition(CachePartition partition, Duration ttl) {
        long now = System.nanoTime();
        LocalPartitionState state = localPartitions.compute(partition.namespace(), (ignored, current) ->
                current == null || now - current.loadedNanos >= versionLeaseNanos
                        ? new LocalPartitionState(now) : current);
        synchronized (state) {
            if (state.table) return PartitionRead.table(state.tableVersion);
            Long version = state.versions.get(partition.valueKey());
            if (version != null && partition.field().equals(state.field)) {
                return PartitionRead.partition(state.tableVersion, version);
            }
            PartitionRead remote = remotePartition(partition, ttl);
            if (!remote.success()) return remote;
            if (remote.table()) {
                state.table = true;
                state.field = null;
                state.versions.clear();
            } else {
                if (state.field != null && !state.field.equals(partition.field())) state.versions.clear();
                state.field = partition.field();
                state.versions.put(partition.valueKey(), remote.partitionVersion());
            }
            state.tableVersion = remote.tableVersion();
            return remote;
        }
    }

    private PartitionRead remotePartition(CachePartition partition, Duration ttl) {
        try {
            List<?> read = metadata.execute(SCOPE_PARTITION,
                    List.of(partitionMetaKey(partition.namespace()), partitionValueKey(partition)),
                    partition.field(), String.valueOf(versionKeyTtlMillis(ttl)));
            if (read == null || read.size() != 3) throw new IllegalStateException("分区版本脚本返回异常: " + read);
            long tableVersion = ((Number) read.get(1)).longValue();
            if (((Number) read.get(0)).longValue() == 1L) return PartitionRead.table(tableVersion);
            return PartitionRead.partition(tableVersion, ((Number) read.get(2)).longValue());
        } catch (RuntimeException error) {
            redisFailure("读取缓存分区版本失败", partition.namespace().value(), error);
            return PartitionRead.failure();
        }
    }

    private void remoteInvalidatePartition(CachePartition partition) {
        try {
            metadata.execute(INVALIDATE_PARTITION,
                    List.of(partitionMetaKey(partition.namespace()), partitionValueKey(partition)),
                    partition.field());
        } catch (RuntimeException error) {
            redisFailure("更新缓存分区版本失败", partition.namespace().value(), error);
        }
    }

    private void remoteInvalidatePartitionTable(CacheNamespace namespace) {
        try {
            metadata.execute(INVALIDATE_PARTITION_TABLE, List.of(partitionMetaKey(namespace)));
        } catch (RuntimeException error) {
            redisFailure("更新表分区版本失败", namespace.value(), error);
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

    private CacheKey failureScope(CacheKey key, Duration ttl) {
        return key.scoped(failureToken.incrementAndGet(), Map.of(), common.resolveKeyTtl(ttl));
    }

    /** 同一张表的分区元数据和条件值版本键用同一个 hash tag，Redis Cluster 下脚本的多个 Key 落在同一槽位。 */
    private String partitionMetaKey(CacheNamespace namespace) {
        return partitionPrefix + "{" + safe(namespace.value()) + "}:state";
    }

    private String partitionValueKey(CachePartition partition) {
        return partitionPrefix + "{" + safe(partition.namespace().value()) + "}:v:"
                + partition.field() + ":" + partition.valueKey();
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

    private record PartitionRead(boolean success, boolean table,
                                 long tableVersion, long partitionVersion) {
        private static PartitionRead table(long tableVersion) {
            return new PartitionRead(true, true, tableVersion, 0L);
        }
        private static PartitionRead partition(long tableVersion, long partitionVersion) {
            return new PartitionRead(true, false, tableVersion, partitionVersion);
        }
        private static PartitionRead failure() {
            return new PartitionRead(false, false, 0L, 0L);
        }
    }

    private record LeasedVersion(long value, long loadedNanos) {
    }

    private static final class LocalPartitionState {
        private final long loadedNanos;
        private final Map<String, Long> versions = new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > MAX_LOCAL_PARTITION_VALUES;
            }
        };
        private String field;
        private boolean table;
        private long tableVersion;

        private LocalPartitionState(long loadedNanos) {
            this.loadedNanos = loadedNanos;
        }
    }

    @FunctionalInterface
    private interface Decoder {
        RedisValueCodec.Decoded decode(byte[] value) throws Exception;
    }
}
