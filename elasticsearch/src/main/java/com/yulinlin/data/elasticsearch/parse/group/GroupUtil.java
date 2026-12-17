package com.yulinlin.data.elasticsearch.parse.group;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadValue;

public class GroupUtil {

    /** 解析分组/聚合函数时的当前聚合构造器，只在 EsGroupWrapperParse 的作用域内有值。 */
    private static final ThreadValue<Aggregation.Builder> builder = ThreadContexts.value("EsGroupUtil.builder");


    /** 设置 null 等同于清除。 */
    public static void set( Aggregation.Builder val){
        builder.set(val);
    }



    public static Aggregation.Builder  get( ){
        return builder.get();

    }

}
