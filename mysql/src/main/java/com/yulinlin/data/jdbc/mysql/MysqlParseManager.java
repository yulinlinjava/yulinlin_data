package com.yulinlin.data.jdbc.mysql;

import com.yulinlin.data.jdbc.sql.SqlParseManager;
import com.yulinlin.data.jdbc.mysql.parse.group.DateParse;
import com.yulinlin.data.jdbc.mysql.parse.group.IntervalParse;

/** MySQL additions to the shared JDBC CRUD dialect. */
public class MysqlParseManager extends SqlParseManager {
    @Override protected void init() {
        super.init();
        register(new com.yulinlin.data.jdbc.mysql.parse.NameParse());
        register(new DateParse());
        register(new IntervalParse());
    }
}
