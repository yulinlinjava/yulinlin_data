package com.yulinlin.data.jdbc.mysql.boot;

import com.yulinlin.data.cache.CacheCoreAutoConfiguration;
import com.yulinlin.data.common.CommonAutoConfiguration;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.core.YulinlinCoreAutoConfig;
import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinTransaction;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.jdbc.DataJdbcApplication;
import com.yulinlin.data.jdbc.mysql.MysqlParseAutoConfig;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import com.yulinlin.data.lang.util.Money;
import com.yulinlin.data.lang.util.Page;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * MySQL 真实库上的 Spring Boot 4 端到端回归：自动配置装配、按实体建表、类型往返、分页排序、
 * 条件更新删除，以及 @JoinTransaction 切面的提交和回滚。
 * 运行：-Dmysql.test.url=jdbc:mysql://127.0.0.1:3306/yltest -Dmysql.test.user=... 加环境变量 MYSQL_TEST_PASSWORD。
 */
@ResourceLock("SessionUtil.route")
class MysqlBootIntegrationTest {

    @JoinTable(value = "boot_it_orders", autoSchema = true)
    public static class Order {
        @JoinMeta(primaryKey = true)
        private Long id;
        private String name;
        private Integer qty;
        @JoinField(precision = 12, scale = 2)
        private BigDecimal amount;
        private BigDecimal rate;
        private Money price;
        private Boolean enabled;
        private LocalDateTime createdAt;

        public Order() { }
        Order(long id, String name, int qty, String amount, double price, boolean enabled, LocalDateTime createdAt) {
            this.id = id; this.name = name; this.qty = qty; this.amount = new BigDecimal(amount);
            this.rate = new BigDecimal("0.0000000123");
            this.price = new Money(price); this.enabled = enabled; this.createdAt = createdAt;
        }
        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getQty() { return qty; }
        public void setQty(Integer qty) { this.qty = qty; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
        public BigDecimal getRate() { return rate; }
        public void setRate(BigDecimal rate) { this.rate = rate; }
        public Money getPrice() { return price; }
        public void setPrice(Money price) { this.price = price; }
        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    }

    public static class OrderService {
        @JoinTransaction
        public void insertAll(List<Order> orders, boolean fail) {
            for (Order order : orders) ModelInsertWrapper.newInstance(order).execute();
            if (fail) throw new IllegalStateException("boom");
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Services {
        @Bean OrderService orderService() { return new OrderService(); }
    }

    static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 17, 8, 30, 15);

    static final String URL = System.getProperty("mysql.test.url");

    ApplicationContextRunner runner() {
        return runner(true);
    }

    static java.sql.Connection connect() throws java.sql.SQLException {
        return java.sql.DriverManager.getConnection(URL, System.getProperty("mysql.test.user", "root"),
                System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", ""));
    }

    static java.util.Map<String, String> columnTypes() throws java.sql.SQLException {
        var types = new java.util.TreeMap<String, String>();
        try (var c = connect(); var rows = c.createStatement().executeQuery(
                "SELECT COLUMN_NAME, COLUMN_TYPE FROM information_schema.COLUMNS"
                        + " WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'boot_it_orders'")) {
            while (rows.next()) types.put(rows.getString(1), rows.getString(2));
        }
        return types;
    }

    ApplicationContextRunner runner(boolean dropTable) {
        assumeTrue(URL != null && !URL.isBlank(), "Set mysql.test.url for real MySQL verification");
        // 每次从空表开始；表由框架按实体创建
        if (dropTable) try (var c = connect(); var s = c.createStatement()) {
            s.execute("DROP TABLE IF EXISTS boot_it_orders");
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, AopAutoConfiguration.class,
                        YulinlinCoreAutoConfig.class, CacheCoreAutoConfiguration.class, CommonAutoConfiguration.class, DataJdbcApplication.class,
                        MysqlParseAutoConfig.class))
                .withUserConfiguration(Services.class)
                .withPropertyValues("spring.datasource.url=" + URL,
                        "spring.datasource.username=" + System.getProperty("mysql.test.user", "root"),
                        "spring.datasource.password=" + System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", ""),
                        "yulinlin.mysql.schema-mode=create",
                        "yulinlin.mysql.schema-packages=" + Order.class.getPackageName());
    }

