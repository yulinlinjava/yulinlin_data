package com.yulinlin.data.cache.ehcache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.core.cache.QueryCache;
import com.yulinlin.data.core.cache.QueryCacheProperties;
import com.yulinlin.data.core.cache.RowCacheContract;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/** Ehcache 实现的按主键行失效契约测试。 */
class EhcacheRowCacheTest extends RowCacheContract {
    @TempDir Path directory;

    @Override protected QueryCache newCache() {
        var properties = new EhcacheProperties();
        properties.setDirectory(directory);
        return new EhcacheQueryCache(new QueryCacheProperties(), properties, new ObjectMapper());
    }
}
