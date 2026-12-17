package com.yulinlin.data.lang.json;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.cfg.MapperBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Objects;


public class JsonUtil {

    private static volatile ObjectMapper mapper;

    static {
        mapper = configure(JsonMapper.builderWithJackson2Defaults()).build();



    }

    /**
     * 在 Jackson 3 的 Builder 上应用框架默认配置：沿用 Jackson 2 的行为、忽略未知字段、
     * 日期格式 yyyy-MM-dd HH:mm:ss，并注册框架的日期、金额与计数类型编解码模块。
     * 业务自建 mapper 时可调用此方法注册同样的配置。
     */
    public static <M extends ObjectMapper, B extends MapperBuilder<M, B>> B configure(B builder) {
        return builder
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .defaultDateFormat(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss"))
                .addModule(new YulinlinSimpModule());
    }

    /**
     * 把已有 mapper 的模块与常用配置复制到另一种格式的 Builder（例如 Smile），
     * 替代 Jackson 2 的 {@code ObjectMapper.copyWith(JsonFactory)}。
     */
    public static <M extends ObjectMapper, B extends MapperBuilder<M, B>> B copySettings(ObjectMapper from, B to) {
        to.addModules(from.registeredModules());
        for (MapperFeature f : MapperFeature.values()) to.configure(f, from.isEnabled(f));
        for (SerializationFeature f : SerializationFeature.values()) to.configure(f, from.isEnabled(f));
        for (DeserializationFeature f : DeserializationFeature.values()) to.configure(f, from.isEnabled(f));
        for (DateTimeFeature f : DateTimeFeature.values()) to.configure(f, from.isEnabled(f));
        for (EnumFeature f : EnumFeature.values()) to.configure(f, from.isEnabled(f));
        SerializationConfig config = from.serializationConfig();
        if (config.getPropertyNamingStrategy() != null) to.propertyNamingStrategy(config.getPropertyNamingStrategy());
        to.defaultDateFormat(config.getDateFormat());
        to.defaultTimeZone(config.getTimeZone());
        to.defaultLocale(config.getLocale());
        JsonInclude.Value inclusion = config.getDefaultPropertyInclusion();
        to.changeDefaultPropertyInclusion(ignored -> inclusion);
        return to;
    }

    public static void setMapper(ObjectMapper mapper) {
        JsonUtil.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    public static ObjectMapper getMapper(){
        return mapper;
    }


    public static <E> E clone(E data){
        String s = toJson(data);
        Object val;
        if(data instanceof Collection){
            Collection coll = (Collection)data;
            if(coll.size() > 0){
                Object next = coll.iterator().next();
                val =  parseJson(s,data.getClass(),next.getClass());
            }else {
                val =  parseJson(s,data.getClass());
            }

        }else {
            val =  parseJson(s,data.getClass());
        }

        return (E)val;
    }
    public static String toJson(Object obj)  {

        try {
            return getMapper().writeValueAsString(obj);
        } catch (JacksonException e) {
            throw new UncheckedIOException("JSON 序列化失败：" + (obj == null ? "null" : obj.getClass().getName()), new java.io.IOException(e.getMessage(), e));
        }

    }

    public static <T> T parseJson(String json,TypeReference<T> typeReference) {
        try {
            return getMapper().readValue(json, typeReference);
        } catch (JacksonException e) {
            throw new UncheckedIOException("JSON 解析失败：" + typeReference.getType(), new java.io.IOException(e.getMessage(), e));
        }
    }
    public static <T> T to(Object from,Class<T> cla,Class<?>... clazz) {
        return parseJson(toJson(from),cla,clazz);
    }

    public static <T> T parseJson(String json,Class<T> cla,Class<?>... clazz) {

        try {
            ObjectMapper mapper = getMapper();
            if(clazz.length == 0){
                return mapper.readValue(json,cla);
            }else{
                JavaType javaType =  mapper.getTypeFactory()
                        .constructParametricType(cla, clazz);
                return mapper.readValue(json,javaType);
            }


        } catch (Exception e) {
          throw  new RuntimeException(e);
        }
    }


    private static <T> T parseParameterizedType(String json,ParameterizedType parameterizedType) {
        try {
            ObjectMapper objectMapper =getMapper();
            JavaType javaType=objectMapper.getTypeFactory().constructType(parameterizedType);
            return  objectMapper.readValue(json, javaType);
        }catch (Exception e){
            throw  new RuntimeException(e);
        }
    }

    public static <T> T parseByField(String json,Field f) {
        Type clazz =  f.getGenericType();
        if(clazz instanceof ParameterizedType){
            ParameterizedType type = (ParameterizedType)  clazz;
            return  parseParameterizedType(json,type);
        }else {
            Class c =  f.getType();

            return (T)parseJson(json,c);
        }

    }







}

