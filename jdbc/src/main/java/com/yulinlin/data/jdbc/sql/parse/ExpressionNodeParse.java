package com.yulinlin.data.jdbc.sql.parse;


import com.yulinlin.data.core.node.CommandNode;
import com.yulinlin.data.core.parse.*;
import com.yulinlin.data.jdbc.session.SqlNode;

import java.util.Map;

public class ExpressionNodeParse implements IParse<CommandNode<String>> {

    @Override
    public Object parse(CommandNode<String> condition, IParamsContext params, IParseManager parseManager) {
        if(condition.getParams() != null){
            for (Map.Entry<String, Object> stringObjectEntry : condition.getParams().entrySet()) {
                params.put(stringObjectEntry.getKey(),stringObjectEntry.getValue());
            }
        }


        SqlNode node =  new SqlNode(condition.getExpression(),  params.getDataBuffer());
        node.setTypedRow(params.getSourceClass() == com.yulinlin.data.core.request.TypedRow.class);
        if (condition.getMaxRows() != null) node.setMaxRows(condition.getMaxRows());

        return new ParseResult(condition.getType(),node,params);



    }
}