    static List<Long> ids(List<Order> orders) {
        return orders.stream().map(Order::getId).toList();
    }

    @Test
    void bootWiresTheSessionAndRunsTheFullLifecycle() {
        runner().run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            assertNotNull(SessionUtil.route());

            // 建表由 schema-mode=create 完成；插入单条 + 批量
            assertEquals(1, ModelInsertWrapper.newInstance(new Order(1, "apple", 3, "12.50", 0.29, true, T0)).execute());
            assertEquals(3, ModelInsertWrapper.newInstance(List.of(
                    new Order(2, "pear", 5, "0.10", 1.99, false, T0.plusDays(1)),
                    new Order(3, "plum", 1, "99999.99", 100, true, T0.plusDays(2)),
                    new Order(4, "kiwi", 8, "7", 0.01, true, null))).execute());

            // 类型往返：BigDecimal 精度、Money 分、Boolean、LocalDateTime 秒、null
            Order apple = ModelSelectWrapper.newInstance(Order.class).eq("id", 1L).selectOne();
            assertEquals(0, new BigDecimal("12.50").compareTo(apple.getAmount()));
            assertEquals(0.29, apple.getPrice().getValue(), 1e-9);
            assertTrue(apple.getEnabled());
            assertEquals(T0, apple.getCreatedAt());
            assertNull(ModelSelectWrapper.newInstance(Order.class).eq("id", 4L).selectOne().getCreatedAt());
            assertEquals(new BigDecimal("12.50"), apple.getAmount(), "scale=2 按两位小数保存和返回");
            assertEquals(0, new BigDecimal("0.0000000123").compareTo(apple.getRate()));

            // 金额是数值列：范围和排序按数值，不按字符串（文本列里 "7" > "12.50"）
            var types = columnTypes();
            assertEquals("decimal(12,2)", types.get("amount"));
            assertEquals("decimal(38,10)", types.get("rate"));
            assertEquals("bigint", types.get("price"));
            assertEquals(List.of(2L, 4L, 1L, 3L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .orderByAsc("amount").selectList()));
            assertEquals(List.of(1L, 4L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .gt("amount", new BigDecimal("5")).lt("amount", new BigDecimal("100")).orderByAsc("id").selectList()));
            assertEquals(List.of(4L, 1L, 2L, 3L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .orderByAsc("price").selectList()));
            assertEquals(List.of(2L, 3L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .gte("price", new Money(1.99)).orderByAsc("id").selectList()));

            // 条件 + 排序 + 分页 + 计数
            assertEquals(List.of(4L, 2L, 1L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .gt("qty", 2).orderByDesc("qty").selectList()));
            Page<Order> page = ModelSelectWrapper.newInstance(Order.class).orderByAsc("id").selectPage(2, 3);
            assertEquals(4, page.getTotal());
            assertEquals(List.of(4L), ids(page.getList()));
            assertEquals(3, ModelSelectWrapper.newInstance(Order.class).eq("enabled", true).count());
            assertEquals(List.of(1L, 3L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .in("name", List.of("apple", "plum")).orderByAsc("id").selectList()));

            // 按主键更新、按条件删除
            apple.setQty(30);
            apple.setPrice(new Money(12.34));
            assertEquals(1, ModelUpdateWrapper.newInstance(apple).execute());
            Order updated = ModelSelectWrapper.newInstance(Order.class).eq("id", 1L).selectOne();
            assertEquals(30, updated.getQty());
            assertEquals(12.34, updated.getPrice().getValue(), 1e-9);
            assertEquals(1, ModelDeleteWrapper.newInstance(Order.class).eq("enabled", false).execute());
            assertEquals(3, ModelSelectWrapper.newInstance(Order.class).count());

            // @JoinTransaction：异常回滚整批，正常提交
            OrderService service = context.getBean(OrderService.class);
            assertThrows(IllegalStateException.class, () -> service.insertAll(List.of(
                    new Order(10, "a", 1, "1", 1, true, T0), new Order(11, "b", 1, "1", 1, true, T0)), true));
            assertEquals(0, ModelSelectWrapper.newInstance(Order.class).gte("id", 10L).count());
            assertFalse(SessionUtil.route().isOpenTransaction());
            service.insertAll(List.of(new Order(10, "a", 1, "1", 1, true, T0), new Order(11, "b", 1, "1", 1, true, T0)), false);
            assertEquals(2, ModelSelectWrapper.newInstance(Order.class).gte("id", 10L).count());

            // 手动事务回滚
            SessionUtil.route().startTransaction();
            try {
                ModelDeleteWrapper.newInstance(Order.class).gte("id", 10L).execute();
                assertEquals(0, ModelSelectWrapper.newInstance(Order.class).gte("id", 10L).count());
            } finally {
                SessionUtil.route().rollbackTransaction();
            }
            assertEquals(2, ModelSelectWrapper.newInstance(Order.class).gte("id", 10L).count());
        });
    }

