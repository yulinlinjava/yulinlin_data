package com.yulinlin.data.lang.json;

import com.yulinlin.data.lang.util.Coin;
import com.yulinlin.data.lang.util.DateTime;
import com.yulinlin.data.lang.util.Money;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

import static org.junit.jupiter.api.Assertions.*;

/** JsonUtil 默认 mapper 的对外 JSON 格式：金额、计数为数字，日期为 yyyy-MM-dd HH:mm:ss，未知字段忽略。 */
class JsonUtilTest {

    public static class Order {
        public Long id;
        public Money amount;
        public Coin coin;
        public DateTime created;
        public Date legacy;
        public List<String> tags;
    }

    public static class Pair {
        public String name;
        public int count;
    }

    static Order order() {
        var o = new Order();
        o.id = 9007199254740993L;
        o.amount = Money.of(12.34);
        o.coin = Coin.of(5.5);
        o.created = DateTime.date(LocalDateTime.of(2026, 12, 17, 8, 30, 15));
        o.legacy = o.created.toDate();
        o.tags = List.of("a", "b");
        return o;
    }

    @Test void moneyCoinAndDatesUseTheFrameworkFormat() {
        String json = JsonUtil.toJson(order());
        assertTrue(json.contains("\"amount\":12.34"), json);
        assertTrue(json.contains("\"coin\":5.5"), json);
        assertTrue(json.contains("\"created\":\"2026-12-17 08:30:15\""), json);
        assertTrue(json.contains("\"legacy\":\"2026-12-17 08:30:15\""), "java.util.Date 沿用 3.x 的日期格式: " + json);
        assertTrue(json.contains("\"id\":9007199254740993"), json);
    }

    @Test void writtenJsonReadsBackToEqualValues() {
        Order back = JsonUtil.parseJson(JsonUtil.toJson(order()), Order.class);
        assertEquals(12.34, back.amount.getValue());
        assertEquals(5.5, back.coin.getValue());
        assertEquals("2026-12-17 08:30:15", back.created.toString());
        assertEquals(order().legacy, back.legacy);
        assertEquals(List.of("a", "b"), back.tags);
    }

    @Test void moneyAndCoinAlsoAcceptNumericStrings() {
        Order back = JsonUtil.parseJson("{\"amount\":\"7.5\",\"coin\":\"2\"}", Order.class);
        assertEquals(7.5, back.amount.getValue());
        assertEquals(2.0, back.coin.getValue());
    }

    @Test void unknownPropertiesAreIgnored() {
        Pair pair = JsonUtil.parseJson("{\"name\":\"x\",\"count\":3,\"extra\":{\"nested\":true}}", Pair.class);
        assertEquals("x", pair.name);
        assertEquals(3, pair.count);
    }

    @Test void genericCollectionsKeepTheirElementType() {
        List<Pair> list = JsonUtil.parseJson("[{\"name\":\"a\",\"count\":1},{\"name\":\"b\",\"count\":2}]", List.class, Pair.class);
        assertInstanceOf(Pair.class, list.getFirst());
        assertEquals(2, list.get(1).count);
        Map<String, List<Integer>> map = JsonUtil.parseJson("{\"k\":[1,2]}", new TypeReference<>() { });
        assertEquals(List.of(1, 2), map.get("k"));
    }

    @Test void cloneCopiesCollectionsWithElementTypes() {
        var pair = new Pair(); pair.name = "a"; pair.count = 1;
        List<Pair> copy = JsonUtil.clone(new ArrayList<>(List.of(pair)));
        assertNotSame(pair, copy.getFirst());
        assertEquals("a", copy.getFirst().name);
        assertTrue(JsonUtil.clone(new ArrayList<>()).isEmpty());
    }

    @Test void adderTypesAreWrittenAsNumbers() {
        var mapper = JsonUtil.configure(JsonMapper.builder())
                .addModule(new tools.jackson.databind.module.SimpleModule()
                        .addSerializer(DoubleAdderJsonFormat.getType(), DoubleAdderJsonFormat.serialize())
                        .addSerializer(LongAdderJsonFormat.getType(), LongAdderJsonFormat.serialize()))
                .build();
        var longAdder = new LongAdder(); longAdder.add(3);
        var doubleAdder = new DoubleAdder(); doubleAdder.add(1.5);
        var values = new LinkedHashMap<String, Object>();
        values.put("l", longAdder);
        values.put("d", doubleAdder);
        assertEquals("{\"l\":3,\"d\":1.5}", mapper.writeValueAsString(values));
    }

    @Test void configureAppliesFrameworkDefaultsToABusinessBuilder() {
        ObjectMapper mapper = JsonUtil.configure(JsonMapper.builder()).build();
        assertFalse(mapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
        assertTrue(mapper.writeValueAsString(Map.of("m", Money.of(1.25))).contains("1.25"));
        assertTrue(mapper.writeValueAsString(Map.of("d", order().legacy)).contains("2026-12-17 08:30:15"));
    }

    @Test void copySettingsCarriesModulesAndFeatures() {
        ObjectMapper source = JsonUtil.configure(JsonMapper.builder())
                .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY).build();
        ObjectMapper copy = JsonUtil.copySettings(source, JsonMapper.builder()
                .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)).build();
        assertTrue(copy.isEnabled(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY));
        assertFalse(copy.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES));
        assertEquals(source.writeValueAsString(order()), copy.writeValueAsString(order()));
    }

    @Test void setMapperSwitchesTheSharedMapperAndRejectsNull() {
        ObjectMapper original = JsonUtil.getMapper();
        try {
            ObjectMapper custom = JsonMapper.builder().build();
            JsonUtil.setMapper(custom);
            assertSame(custom, JsonUtil.getMapper());
            assertThrows(NullPointerException.class, () -> JsonUtil.setMapper(null));
        } finally {
            JsonUtil.setMapper(original);
        }
    }

    @Test void failuresAreReportedAsUncheckedExceptions() {
        assertThrows(UncheckedIOException.class, () -> JsonUtil.parseJson("{bad", new TypeReference<Map<String, Object>>() { }));
        assertThrows(RuntimeException.class, () -> JsonUtil.parseJson("{bad", Pair.class));
        var self = new ArrayList<Object>();
        self.add(self);
        assertThrows(RuntimeException.class, () -> JsonUtil.toJson(self));
    }
}
