package com.yulinlin.data.cache.caffeine;

import com.yulinlin.data.cache.QueryCacheProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(beforeName = "com.yulinlin.data.core.YulinlinCoreAutoConfig")
@EnableConfigurationProperties({QueryCacheProperties.class, CaffeineCacheProperties.class})
public class CaffeineCacheAutoConfiguration {

    @Bean
    public CaffeineQueryCache caffeineQueryCache(QueryCacheProperties common,
                                                  CaffeineCacheProperties caffeine) {
        return new CaffeineQueryCache(common, caffeine);
    }
}
