package com.yulinlin.data.lang.json;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import com.yulinlin.data.lang.enums.IEnum;
import com.yulinlin.data.lang.util.DateTime;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Date;


public class EnumSerializer extends ValueSerializer<Object> {


    @Override
    public void serialize(Object o, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {

        if(o instanceof IEnum){
            IEnum e = (IEnum)o ;
            jsonGenerator.writeString(e.getLabel());
        }

    }
}
