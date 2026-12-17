package com.yulinlin.data.elasticsearch.parse;

import com.yulinlin.data.core.exception.NoticeException;
import com.yulinlin.data.core.node.AbstractMetaNode;
import com.yulinlin.data.core.node.MetaNode;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.elasticsearch.enums.EsKeys;
import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadValue;

public class AliasUtil {

    /** 未设置时默认转换为列名；set(true) 等同于恢复默认并清除线程状态。 */
    private static final ThreadValue<Boolean> local = ThreadContexts.value("EsAliasUtil.aliasOpen");


    public static void set(boolean open){
        local.set(open ? null : Boolean.FALSE);
    }

    public static String parse(String name, IParamsContext params) {
        if(!Boolean.FALSE.equals(local.get())){
            return
                    params.toColumn(
                         name
                    );
        }else {
            return name;

        }

    }
    public static String parse(AbstractMetaNode node, IParamsContext params) {

        String name = (String) node.get(EsKeys.name);
        if(name != null){
            return name;
        }

        if(node instanceof MetaNode){
            MetaNode m =(MetaNode) node;
           name = m.getKey();

            return parse(name,params);
        }else {
            throw new NoticeException("解析key失败");
        }

    }

}
