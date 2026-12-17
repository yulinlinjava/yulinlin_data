package com.yulinlin.data.monitor;

import com.yulinlin.data.core.YulinlinCoreAutoConfig;
import com.yulinlin.data.jdbc.DataJdbcApplication;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = {YulinlinCoreAutoConfig.class, DataJdbcApplication.class})
@EnableConfigurationProperties(MonitorProperties.class)
@ConditionalOnProperty(prefix = "yulinlin.monitor", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MonitorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SqlRiskMonitor sqlRiskMonitor(MonitorProperties properties) {
        return new SqlRiskMonitor(properties);
    }

    @Bean
    @ConditionalOnMissingBean(SqlRiskDetector.class)
    public SqlRiskDetector sqlRiskDetector() { return new DruidSqlRiskDetector(); }

    @Bean
    public SqlRiskExecutionGuard sqlRiskExecutionGuard(SqlRiskDetector detector, MonitorProperties properties,
                                                       SqlRiskMonitor monitor) {
        return new SqlRiskExecutionGuard(detector, properties, monitor);
    }

    @Bean
    @ConditionalOnMissingBean
    public DatabaseMonitor databaseMonitor(MonitorProperties properties) {
        return new DefaultDatabaseMonitor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public MonitorExecutionListener monitorExecutionListener(DatabaseMonitor monitor) {
        return new MonitorExecutionListener(monitor);
    }

}
