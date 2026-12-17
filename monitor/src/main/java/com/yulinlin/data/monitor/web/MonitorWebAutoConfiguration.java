package com.yulinlin.data.monitor.web;

import com.yulinlin.data.monitor.DatabaseMonitor;
import com.yulinlin.data.monitor.MonitorAutoConfiguration;
import com.yulinlin.data.monitor.MonitorProperties;
import com.yulinlin.data.monitor.SqlRiskMonitor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/** 内置监控页面和只读接口；监控与 SQL 风险检测本身由 monitor-core 装配。 */
@AutoConfiguration(after = MonitorAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "yulinlin.monitor", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MonitorWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    SqlRiskApiController sqlRiskApiController(SqlRiskMonitor monitor) {
        return new SqlRiskApiController(monitor);
    }

    @Bean
    @ConditionalOnMissingBean
    MonitorWebMvcConfigurer monitorWebMvcConfigurer() {
        return new MonitorWebMvcConfigurer();
    }

    @Bean
    @ConditionalOnMissingBean
    MonitorApiController monitorApiController(DatabaseMonitor monitor, MonitorProperties properties) {
        return new MonitorApiController(monitor, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    MonitorPageController monitorPageController() {
        return new MonitorPageController();
    }
}
