package com.yulinlin.data.jdbc.mysql;

import com.yulinlin.data.jdbc.JdbcSessionProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("yulinlin.mysql")
public class MysqlProperties extends JdbcSessionProperties {
    /**
     * 启动建表/加列/建索引时等待表元数据锁的最长秒数，只作用于结构初始化连接。
     * MySQL 默认 lock_wait_timeout 为一年，其他会话持有该表时 DDL 会无限等待并阻塞后续访问该表的查询。
     */
    private int schemaLockWaitTimeout = 10;

    public int getSchemaLockWaitTimeout() { return schemaLockWaitTimeout; }

    public void setSchemaLockWaitTimeout(int schemaLockWaitTimeout) {
        if (schemaLockWaitTimeout < 1) {
            throw new IllegalArgumentException("schemaLockWaitTimeout must be positive");
        }
        this.schemaLockWaitTimeout = schemaLockWaitTimeout;
    }
}
