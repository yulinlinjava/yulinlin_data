package com.yulinlin.data.jdbc.sql.parse;

import com.yulinlin.data.core.node.AbstractMetaNode;
import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.core.session.RequestType;
import com.yulinlin.data.jdbc.sql.SqlParamsContext;
import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadStack;

public class AliasUtil {
    /** 别名开关作用域；以最外层的设置为准。 */
    private static final ThreadStack<Boolean> local = ThreadContexts.stack("JdbcAliasUtil.aliasScope");

    public static void push(boolean open) { local.push(open); }
    public static void pop() { local.pop(); }
    public static boolean ok() { return local.isEmpty() || local.bottom(); }

    public static boolean supportAlias(IParamsContext params) {
        return params.getRequestType() == RequestType.select
                || params.getRequestType() == RequestType.count
                || params.getRequestType() == RequestType.group;
    }

    public static String parse(String name, IParamsContext params) {
        return SqlParamsContext.nameParse(params).parse(name, params);
    }

    public static String parse(AbstractMetaNode node, IParamsContext params) {
        return SqlParamsContext.nameParse(params).parse(node, params, SqlParamsContext.parseManager(params));
    }
}
