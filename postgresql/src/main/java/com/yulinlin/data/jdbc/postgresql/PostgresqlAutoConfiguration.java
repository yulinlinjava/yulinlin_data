package com.yulinlin.data.jdbc.postgresql;

import com.yulinlin.data.jdbc.DataJdbcApplication;
import com.yulinlin.data.jdbc.postgresql.coder.PostgresqlCoderManager;
import com.yulinlin.data.jdbc.session.JdbcSession;
import com.yulinlin.data.jdbc.session.JdbcSessionFactory;
import com.yulinlin.data.core.schema.SchemaEntityScanner;
import com.yulinlin.data.core.schema.SchemaMode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import javax.sql.DataSource;

@AutoConfiguration(after = {DataSourceAutoConfiguration.class, DataJdbcApplication.class})
@EnableConfigurationProperties(PostgresqlProperties.class)
public class PostgresqlAutoConfiguration {
    @Bean("postgresqlSessionFactory")
    @ConditionalOnMissingBean(name = "postgresqlSessionFactory")
    public JdbcSessionFactory postgresqlSessionFactory(PostgresqlProperties properties) {
        return new JdbcSessionFactory("jdbc:postgresql:", PostgresqlSession::new, properties,
                new PostgresqlCoderManager());
    }

    @Bean("postgresqlSession")
    @ConditionalOnMissingBean(name = {"postgresqlSession", "jdbcSession"})
    @ConditionalOnSingleCandidate(DataSource.class)
    public JdbcSession postgresqlSession(DataSource dataSource,
            @Qualifier("postgresqlSessionFactory") JdbcSessionFactory factory,
            PostgresqlProperties properties) {
        PostgresqlSession session = (PostgresqlSession) factory.create(dataSource, "postgresql");
        session.configure(properties);
        if (properties.getSchemaMode() != SchemaMode.NONE) {
            session.initializeSchema(SchemaEntityScanner.scan(properties.getSchemaPackages()));
        }
        return session;
    }
}
