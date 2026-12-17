package com.yulinlin.data.core.session;

import com.yulinlin.data.cache.CacheKey;
import com.yulinlin.data.cache.CacheLookup;
import com.yulinlin.data.cache.CacheNamespace;
import com.yulinlin.data.cache.CachePartition;
import com.yulinlin.data.cache.CacheValueType;
import com.yulinlin.data.cache.QueryCache;
import com.yulinlin.data.cache.RowScope;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.cache.CacheMissException;
import com.yulinlin.data.core.cache.CacheMode;
import com.yulinlin.data.core.cache.CacheNamespaceResolver;
import com.yulinlin.data.core.cache.CachePartitionResolver;
import com.yulinlin.data.core.cache.OrmCacheKeyFactory;
import com.yulinlin.data.core.parse.ParseResult;
import com.yulinlin.data.core.parse.ParseType;
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.wrapper.impl.AbstractSelectWrapper;
import com.yulinlin.data.lang.reflection.ReflectionUtil;
import com.yulinlin.data.lang.util.SegmentLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.function.Supplier;

/**
 * {@link AbstractSession} 的查询缓存读写：缓存键与命名空间、分区与行登记、防击穿锁和调试日志。
 * 每个 Session 实例持有一个，缓存提供者每次从所属 Session 读取，跟随 setQueryCache 的替换。
 */
final class QueryCacheSupport {

    private static final Logger CACHE_LOG = LoggerFactory.getLogger("com.yulinlin.data.cache.QueryCache");

    /** 结果超过这个行数时不登记具体行，绑定到“任意行”标记，表内任何写入都会失效。 */
    static final int MAX_CACHE_ROWS = 64;

    private static final Map<Class<?>, Optional<String>> CACHE_PRIMARY_KEYS = new ConcurrentHashMap<>();

    private final AbstractSession owner;

    private final SegmentLock segmentLock = new SegmentLock();

    QueryCacheSupport(AbstractSession owner) {
        this.owner = owner;
    }

    private QueryCache cache() {
        return owner.getCacheManager();
    }

    /** Cache partition metadata must follow the same entity mapping and coder path as SQL parameters. */
    String cacheColumn(Class<?> sourceClass, String field) {
        return com.yulinlin.data.core.alias.AliasContent.newInstance(sourceClass, owner.isMapUnderscoreToCamelCase())
                .toColumn(field);
    }

    Object cachePartitionValue(Object value) {
        return owner.getCoderManager().createEncoderBuffer().encode(value);
    }

    /** 实体唯一的主键属性名；没有主键或有多个主键时返回 null。 */
    static String cachePrimaryKey(Class<?> entityClass) {
        if (entityClass == null) return null;
        return CACHE_PRIMARY_KEYS.computeIfAbsent(entityClass, type -> {
            String found = null;
            for (java.lang.reflect.Field field : ReflectionUtil.getAllDeclaredFields(type)) {
                JoinMeta meta = org.springframework.core.annotation.AnnotationUtils.findAnnotation(field, JoinMeta.class);
                if (meta == null || !meta.primaryKey()) continue;
                if (found != null) return Optional.empty();
                found = field.getName();
            }
            return Optional.ofNullable(found);
        }).orElse(null);
    }

