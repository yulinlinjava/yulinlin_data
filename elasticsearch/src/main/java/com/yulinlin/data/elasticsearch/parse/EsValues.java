package com.yulinlin.data.elasticsearch.parse;

import com.yulinlin.data.core.parse.IParamsContext;
import com.yulinlin.data.lang.util.CodeObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 写入文档和查询条件前，按框架编码器把值转成 ES 能直接序列化、且与读取解码一致的形式。
 * ES 客户端自带的 Jackson 2 不认识 LocalDateTime 等类型，原样传入会在写入时抛异常，
 * 或者条件值格式（如 LocalDateTime.toString 的 'T'）与文档里存的不一致而查不到。
 * 普通数字和布尔原样保留，保证 inc/dec 脚本和数值聚合不受影响；金额等 CodeObject 走编码器。
 */
public final class EsValues {
    private EsValues() { }

    public static Object encode(IParamsContext params, Object value) {
        if (value == null || value instanceof String || value instanceof Boolean || value instanceof Map) return value;
        if (value instanceof Number && !(value instanceof CodeObject)) return value;
        if (value instanceof Collection<?> collection) {
            List<Object> encoded = new ArrayList<>(collection.size());
            for (Object item : collection) encoded.add(encode(params, item));
            return encoded;
        }
        return params.encode(value);
    }
}
