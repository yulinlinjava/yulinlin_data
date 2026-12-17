package com.yulinlin.data.jdbc.session;

import com.yulinlin.data.core.exception.DuplicateDataException;
import com.yulinlin.data.core.exception.OrmException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;
import java.sql.SQLException;

/** 复用 JDBC 错误分类，对外仅暴露 ORM 异常。 */
final class JdbcErrors {
    private static final SQLExceptionSubclassTranslator TRANSLATOR = new SQLExceptionSubclassTranslator();
    private JdbcErrors() { }
    static RuntimeException translate(Throwable error) {
        if (error instanceof SQLException sql) {
            var translated = TRANSLATOR.translate("ORM JDBC 执行失败", null, sql);
            return translated instanceof DuplicateKeyException
                    ? new DuplicateDataException("数据重复：主键或唯一约束冲突", sql)
                    : new OrmException("JDBC 执行失败：" + sql.getMessage() + hint(sql), sql);
        }
        if (error instanceof RuntimeException runtime) return runtime;
        if (error instanceof Error fatal) throw fatal;
        return new OrmException("JDBC 执行失败", error);
    }

    /**
     * PostgreSQL 默认把字符串参数按 varchar 绑定，写入 json/jsonb/uuid/枚举等列会报 42804。
     * 这类错误几乎都是连接缺少 stringtype=unspecified，直接在异常里给出处理办法。
     */
    static String hint(SQLException sql) {
        String message = sql.getMessage();
        if ("42804".equals(sql.getSQLState()) && message != null
                && message.contains("expression is of type character varying"))
            return "。提示：PostgreSQL 连接需要 stringtype=unspecified，请在 JDBC URL 末尾加上 ?stringtype=unspecified"
                    + "（或数据源属性 stringtype=unspecified），见 doc/datasources/postgresql.md";
        return "";
    }
}
