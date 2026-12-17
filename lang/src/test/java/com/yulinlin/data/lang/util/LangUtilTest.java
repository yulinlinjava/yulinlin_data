package com.yulinlin.data.lang.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 金额、日期、ID 生成和分段锁这些被 ORM 与缓存直接依赖的基础类型。 */
class LangUtilTest {

    @Test void moneyIsStoredAsCentsAndCoinAsTenths() {
        assertEquals(1234L, Money.of(12.34).encode());
        assertEquals(55L, Coin.of(5.5).encode());
        var money = new Money();
        money.decode(1234L);
        assertEquals(12.34, money.getValue());
        var coin = new Coin();
        coin.decode("55");
        assertEquals(5.5, coin.getValue());
        assertEquals(-12.34, Money.of(12.34).reverse().getValue());
        assertEquals(24.68, Money.of(12.34).apply(v -> v * 2).getValue());
    }

    @Test void moneyEncodingDoesNotLoseACentToFloatingPointTruncation() {
        // 0.29 * 100 = 28.999999999999996，截断会存成 28 分
        for (double value : new double[]{0.29, 0.57, 1.15, 4.35, 19.99, 1234.56}) {
            var money = new Money();
            money.decode(Money.of(value).encode());
            assertEquals(value, money.getValue(), "金额 " + value + " 写入后读回");
        }
        assertEquals(123L, Money.of(1.239).encode(), "超出两位的部分仍按截断处理");
        assertEquals(-29L, Money.of(-0.29).encode());
        assertEquals(3L, Coin.of(0.3).encode());
    }

    @Test void dateTimeParsesEverySupportedFormat() {
        assertEquals("2026-12-17 08:30:15", DateTime.parse("2026-12-17 08:30:15").toString());
        assertEquals("2026-12-17 08:30:15", DateTime.parse("20261217083015").toString());
        assertEquals("2026-12-17 00:00:00", DateTime.parse("2026-12-17").toString());
        assertEquals("2026-12-17 00:00:00", DateTime.parse("20261217").toString());
        assertEquals("2026-12-01 00:00:00", DateTime.parse("2026-12").toString());
        assertEquals("2026-01-01 00:00:00", DateTime.parse("2026").toString());
        var time = DateTime.date(LocalDateTime.of(2026, 12, 17, 8, 30, 15));
        assertEquals(time.toString(), DateTime.parse(String.valueOf(time.getTime())).toString());
        assertEquals(time.toString(), DateTime.parse(String.valueOf(time.getTime() / 1000)).toString());
        assertThrows(RuntimeException.class, () -> DateTime.parse("17/12/2026 8:30"));
    }

    @Test void dateTimeBoundariesAndComparison() {
        var time = DateTime.date(LocalDateTime.of(2026, 12, 17, 8, 30, 15));
        assertEquals("2026-12-17 00:00:00", time.beginOfDay().toString());
        assertEquals(LocalDateTime.of(2026, 12, 17, 23, 59, 59, 999_999_999), time.endOfDay().toLocalDateTime());
        assertEquals("2026-12-01 00:00:00", time.beginOfMonth().toString("yyyy-MM-dd HH:mm:ss"));
        assertEquals(31, time.endOfMonth().getDayOfMonth());
        assertTrue(time.before(time.plusSeconds(1)));
        assertTrue(time.after(time.plusDays(-1)));
        assertEquals("2026-12-17 08:30:15", time.toString(), "运算返回新对象，不修改原值");
        assertTrue(DateTime.isDate("2026-12-17 08:30:15"));
        assertTrue(DateTime.isDate("1797505334"));
        assertFalse(DateTime.isDate("hello"));
    }

    @Test void snowflakeIdsAreUniqueIncreasingAndDecodable() {
        var snowflake = new Snowflake(3, 2);
        var seen = new HashSet<Long>();
        long previous = 0;
        for (int i = 0; i < 20_000; i++) {
            long id = snowflake.nextId();
            assertTrue(id > previous, "ID 单调递增");
            assertTrue(seen.add(id));
            previous = id;
        }
        assertEquals(3, snowflake.getWorkerId(previous));
        assertEquals(2, snowflake.getDataCenterId(previous));
        assertTrue(Math.abs(System.currentTimeMillis() - snowflake.getGenerateDateTime(previous)) < TimeUnit.MINUTES.toMillis(1));
    }

    @Test void segmentLockMapsEqualKeysToTheSameLock() {
        var locks = new SegmentLock(8);
        assertSame(locks.getLock("order:1"), locks.getLock(new String("order:1")));
        assertThrows(IllegalArgumentException.class, () -> new SegmentLock(0));
    }
}
