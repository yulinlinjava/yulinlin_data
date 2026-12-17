package com.yulinlin.data.jdbc.sql.parse.script;

import com.yulinlin.data.core.node.metrics.CountMetrics;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.jdbc.sql.parse.AliasUtil;

public class CountFieldParse implements IParse<CountMetrics> {

    @Override
    public Object parse(CountMetrics condition, IParamsContext params, IParseManager parseManager) {
        String key = AliasUtil.parse(condition,params) ;
        return "count("+key+")";
    }

}
