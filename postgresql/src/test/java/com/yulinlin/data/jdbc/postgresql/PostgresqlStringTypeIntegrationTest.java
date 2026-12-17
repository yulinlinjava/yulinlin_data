package com.yulinlin.data.jdbc.postgresql;

import com.yulinlin.data.core.session.RequestType;
import com.yulinlin.data.core.wrapper.impl.InsertWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.sql.SQLException;
import java.util.Map;

import static com.yulinlin.data.jdbc.postgresql.PostgresqlTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** 文档要求连接使用 stringtype=unspecified；缺少时启动给出警告，写 jsonb 报错的原因也能对上。 */
@EnabledIfSystemProperty(named = "pg.test.url", matches = "jdbc:postgresql:.*")
class PostgresqlStringTypeIntegrationTest {

    @Test void documentedSettingWritesJsonbWithoutWarning() throws Exception {
        try (var connection = connect(); var ddl = connection.createStatement()) {
            assertFalse(PostgresqlSession.warnIfStringsBoundAsVarchar(connection));
            ddl.execute("CREATE TEMP TABLE pg_samples (id bigint PRIMARY KEY, document_data jsonb)");
            var insert = new InsertWrapper<>().table("pg_temp.pg_samples");
            insert.fields().field("id", 1L).field("payloadData", Map.of("name", "ok"));
            try (var statement = prepare(connection, sql(insert, RequestType.insert))) {
                assertEquals(1, statement.executeUpdate());
            }
        }
    }

    @Test void driverDefaultIsDetectedAndFailsOnJsonbAsExplained() throws Exception {
        try (var connection = connectWithDriverDefaults(); var ddl = connection.createStatement()) {
            assertTrue(PostgresqlSession.warnIfStringsBoundAsVarchar(connection));
            ddl.execute("CREATE TEMP TABLE pg_samples (id bigint PRIMARY KEY, document_data jsonb)");
            var insert = new InsertWrapper<>().table("pg_temp.pg_samples");
            insert.fields().field("id", 1L).field("payloadData", Map.of("name", "bad"));
            try (var statement = prepare(connection, sql(insert, RequestType.insert))) {
                var error = assertThrows(SQLException.class, statement::executeUpdate);
                assertEquals("42804", error.getSQLState());
                assertTrue(error.getMessage().contains("expression is of type character varying"), error.getMessage());
            }
        }
    }
}
