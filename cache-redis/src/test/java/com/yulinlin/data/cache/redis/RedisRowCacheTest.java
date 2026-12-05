package com.yulinlin.data.cache.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import com.yulinlin.data.core.cache.RowCacheContract;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 真实 Redis 上的按主键行失效契约测试。两个实例共享同一前缀、不开 L1：
 * 并发测试里一个实例写、另一个实例读，验证跨实例也不会读到提交前的旧值。
 */
@EnabledIfSystemProperty(named = "redis.test.host", matches = ".+")
class RedisRowCacheTest extends RowCacheContract {
    final List<AutoCloseable> closing = new ArrayList<>();
    LettuceConnectionFactory factory;
    String prefix;
    QueryCache peer;

    protected boolean l1() {
        return false;
    }

    RedisQueryCache node() {
        if (factory == null) {
            var config = new RedisStandaloneConfiguration(System.getProperty("redis.test.host"),
                    Integer.getInteger("redis.test.port", 6379));
            factory = new LettuceConnectionFactory(config);
            factory.afterPropertiesSet();
            factory.start();
            prefix = "row-test-" + UUID.randomUUID();
        }
        var properties = new RedisCacheProperties();
        properties.setKeyPrefix(prefix);
        properties.setWriteMode(RedisWriteMode.SYNC);
        properties.getCaffeine().setEnabled(l1());
        properties.getCaffeine().setVersionRefresh(Duration.ofSeconds(1));
        var cache = new RedisQueryCache(new QueryCacheProperties(), properties, factory, new ObjectMapper());
        closing.add(cache);
        return cache;
    }

    @Override protected QueryCache newCache() {
        QueryCache cache = node();
        peer = l1() ? null : node();
        return cache;
    }

    @Override protected QueryCache peer() {
        return peer;
    }

    @AfterEach void closeNodes() throws Exception {
        for (AutoCloseable closeable : closing) closeable.close();
        closing.clear();
        if (factory != null) factory.destroy();
        factory = null;
    }
}
