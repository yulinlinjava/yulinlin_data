package com.yulinlin.data.jdbc.postgresql;

import com.yulinlin.data.jdbc.postgresql.parse.NameParse;
import com.yulinlin.data.jdbc.postgresql.parse.PageParse;
import com.yulinlin.data.jdbc.postgresql.parse.group.DateParse;
import com.yulinlin.data.jdbc.postgresql.parse.group.IntervalParse;
import com.yulinlin.data.jdbc.sql.SqlParseManager;

/** Reuse shared CRUD; replace only the parsers with PostgreSQL SQL differences. */
public class PostgresqlParseManager extends SqlParseManager {
    public PostgresqlParseManager() {
        this(PostgresqlFullTextOptions.defaults());
    }

    public PostgresqlParseManager(PostgresqlFullTextOptions fullText) {
        registerFullText(java.util.Objects.requireNonNull(fullText, "fullText"));
    }

    @Override protected void init() {
        super.init();
        register(new NameParse());
        register(new PageParse());
        register(new DateParse());
        register(new IntervalParse());
    }

    private void registerFullText(PostgresqlFullTextOptions options) {
        register(new com.yulinlin.data.jdbc.postgresql.parse.base.MatchParse(options));
        register(new com.yulinlin.data.jdbc.postgresql.parse.select.AsFieldParse(options));
        register(new com.yulinlin.data.jdbc.postgresql.parse.statement.SqlSelectWrapperParse());
    }
}
