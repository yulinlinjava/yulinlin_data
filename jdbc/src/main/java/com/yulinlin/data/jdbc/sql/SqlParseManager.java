package com.yulinlin.data.jdbc.sql;


import com.yulinlin.data.core.parse.SimpParseManager;
import com.yulinlin.data.jdbc.sql.parse.ExpressionNodeParse;
import com.yulinlin.data.jdbc.sql.parse.base.*;
import com.yulinlin.data.jdbc.sql.parse.from.JoinParse;
import com.yulinlin.data.jdbc.sql.parse.from.StoreParse;
import com.yulinlin.data.jdbc.sql.parse.group.BucketParse;
import com.yulinlin.data.jdbc.sql.parse.statement.*;
import com.yulinlin.data.jdbc.sql.parse.order.OrderParse;
import com.yulinlin.data.jdbc.sql.parse.predicate.AndParse;
import com.yulinlin.data.jdbc.sql.parse.predicate.NotParse;
import com.yulinlin.data.jdbc.sql.parse.predicate.OrParse;
import com.yulinlin.data.jdbc.sql.parse.script.*;
import com.yulinlin.data.jdbc.sql.parse.select.AggregationsWrapperParse;
import com.yulinlin.data.jdbc.sql.parse.select.AsFieldListParse;
import com.yulinlin.data.jdbc.sql.parse.select.AsFieldParse;
import com.yulinlin.data.jdbc.sql.parse.select.MetricsWrapperParse;
import com.yulinlin.data.jdbc.sql.parse.wrapper.InsertFieldsParse;
import com.yulinlin.data.jdbc.sql.parse.wrapper.UpdateFieldsParse;

public class SqlParseManager extends SimpParseManager {

    @Override
    public Object parse(com.yulinlin.data.core.node.INode node,
                        com.yulinlin.data.core.parse.IParamsContext params,
                        com.yulinlin.data.core.request.QueryIndexHint indexHint) {
        if (indexHint == null) return parse(node, params);
        var target = indexHint.target(node);
        String clause = nameParse().useIndex(indexHint.indexes());
        if (clause.isBlank()) return parse(node, params);
        var context = new SqlParamsContext(params, this);
        context.indexHint(target, clause);
        Object result = parse(node, context);
        if (!context.indexHintApplied()) {
            throw new UnsupportedOperationException("当前解析路径不支持 useIndex 索引提示，提示未应用到目标表");
        }
        return result;
    }

    public com.yulinlin.data.jdbc.sql.parse.NameParse nameParse() {
        return (com.yulinlin.data.jdbc.sql.parse.NameParse) parseMap.get(com.yulinlin.data.core.node.AbstractMetaNode.class);
    }

    @Override
    public Object parse(com.yulinlin.data.core.node.INode node,
                        com.yulinlin.data.core.parse.IParamsContext params) {
        if (node == null) return null;
        // Wrap once per root parse; recursive calls reuse the same request-local state.
        if (!(params instanceof SqlParamsContext sql) || sql.parseManager() != this) {
            params = new SqlParamsContext(params, this);
        }
        return super.parse(node, params);
    }



    @Override
    protected void init() {


        this.register(new AsFieldListParse());

        this.register(new AsFieldParse());
        this.register(new MetricsWrapperParse());
        this.register(new AggregationsWrapperParse());
        this.register(new BucketParse());
        this.register(new com.yulinlin.data.jdbc.sql.parse.NameParse());
        this.register(new PageParse());





        this.register(new InsertFieldsParse());
        this.register(new UpdateFieldsParse());


        this.register(new EqParse());
        this.register(new NeParse());
        this.register(new GteParse());
        this.register(new GtParse());
        this.register(new LteParse());
        this.register(new LtParse());
        this.register(new LikeParse());
        this.register(new MatchParse());
        this.register(new LikeRightParse());
        this.register(new InParse());
        this.register(new BetweenParse());
        this.register(new ExpressionParse());
        this.register(new IsNullParse());
        this.register(new NotParse());
        this.register(new AndParse());
        this.register(new OrParse());

        this.register(new StoreParse());
        this.register(new OrderParse());
        this.register(new JoinParse());




        this.register(new NilParse());


        this.register(new AvgFieldParse());
        this.register(new MaxFieldParse());
        this.register(new MinFieldParse());
        this.register(new SumFieldParse());
        this.register(new CountFieldParse());
        this.register(new DistinctCountParse());


        this.register(new SqlInsertWrapperParse());
        this.register(new SqlUpdateWrapperParse());
        this.register(new SqlDeleteWrapperParse());

        this.register(new SqlCountWrapperParse());
        this.register(new ExpressionNodeParse());
        this.register(new SqlSelectWrapperParse());
        this.register(new SqlGroupWrapperParse());

        this.register(new SqlConditionWrapperParse());

    }



}
