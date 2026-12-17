package com.yulinlin.data.elasticsearch.parse.base;

import com.yulinlin.data.elasticsearch.parse.EsValues;
import java.util.Collection;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.QueryBuilders;
import co.elastic.clients.json.JsonData;
import com.yulinlin.data.core.node.base.Between;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.parse.IParse;
import com.yulinlin.data.core.parse.IParseManager;
import com.yulinlin.data.elasticsearch.parse.AliasUtil;

public class BetweenParse implements IParse<Between> {

    @Override
    public Query parse(Between condition, IParamsContext params, IParseManager parseManager) {

        String key =AliasUtil.parse(condition,params);
        Object[] value =  ((Collection<?>) EsValues.encode(params, condition.getValue())).toArray();


        return QueryBuilders.range()
                .untyped(range -> range.field(key)
                        .gte(JsonData.of(value[0]))
                        .lte(JsonData.of(value[1])))
                .build()._toQuery();
    }

}
