package com.yulinlin.data.elasticsearch.parse.base;

import com.yulinlin.data.elasticsearch.parse.EsValues;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.QueryBuilders;
import co.elastic.clients.json.JsonData;
import com.yulinlin.data.core.node.base.Lte;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.elasticsearch.parse.AliasUtil;

public class LteParse implements IParse<Lte> {

    @Override
    public Query parse(Lte condition, IParamsContext params, IParseManager parseManager) {

        String key =AliasUtil.parse(condition,params);
        Object value =  EsValues.encode(params, condition.getValue());
        return QueryBuilders.range()
                .untyped(range -> range.field(key).lte(JsonData.of(value)))
                .build()._toQuery();


    }
}
