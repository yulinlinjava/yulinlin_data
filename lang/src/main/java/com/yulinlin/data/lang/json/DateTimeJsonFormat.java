package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import com.yulinlin.data.lang.util.DateTime;

import java.io.IOException;


public class DateTimeJsonFormat  {

    public static Class<DateTime> getType()  {
        return DateTime.class;
    }

    public static ValueSerializer<DateTime> serialize()  {
        return new ValueSerializer<DateTime>(){
            @Override
            public void serialize(DateTime dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writeString(dateTime.toString());
            }
        };
    }

    public static ValueDeserializer<DateTime> deserialize()  {
        return new ValueDeserializer<DateTime>(){
            @Override
            public DateTime deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) {
                String text = jsonParser.getString();
                return DateTime.parse(text);
            }
        };
    }
}
