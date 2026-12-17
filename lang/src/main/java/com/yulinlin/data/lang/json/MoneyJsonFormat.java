package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import com.yulinlin.data.lang.util.DateTime;
import com.yulinlin.data.lang.util.Money;

import java.io.IOException;


public class MoneyJsonFormat {

    public static Class<Money> getType()  {
        return Money.class;
    }

    public static ValueSerializer<Money> serialize()  {
        return new ValueSerializer<Money>(){
            @Override
            public void serialize(Money dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writeNumber(dateTime.getValue());
            }
        };
    }

    public static ValueDeserializer<Money> deserialize()  {
        return new ValueDeserializer<Money>(){
            @Override
            public Money deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) {
                double doubleValue;
                try {
                    doubleValue = jsonParser.getDoubleValue();
                }catch (Exception e){
                    doubleValue =  Double.parseDouble(     jsonParser.getString());

                }

                return Money.of(doubleValue);
            }
        };
    }
}