    /** 以前的版本按文本建了 amount/rate/price：照常启动和读写；开启 alter-column-type 后迁移成数值列，数据不变。 */
    @Test
    void legacyTextColumnsStayCompatibleAndMigrateOnRequest() throws Exception {
        assumeTrue(URL != null && !URL.isBlank(), "Set mysql.test.url for real MySQL verification");
        try (var c = connect(); var s = c.createStatement()) {
            s.execute("DROP TABLE IF EXISTS boot_it_orders");
            s.execute("CREATE TABLE boot_it_orders (id BIGINT NOT NULL PRIMARY KEY, name VARCHAR(255), qty INT,"
                    + " amount VARCHAR(255), rate VARCHAR(255), price LONGTEXT, enabled TINYINT(1), created_at DATETIME)");
            s.execute("INSERT INTO boot_it_orders VALUES (1, 'old', 1, '12.50', '0.5', '1234', 1, NULL),"
                    + " (2, 'older', 2, '7', '1', '29', 0, NULL)");
        }
        runner(false).run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            assertEquals("varchar(255)", columnTypes().get("amount"), "未开启 alter-column-type 时不改老表");
            Order old = ModelSelectWrapper.newInstance(Order.class).eq("id", 1L).selectOne();
            assertEquals(0, new BigDecimal("12.50").compareTo(old.getAmount()));
            assertEquals(12.34, old.getPrice().getValue(), 1e-9);
            assertEquals(1, ModelInsertWrapper.newInstance(new Order(3, "new", 1, "3.30", 0.29, true, T0)).execute());
        });
        runner(false).withPropertyValues("yulinlin.mysql.alter-column-type=true").run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            var types = columnTypes();
            assertEquals("decimal(12,2)", types.get("amount"));
            assertEquals("decimal(38,10)", types.get("rate"));
            assertEquals("bigint", types.get("price"));
            assertEquals(List.of(3L, 2L, 1L), ids(ModelSelectWrapper.newInstance(Order.class)
                    .orderByAsc("amount").selectList()));
            Order migrated = ModelSelectWrapper.newInstance(Order.class).eq("id", 1L).selectOne();
            assertEquals(new BigDecimal("12.50"), migrated.getAmount());
            assertEquals(12.34, migrated.getPrice().getValue(), 1e-9);
            assertEquals(0.29, ModelSelectWrapper.newInstance(Order.class).eq("id", 3L).selectOne().getPrice().getValue(), 1e-9);
        });
    }
}
