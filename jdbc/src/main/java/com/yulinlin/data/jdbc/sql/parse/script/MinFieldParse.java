package com.yulinlin.data.jdbc.sql.parse.script;

import com.yulinlin.data.core.node.metrics.MinMetrics;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.jdbc.sql.parse.AliasUtil;

public class MinFieldParse implements IParse<MinMetrics> {

    @Override
    public Object parse(MinMetrics condition, IParamsContext params, IParseManager parseManager) {
        String key = AliasUtil.parse(condition,params) ;
        return "min("+key+")";
    }

}
