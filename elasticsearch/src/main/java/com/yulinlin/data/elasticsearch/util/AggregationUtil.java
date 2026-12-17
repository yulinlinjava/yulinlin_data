package com.yulinlin.data.elasticsearch.util;

import com.yulinlin.data.core.alias.AliasContent;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.DateHistogramBucket;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsAggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import com.yulinlin.data.core.coder.ICoderManager;
import com.yulinlin.data.core.coder.IDataBuffer;
import jakarta.json.JsonArray;

import java.util.*;
import java.util.stream.Collectors;

public class AggregationUtil {


    public static List<IDataBuffer> toBufferList(Map<String,Aggregate> aggregationMap,     IDataBuffer decoderBuffer  ) {
        List<IDataBuffer> buffers = new ArrayList<>();

        toBufferList(aggregationMap,decoderBuffer,buffers);
        return buffers;
    }



    private static void toBufferList(Map<String,Aggregate> aggregationMap,
                                     IDataBuffer buffer

            ,List<IDataBuffer> buffers) {



        boolean ok = true;

        for (Map.Entry<String, Aggregate> entry : aggregationMap.entrySet()) {
            String key  = entry.getKey();
            Aggregate aggregate = entry.getValue();

            Object val = null;

            if(aggregate.isSterms()){

                StringTermsAggregate termsAggregate = aggregate.sterms();
                for (StringTermsBucket bucket : termsAggregate.buckets().array()) {
                    val = bucket.key();
                    IDataBuffer copy = buffer.copy();

                    copy.put(key,val);

                    toBufferList( bucket.aggregations(),copy,buffers);
                    ok= false;
                }
            }else if(aggregate.isDateHistogram()){
                for (DateHistogramBucket bucket : aggregate.dateHistogram().buckets().array()) {
                    val = bucket.keyAsString();
                    IDataBuffer copy = buffer.copy();

                    copy.put(key,val);

                    toBufferList( bucket.aggregations(),copy,buffers);
                    ok= false;
                }
            }else {
                if(aggregate.isAvg()){
                    val= aggregate.avg().value();
                }else if(aggregate.isValueCount()){
                    val= aggregate.valueCount().value();

                }else if(aggregate.isCardinality()) {
                    val = aggregate.cardinality().value();


                }
                else if(aggregate.isSum()){
                    val= aggregate.sum().value();
                }else if(aggregate.isMin()){
                    val = aggregate.min().value();
                }else if(aggregate.isMax()){
                    val= aggregate.max().value();

                }
                buffer.put(key,val);
            }


        }

        if(ok){
            buffers.add(buffer);
        }


    }
    public static List<IDataBuffer> toBufferList(List<Hit> hits, ICoderManager coderManager ) {

        return toBufferList(hits, coderManager, "...");
    }

    public static List<IDataBuffer> toBufferList(List<Hit> hits, ICoderManager coderManager,
                                                  String fragmentDelimiter) {
        return toBufferList(hits, coderManager, fragmentDelimiter, null);
    }

    /**
     * fields/highlight 按列名返回（如 joined_at），实体按属性名解码（joinedAt）：用实体的 AliasContent 把列名换回属性名，
     * 否则下划线映射或 @JoinField(name=...) 的字段读回来都是 null。
     */
    public static List<IDataBuffer> toBufferList(List<Hit> hits, ICoderManager coderManager,
                                                  String fragmentDelimiter, AliasContent aliases) {

        return   hits.stream().map(row -> {
            return toBuffer(row, coderManager, fragmentDelimiter, aliases);
        }).collect(Collectors.toList());

    }
    private static IDataBuffer toBuffer(Hit hit, ICoderManager coderManager, String fragmentDelimiter,
                                        AliasContent aliases){
        IDataBuffer buffer =coderManager.createDecoderBuffer();
        Collection<Map.Entry<String, JsonData>> entries = hit.fields().entrySet();
        for (Map.Entry<String, JsonData>  entry : entries) {
            JsonArray jsonValues = entry.getValue().toJson().asJsonArray();
            String val = scalarText(jsonValues.get(0));
            String key  = aliases == null ? entry.getKey() : aliases.toKey(entry.getKey());
            buffer.put(key,val);
        }
        Set<Map.Entry<String, List<String>>>  set = hit.highlight().entrySet();
        for (Map.Entry<String, List<String>> entry : set) {
            String key = aliases == null ? entry.getKey() : aliases.toKey(entry.getKey());
            buffer.put(key, String.join(fragmentDelimiter, entry.getValue()));
        }

        buffer.put(    "_id",hit.id());
        buffer.put(     "_index",hit.index());
        buffer.put(    "_score",hit.score());
        return buffer;
    }

    /** fields 返回的是 JSON 值：字符串要取内容本身，JsonString.toString() 会带上引号（"amy" 而不是 amy）。 */
    static String scalarText(jakarta.json.JsonValue value) {
        if (value == null || value.getValueType() == jakarta.json.JsonValue.ValueType.NULL) return null;
        if (value instanceof jakarta.json.JsonString text) return text.getString();
        return value.toString();
    }
}
