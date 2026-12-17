package com.yulinlin.data.jdbc.postgresql.parse;

import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.jdbc.PageSqlUtil;
import com.yulinlin.data.jdbc.sql.SqlPage;

public class PageParse implements IParse<SqlPage> {
    @Override public String parse(SqlPage page, IParamsContext params, IParseManager manager) {
        return PageSqlUtil.postgresqlPageSql(page.page(), page.size());
    }
}