    /** 主键对应的缓存列名，与分区条件字段使用同一套映射；无法确定时返回 null。 */
    String cachePrimaryKeyColumn(Class<?> entityClass, Class<?> sourceClass) {
        String property = cachePrimaryKey(entityClass);
        if (property == null) return null;
        try {
            String column = cacheColumn(sourceClass, property);
            return column != null && column.matches("[A-Za-z_][A-Za-z0-9_$]*")
                    ? column.toLowerCase(Locale.ROOT) : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 结果包含的主键行（{@link CachePartition#valueKey()} 形式）。空结果返回空集合；
     * 行数过多、没有主键或主键值无法编码时返回 null。
     */
    Set<String> cacheRows(Object value, CachePartition partition, String primaryKeyColumn, Class<?> entityClass) {
        if (!(value instanceof Collection<?> list)) return null;
        if (list.isEmpty()) return Set.of();
        if (primaryKeyColumn == null || list.size() > MAX_CACHE_ROWS) return null;
        String property = cachePrimaryKey(entityClass);
        Set<String> rows = new LinkedHashSet<>();
        try {
            for (Object row : list) {
                if (row == null) return null;
                Object id = ReflectionUtil.invokeGetter(row, property);
                CachePartition bucket = CachePartition.of(partition.namespace(), primaryKeyColumn,
                        cachePartitionValue(id)).orElse(null);
                if (bucket == null) return null;
                rows.add(bucket.valueKey());
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return rows;
    }

    private record RowRegistration(RowScope scope, CachePartition partition, String primaryKeyColumn,
                                   Class<?> entityClass) {
    }

    private boolean registerRows(RowRegistration registration, Object value) {
        if (registration == null) return true;
        Set<String> rows = cacheRows(value, registration.partition(), registration.primaryKeyColumn(),
                registration.entityClass());
        return cache().registerRows(registration.scope(), rows);
    }

    @SuppressWarnings("unchecked")
    <E> E getCacheValue(QueryRequest<?> request, ParseResult result, Supplier<E> callable) {
        QueryCache cacheManager = cache();
        CacheMode mode = request.getCacheMode();
        if (mode == CacheMode.NONE) return callable.get();

        boolean lockQuery = result.getType() == ParseType.select
                && request.getWrapper() instanceof AbstractSelectWrapper<?> select
                && select.isLock();
        boolean transactionActive = owner.isOpenTransaction();
        if (lockQuery || transactionActive) {
            if (mode == CacheMode.CACHE_ONLY) {
                throw new CacheMissException(lockQuery
                        ? "行锁查询不能从缓存获取，CACHE_ONLY 无法执行"
                        : "事务内查询不会访问全局缓存，CACHE_ONLY 无法执行");
            }
            cacheBypassDebug(result, lockQuery ? "lock-query" : "transaction");
            return callable.get();
        }

        if (!cacheManager.available()) {
            if (mode == CacheMode.CACHE_ONLY) {
                throw new CacheMissException("未配置查询缓存提供者，CACHE_ONLY 无法执行");
            }
            cacheBypassDebug(result, "no-provider");
            return callable.get();
        }

        CacheKey cacheKey = OrmCacheKeyFactory.query(
                owner.group(), owner.cluster(), owner.getClass(), request.getEntityClass(),
                request.getFromClass(), result.getType(), request.getWrapper(), request.getIndexHint());
        Set<CacheNamespace> namespaces = CacheNamespaceResolver.resolve(
                owner.getClass(), owner.group(), request.getFromClass(), request.getWrapper(),
                request.getCacheNamespaces());
        Duration cacheTtl = cacheManager.resolveTtl(request.getCacheTtl(), namespaces);
        CachePartition partition = null;
        RowScope rowScope = null;
        if (result.getType() == ParseType.select && namespaces.size() == 1) {
            CacheNamespace namespace = namespaces.iterator().next();
            partition = CachePartitionResolver.query(namespace, request.getWrapper(),
                    field -> cacheColumn(request.getFromClass(), field),
                    this::cachePartitionValue).orElse(null);
        }
        String primaryKeyColumn = null;
        if (partition != null) {
            primaryKeyColumn = cachePrimaryKeyColumn(request.getEntityClass(), request.getFromClass());
            rowScope = cacheManager.scopeRows(cacheKey, partition, primaryKeyColumn, cacheTtl);
        }
        if (rowScope != null) cacheKey = rowScope.key();
        else cacheKey = partition == null
                ? cacheManager.scope(cacheKey, namespaces, cacheTtl)
                : cacheManager.scopePartition(cacheKey, partition, cacheTtl);
        RowRegistration registration = rowScope == null ? null
                : new RowRegistration(rowScope, partition, primaryKeyColumn, request.getEntityClass());
        CacheValueType valueType = result.getType() == ParseType.count
                ? CacheValueType.scalar(Integer.class)
                : CacheValueType.listOf(request.getEntityClass());

        if (mode == CacheMode.REFRESH) {
            E value = callable.get();
            if (registerRows(registration, value)) {
                cacheManager.put(cacheKey, valueType, value, cacheTtl);
                cacheDebug("REFRESH", cacheKey, result);
            } else {
                cacheDebug("SKIP_PUT", cacheKey, result);
            }
            return value;
        }

        CacheLookup lookup = cacheManager.get(cacheKey, valueType);
        if (lookup.hit()) {
            cacheDebug("HIT", cacheKey, result);
            return (E) lookup.value();
        }
        cacheDebug("MISS", cacheKey, result);
        if (mode == CacheMode.CACHE_ONLY) {
            throw new CacheMissException("缓存未命中，CACHE_ONLY 不允许访问数据源: " + cacheKey.value());
        }

        Lock cacheLock = segmentLock.getLock(cacheKey);
        cacheLock.lock();
        try {
            lookup = cacheManager.get(cacheKey, valueType);
            if (lookup.hit()) {
                cacheDebug("HIT_AFTER_WAIT", cacheKey, result);
                return (E) lookup.value();
            }
            E value = callable.get();
            if (registerRows(registration, value)) {
                cacheManager.put(cacheKey, valueType, value, cacheTtl);
                cacheDebug("PUT", cacheKey, result);
            } else {
                // 回源期间结果涉及的行被修改过，这次结果可能已经过期，不写缓存
                cacheDebug("SKIP_PUT", cacheKey, result);
            }
            return value;
        } finally {
            cacheLock.unlock();
        }
    }

    private void cacheDebug(String event, CacheKey key, ParseResult result) {
        try {
            if (CACHE_LOG.isDebugEnabled()) {
                CACHE_LOG.debug("缓存访问 event={} group={} type={} key={}", event, owner.group(),
                        result == null ? "unknown" : result.getType(), key == null ? "unknown" : key.value());
            }
        } catch (RuntimeException ignored) {
            // Cache observability must never change a query's result.
        }
    }

    private void cacheBypassDebug(ParseResult result, String reason) {
        try {
            if (CACHE_LOG.isDebugEnabled()) {
                CACHE_LOG.debug("缓存已跳过 group={} type={} reason={}", owner.group(),
                        result == null ? "unknown" : result.getType(), reason);
            }
        } catch (RuntimeException ignored) {
            // Cache observability must never change a query's result.
        }
    }
}
