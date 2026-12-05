package com.yulinlin.data.cache.redis;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** 开启本地 L1 时同样满足按主键行失效契约（单实例：本实例写入立即丢弃本地作用域）。 */
@EnabledIfSystemProperty(named = "redis.test.host", matches = ".+")
class RedisL1RowCacheTest extends RedisRowCacheTest {
    @Override protected boolean l1() {
        return true;
    }
}
