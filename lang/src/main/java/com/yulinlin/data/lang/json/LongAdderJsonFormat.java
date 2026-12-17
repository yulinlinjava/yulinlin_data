package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;

import java.io.IOException;
import java.util.concurrent.atomic.LongAdder;


public class LongAdderJsonFormat {

    public static Class<LongAdder> getType()  {
        return LongAdder.class;
    }

    public static ValueSerializer<LongAdder> serialize()  {
        return new ValueSerializer<LongAdder>(){
            @Override
            public void serialize(LongAdder dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writeNumber(dateTime.longValue());
            }
        };
    }

    public static ValueDeserializer<LongAdder> deserialize()  {
        return new ValueDeserializer<LongAdder>(){
            @Override
            public LongAdder deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) {
                Long text = jsonParser.getLongValue();
                LongAdder longAdder = new LongAdder();
                longAdder.add(text);
                return longAdder;
            }
        };
    }
}
