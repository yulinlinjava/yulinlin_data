package com.yulinlin.data.jdbc.schema;

import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.TextTypeEnum;

import java.lang.reflect.Field;
import java.math.BigDecimal;

/** BigDecimal 字段建成定点数列时的精度；@JoinField(precision, scale) 未指定时用默认值。 */
public final class DecimalColumnResolver {
    public static final int DEFAULT_PRECISION = 38;
    public static final int DEFAULT_SCALE = 10;
    public static final int MAX_PRECISION = 65;
    public static final int MAX_SCALE = 30;

    public record Definition(int precision, int scale) { }

    private DecimalColumnResolver() { }

    public static Definition resolve(Field field, JoinField mapping) {
        int precision = mapping == null ? 0 : mapping.precision();
        int scale = mapping == null ? -1 : mapping.scale();
        boolean configured = precision != 0 || scale != -1;
        if (!configured) return new Definition(DEFAULT_PRECISION, DEFAULT_SCALE);
        if (field.getType() != BigDecimal.class) {
            throw invalid(field, "precision/scale 只适用于 BigDecimal 字段；请移除该配置");
        }
        if (mapping.textType() != TextTypeEnum.auto || mapping.textLength() > 0) {
            throw invalid(field, "precision/scale 与 textType/textLength 不能同时使用；按文本存储时请移除 precision/scale");
        }
        if (precision == 0) precision = DEFAULT_PRECISION;
        if (scale == -1) scale = Math.min(DEFAULT_SCALE, precision);
        if (precision < 1 || precision > MAX_PRECISION) {
            throw invalid(field, "precision 必须在 1~" + MAX_PRECISION + " 之间");
        }
        if (scale < 0 || scale > MAX_SCALE || scale > precision) {
            throw invalid(field, "scale 必须在 0~" + MAX_SCALE + " 之间且不大于 precision");
        }
        return new Definition(precision, scale);
    }

    private static IllegalArgumentException invalid(Field field, String message) {
        return new IllegalArgumentException("定点数列注解配置错误，字段：" + field.getDeclaringClass().getName()
                + "." + field.getName() + ": " + message);
    }
}
