package com.yulinlin.data.elasticsearch.parse;

import com.yulinlin.data.core.parse.SimpParseManager;
import com.yulinlin.data.core.session.HighlightProperties;
import com.yulinlin.data.elasticsearch.parse.base.*;
import com.yulinlin.data.elasticsearch.parse.from.StoreParse;
import com.yulinlin.data.elasticsearch.parse.group.BucketParse;
import com.yulinlin.data.elasticsearch.parse.group.DateParse;
import com.yulinlin.data.elasticsearch.parse.predicate.AndParse;
import com.yulinlin.data.elasticsearch.parse.predicate.OrParse;
import com.yulinlin.data.elasticsearch.parse.script.*;
import com.yulinlin.data.elasticsearch.parse.wrapper.*;

public class ElasticSearchParseManager extends SimpParseManager  {

    public ElasticSearchParseManager() {
        this(new HighlightProperties());
    }

    public ElasticSearchParseManager(HighlightProperties highlight) {
        // SimpParseManager invokes init() first; replace the default select parser with configured options.
        register(new EsSelectWrapperParse(java.util.Objects.requireNonNull(highlight, "highlight")));
    }

    protected void init(){

        this.register(new EsInsertFieldsParse());
        this.register(new EsUpdateFieldsParse());


        this.register(new EsConditionWrapperParse());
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

        this.register(new IsNullParse());
        this.register(new NotParse());
        this.register(new AndParse());
        this.register(new OrParse());


        this.register(new StoreParse());



        this.register(new AvgFieldParse());
        this.register(new MinFieldParse());
        this.register(new MaxFieldParse());
        this.register(new SumFieldParse());
        this.register(new CountFieldParse());
        this.register(new DistinctCountParse());

        this.register(new BucketParse());
        this.register(new DateParse());


        this.register(new NilParse());

        this.register(new EsGroupWrapperParse());
        this.register(new EsDeleteWrapperParse());
        this.register(new EsInsertWrapperParse());

        this.register(new EsSelectWrapperParse());
        this.register(new EsCountWrapperParse());

        this.register(new EsUpdateWrapperParse());

        // 原生查询命令：CommandNode 的 JSON（search / aggregate / count）
        this.register(new EsCommandParse());

    }

}
