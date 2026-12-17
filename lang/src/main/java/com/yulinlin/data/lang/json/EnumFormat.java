package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.core.TokenStreamContext;
import tools.jackson.databind.*;
import com.yulinlin.data.lang.enums.IEnum;
import com.yulinlin.data.lang.util.Coin;

import java.io.IOException;
import java.lang.reflect.Constructor;


public class EnumFormat {

    public static Class<Enum> getType()  {
        return Enum.class;
    }

    public static ValueSerializer<Enum> serialize()  {
        return new ValueSerializer<Enum>(){
            @Override
            public void serialize(Enum dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writePOJO(dateTime.name());
            }
        };
    }

    public static ValueDeserializer<Enum> deserialize()  {
        return new ValueDeserializer<Enum>(){
            @Override
            public Enum deserialize(JsonParser jsonParser, DeserializationContext ctxt) {
                String text = jsonParser.getString();
                JavaType contentType = ctxt.getContextualType();
                if(contentType != null){
                    Class<?> targetType = contentType.getRawClass();
                    IEnum[] enums = (IEnum[]) targetType.getEnumConstants();
                    for (IEnum iEnum : enums) {
                        if(text.equals(iEnum.getValue().toString())){
                            return (Enum)iEnum;
                        }
                    }

                }else {

                }

                return null;
            }
        };
    }
}
