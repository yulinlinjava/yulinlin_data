package com.yulinlin.data.lang.util;

import java.util.function.Function;

public class Money extends Currency<Double> {

    public Money() {
    }

    public Money(Double value) {
        super(value);
    }

    @Override
    public int decimal() {
        return 2;
    }

    @Override
    public Money apply(Function<Double, Double> func) {
        return Money.of(     func.apply(getValue()));
    }

    @Override
    public Long encode() {
        // 按十进制字面值截断到 decimal() 位：直接乘 double 会把 0.29 变成 28.999…，截断后少 1 分
        return java.math.BigDecimal.valueOf(getValue()).movePointRight(decimal())
                .setScale(0, java.math.RoundingMode.DOWN).longValueExact();
    }

    @Override
    public void decode(Object str) {
      Double val =   Double.parseDouble(str.toString())/ decimalSize() ;
      setValue(val);
    }


    public Money reverse(){
        double v = -getValue();
        return Money.of(v);
    }

    @Override
    public int intValue() {
        return getValue().intValue();
    }

    @Override
    public long longValue() {
        return getValue().longValue();
    }

    @Override
    public float floatValue() {
        return getValue().floatValue();
    }

    @Override
    public double doubleValue() {
        return getValue().doubleValue();
    }

    public static Money of(double d){
        return new Money(d);
    }
}
