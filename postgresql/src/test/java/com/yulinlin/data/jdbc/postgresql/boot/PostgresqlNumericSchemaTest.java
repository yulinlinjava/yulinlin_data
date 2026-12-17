package com.yulinlin.data.jdbc.postgresql.boot;

import com.yulinlin.data.cache.CacheCoreAutoConfiguration;
import com.yulinlin.data.common.CommonAutoConfiguration;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.core.YulinlinCoreAutoConfig;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.jdbc.DataJdbcApplication;
import com.yulinlin.data.jdbc.postgresql.PostgresqlAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import com.yulinlin.data.lang.util.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * PostgreSQL 自动建表的数值列：BigDecimal 建 NUMERIC(precision, scale)（默认 38,10），Money/Coin 建 BIGINT。
 * 范围查询和排序按数值进行；以前按文本建的老表照常可用，开启 alter-column-type 后迁移成数值列。
 */
@ResourceLock("SessionUtil.route")
class PostgresqlNumericSchemaTest {

    @JoinTable(value = "boot_num_items", autoSchema = true)
    public static class Item {
        @JoinMeta(primaryKey = true)
        private Long id;
        @JoinField(precision = 12, scale = 2)
        private BigDecimal amount;
        private BigDecimal rate;
        private Money price;

        public Item() { }
        Item(long id, String amount, String rate, double price) {
            this.id = id; this.amount = new BigDecimal(amount); this.rate = new BigDecimal(rate); this.price = new Money(price);
        }
        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
        public BigDecimal getRate() { return rate; }
        public void setRate(BigDecimal rate) { this.rate = rate; }
        public Money getPrice() { return price; }
        public void setPrice(Money price) { this.price = price; }
    }

    static final String URL = System.getProperty("pg.test.url");

    static String url() {
        return URL.contains("stringtype=") ? URL : URL + (URL.contains("?") ? "&" : "?") + "stringtype=unspecified";
    }

    static void prepare() {
        assumeTrue(URL != null && !URL.isBlank(), "Set pg.test.url for real PostgreSQL verification");
    }

    static Connection connect() throws Exception {
        return java.sql.DriverManager.getConnection(url(), System.getProperty("pg.test.user", "postgres"),
                System.getenv().getOrDefault("PG_TEST_PASSWORD", ""));
    }

    static Map<String, String> columnTypes() throws Exception {
        var types = new TreeMap<String, String>();
        try (var c = connect(); var rows = c.createStatement().executeQuery(
                "SELECT column_name, data_type, numeric_precision, numeric_scale FROM information_schema.columns"
                        + " WHERE table_schema = current_schema() AND table_name = 'boot_num_items'")) {
            while (rows.next()) {
                String type = rows.getString(2);
                if ("numeric".equals(type)) type += "(" + rows.getInt(3) + "," + rows.getInt(4) + ")";
                types.put(rows.getString(1), type);
            }
        }
        return types;
    }

    ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class,
                        YulinlinCoreAutoConfig.class, CacheCoreAutoConfiguration.class, CommonAutoConfiguration.class,
                        DataJdbcApplication.class, PostgresqlAutoConfiguration.class))
                .withPropertyValues("spring.datasource.url=" + url(),
                        "spring.datasource.username=" + System.getProperty("pg.test.user", "postgres"),
                        "spring.datasource.password=" + System.getenv().getOrDefault("PG_TEST_PASSWORD", ""),
                        "yulinlin.postgresql.schema-mode=create",
                        "yulinlin.postgresql.schema-packages=" + Item.class.getPackageName());
    }

    static List<Long> ids(List<Item> items) {
        return items.stream().map(Item::getId).toList();
    }

    static void sql(String... statements) throws Exception {
        try (var c = connect(); var s = c.createStatement()) {
            for (String statement : statements) s.execute(statement);
        }
    }

    @Test
    void newTablesUseNumericColumns() throws Exception {
        prepare();
        sql("DROP TABLE IF EXISTS boot_num_items");
        runner().run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            Map<String, String> types = columnTypes();
            assertEquals("numeric(12,2)", types.get("amount"));
            assertEquals("numeric(38,10)", types.get("rate"));
            assertEquals("bigint", types.get("price"));

            assertEquals(4, ModelInsertWrapper.newInstance(List.of(
                    new Item(1, "12.5", "0.0000000123", 0.29),
                    new Item(2, "0.10", "1", 1.99),
                    new Item(3, "99999.99", "2", 100),
                    new Item(4, "7", "3", 0.01))).execute());

            Item first = ModelSelectWrapper.newInstance(Item.class).eq("id", 1L).selectOne();
            assertEquals(new BigDecimal("12.50"), first.getAmount(), "scale=2 按两位小数保存和返回");
            assertEquals(0, new BigDecimal("0.0000000123").compareTo(first.getRate()));
            assertEquals(0.29, first.getPrice().getValue(), 1e-9);

            assertEquals(List.of(2L, 4L, 1L, 3L), ids(ModelSelectWrapper.newInstance(Item.class).orderByAsc("amount").selectList()));
            assertEquals(List.of(4L, 1L, 2L, 3L), ids(ModelSelectWrapper.newInstance(Item.class).orderByAsc("price").selectList()));
            assertEquals(List.of(2L, 3L), ids(ModelSelectWrapper.newInstance(Item.class)
                    .gte("price", new Money(1.99)).orderByAsc("id").selectList()));
        });
    }

    @Test
    void legacyTextColumnsStayUsable() throws Exception {
        prepare();
        sql("DROP TABLE IF EXISTS boot_num_items",
                "CREATE TABLE boot_num_items (id BIGINT NOT NULL PRIMARY KEY, amount VARCHAR(255), rate VARCHAR(255), price TEXT)",
                "INSERT INTO boot_num_items VALUES (1, '12.50', '0.5', '1234'), (2, '7', '1', '29')");
        runner().run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            Item old = ModelSelectWrapper.newInstance(Item.class).eq("id", 1L).selectOne();
            assertEquals(0, new BigDecimal("12.50").compareTo(old.getAmount()));
            assertEquals(12.34, old.getPrice().getValue(), 1e-9);
            assertEquals(1, ModelInsertWrapper.newInstance(new Item(3, "3.30", "1", 0.29)).execute());
        });
        runner().withPropertyValues("yulinlin.postgresql.alter-column-type=true").run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            Map<String, String> types = columnTypes();
            assertEquals("numeric(12,2)", types.get("amount"));
            assertEquals("bigint", types.get("price"));
            assertEquals(List.of(3L, 2L, 1L), ids(ModelSelectWrapper.newInstance(Item.class).orderByAsc("amount").selectList()));
            Item migrated = ModelSelectWrapper.newInstance(Item.class).eq("id", 1L).selectOne();
            assertEquals(new BigDecimal("12.50"), migrated.getAmount());
            assertEquals(12.34, migrated.getPrice().getValue(), 1e-9);
        });
    }
}
