package com.yulinlin.data.cache.caffeine;

import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import com.yulinlin.data.core.cache.RowCacheContract;

/** Caffeine 实现的按主键行失效契约测试。 */
class CaffeineRowCacheTest extends RowCacheContract {
    @Override protected QueryCache newCache() {
        return new CaffeineQueryCache(new QueryCacheProperties(), new CaffeineCacheProperties());
    }
}
