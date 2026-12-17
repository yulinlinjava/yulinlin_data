package com.yulinlin.data.jdbc.session;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class JdbcErrorsTest {

    @Test void postgresVarcharMismatchExplainsStringTypeSetting() {
        var error = new SQLException("ERROR: column \"document_data\" is of type jsonb but expression is of type character varying",
                "42804");
        String message = JdbcErrors.translate(error).getMessage();
        assertTrue(message.contains("document_data"), message);
        assertTrue(message.contains("stringtype=unspecified"), message);
    }

    @Test void otherErrorsKeepOriginalMessage() {
        var error = new SQLException("ERROR: column \"amount\" is of type numeric but expression is of type boolean", "42804");
        assertEquals("JDBC 执行失败：" + error.getMessage(), JdbcErrors.translate(error).getMessage());
    }
}
