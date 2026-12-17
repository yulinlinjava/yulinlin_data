package com.yulinlin.data.lang.json;


import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import com.yulinlin.data.lang.util.Coin;
import com.yulinlin.data.lang.util.Money;

import java.io.IOException;


public class CoinJsonFormat {

    public static Class<Coin> getType()  {
        return Coin.class;
    }

    public static ValueSerializer<Coin> serialize()  {
        return new ValueSerializer<Coin>(){
            @Override
            public void serialize(Coin dateTime, JsonGenerator jsonGenerator, SerializationContext serializerProvider) {
                jsonGenerator.writeNumber(dateTime.getValue());
            }
        };
    }

    public static ValueDeserializer<Coin> deserialize()  {
        return new ValueDeserializer<Coin>(){
            @Override
            public Coin deserialize(JsonParser jsonParser, DeserializationContext deserializationContext) {
                double doubleValue;
                try {
                    doubleValue = jsonParser.getDoubleValue();
                }catch (Exception e){
                    doubleValue =  Double.parseDouble(     jsonParser.getString());

                }


                return Coin.of(doubleValue);
            }
        };
    }
}
