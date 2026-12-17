package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;

import java.io.IOException;
import java.util.concurrent.atomic.DoubleAdder;


public class DoubleAdderJsonFormat {

    public static Class<DoubleAdder> getType()  {
        return DoubleAdder.class;
    }

    public static ValueSerializer<DoubleAdder> serialize()  {
        return new ValueSerializer<DoubleAdder>(){
            @Override
            public void serialize(DoubleAdder dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writeNumber(dateTime.doubleValue());
            }
        };
    }

    public static ValueDeserializer<DoubleAdder> deserialize()  {
        return new ValueDeserializer<DoubleAdder>(){
            @Override
            public DoubleAdder deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) {
                double text = jsonParser.getDoubleValue();
                DoubleAdder adder = new DoubleAdder();
                adder.add(text);
                return adder;
            }
        };
    }
}
