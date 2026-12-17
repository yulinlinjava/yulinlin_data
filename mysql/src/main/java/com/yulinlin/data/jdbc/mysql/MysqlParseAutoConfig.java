package com.yulinlin.data.jdbc.mysql;

import com.yulinlin.data.jdbc.DataJdbcApplication;
import com.yulinlin.data.jdbc.mysql.coder.MysqlCoderManager;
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
@EnableConfigurationProperties(MysqlProperties.class)
public class MysqlParseAutoConfig {
    @Bean("mysqlSessionFactory")
    @ConditionalOnMissingBean(name = "mysqlSessionFactory")
    public JdbcSessionFactory mysqlSessionFactory(MysqlProperties properties) {
        return new JdbcSessionFactory("jdbc:mysql:", MysqlSession::new, properties,
                new MysqlCoderManager());
    }

    @Bean("mysqlSession")
    @ConditionalOnMissingBean(name = {"mysqlSession", "jdbcSession"})
    @ConditionalOnSingleCandidate(DataSource.class)
    public JdbcSession mysqlSession(DataSource dataSource,
            @Qualifier("mysqlSessionFactory") JdbcSessionFactory factory,
            MysqlProperties properties) {
        MysqlSession session = (MysqlSession) factory.create(dataSource, "mysql");
        session.configure(properties);
        if (properties.getSchemaMode() != SchemaMode.NONE) {
            session.initializeSchema(SchemaEntityScanner.scan(properties.getSchemaPackages()));
        }
        return session;
    }
}
