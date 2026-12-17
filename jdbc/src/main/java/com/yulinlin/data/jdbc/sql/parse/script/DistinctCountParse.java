package com.yulinlin.data.jdbc.sql.parse.script;


import com.yulinlin.data.core.node.metrics.DistinctCountMetrics;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.jdbc.sql.parse.AliasUtil;

public class DistinctCountParse implements IParse<DistinctCountMetrics> {

    @Override
    public Object parse(DistinctCountMetrics condition, IParamsContext params, IParseManager parseManager) {
        String key = AliasUtil.parse(condition,params) ;
        return "count(DISTINCT "+key+")";
    }
}
