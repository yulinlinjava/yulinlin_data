package com.yulinlin.data.elasticsearch.boot;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.yulinlin.data.cache.CacheCoreAutoConfiguration;
import com.yulinlin.data.common.CommonAutoConfiguration;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.core.YulinlinCoreAutoConfig;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.anno.JoinTransaction;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.elasticsearch.ElasticSearchAutoConfig;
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
 * 真实 Elasticsearch 上的 Spring Boot 4 端到端回归：自动配置装配、按实体建索引、类型往返、
 * 条件/排序/分页/计数、按 id 更新和按条件删除，以及 ES 不参与 ORM 事务（事务内写入直接生效）。
 * 运行：-Des.test.url=http://127.0.0.1:9200
 */
@ResourceLock("SessionUtil.route")
class ElasticsearchBootIntegrationTest {

    static final String URL = System.getProperty("es.test.url");
    static final String INDEX = "boot_it_staff";
    static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 17, 8, 30, 15);

    @JoinTable(value = INDEX, autoSchema = true)
    public static class Staff {
        @JoinMeta(primaryKey = true)
        private String id;
        private String name;
        private Integer age;
        private BigDecimal salary;
        private Boolean active;
        private LocalDateTime joinedAt;

        public Staff() { }
        Staff(String id, String name, int age, String salary, boolean active, LocalDateTime joinedAt) {
            this.id = id; this.name = name; this.age = age; this.salary = new BigDecimal(salary);
            this.active = active; this.joinedAt = joinedAt;
        }
        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getAge() { return age; }
        public void setAge(Integer age) { this.age = age; }
        public BigDecimal getSalary() { return salary; }
        public void setSalary(BigDecimal salary) { this.salary = salary; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active = active; }
        public LocalDateTime getJoinedAt() { return joinedAt; }
        public void setJoinedAt(LocalDateTime joinedAt) { this.joinedAt = joinedAt; }
    }

    public static class StaffService {
        @JoinTransaction
        public void insertThenFail(Staff staff) {
            ModelInsertWrapper.newInstance(staff).execute();
            throw new IllegalStateException("boom");
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Services {
        @Bean StaffService staffService() { return new StaffService(); }
    }

    ApplicationContextRunner runner() {
        assumeTrue(URL != null && !URL.isBlank(), "Set es.test.url for real Elasticsearch verification");
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, YulinlinCoreAutoConfig.class,
                        CacheCoreAutoConfiguration.class, CommonAutoConfiguration.class, ElasticSearchAutoConfig.class))
                .withUserConfiguration(Services.class)
                .withPropertyValues("yulinlin.elasticsearch.url=" + URL,
                        "yulinlin.elasticsearch.schema-mode=create",
                        "yulinlin.elasticsearch.schema-packages=" + Staff.class.getPackageName());
    }

    static List<String> ids(List<Staff> list) {
        return list.stream().map(Staff::getId).toList();
    }

    @Test
    void bootWiresTheSessionAndRunsTheFullLifecycle() throws Exception {
        // 每次从空索引开始；索引由框架按实体创建
        try (var client = ElasticsearchClient.of(b -> b.host(URL))) {
            client.indices().delete(d -> d.index(INDEX).ignoreUnavailable(true));
        }
        runner().run(context -> {
            assertNull(context.getStartupFailure(), () -> String.valueOf(context.getStartupFailure()));
            ElasticsearchClient client = context.getBean(ElasticsearchClient.class);
            assertTrue(client.indices().exists(e -> e.index(INDEX)).value(), "schema-mode=create should create the index");
            Runnable refresh = () -> {
                try { client.indices().refresh(r -> r.index(INDEX)); } catch (Exception e) { throw new IllegalStateException(e); }
            };

            assertEquals(1, ModelInsertWrapper.newInstance(new Staff("1", "amy", 30, "1200.50", true, T0)).execute());
            assertEquals(3, ModelInsertWrapper.newInstance(List.of(
                    new Staff("2", "bob", 12, "0.10", false, T0.plusDays(1)),
                    new Staff("3", "anna", 18, "99999.99", true, T0.plusDays(2)),
                    new Staff("4", "carl", 45, "7", true, T0.plusDays(3)))).execute());
            refresh.run();

            Staff amy = ModelSelectWrapper.newInstance(Staff.class).eq("id", "1").selectOne();
            assertEquals("amy", amy.getName());
            assertEquals(30, amy.getAge());
            assertEquals(0, new BigDecimal("1200.50").compareTo(amy.getSalary()));
            assertTrue(amy.getActive());
            assertEquals(T0, amy.getJoinedAt());

            assertEquals(List.of("4", "1", "3"), ids(ModelSelectWrapper.newInstance(Staff.class)
                    .gte("age", 18).orderByDesc("age").selectList()));
            assertEquals(List.of("3", "1"), ids(ModelSelectWrapper.newInstance(Staff.class)
                    .in("name", List.of("amy", "anna")).orderByAsc("age").selectList()));
            Page<Staff> page = ModelSelectWrapper.newInstance(Staff.class).orderByAsc("age").selectPage(2, 3);
            assertEquals(4, page.getTotal());
            assertEquals(List.of("4"), ids(page.getList()));
            assertEquals(3, ModelSelectWrapper.newInstance(Staff.class).eq("active", true).count());
            assertEquals(List.of("2", "3"), ids(ModelSelectWrapper.newInstance(Staff.class)
                    .gt("joinedAt", T0).lt("joinedAt", T0.plusDays(3)).orderByAsc("joinedAt").selectList()));

            amy.setAge(31);
            assertEquals(1, ModelUpdateWrapper.newInstance(amy).execute());
            refresh.run();
            assertEquals(31, ModelSelectWrapper.newInstance(Staff.class).eq("id", "1").selectOne().getAge());

            assertEquals(1, ModelDeleteWrapper.newInstance(Staff.class).eq("active", false).execute());
            refresh.run();
            assertEquals(3, ModelSelectWrapper.newInstance(Staff.class).count());

            // ES 不参与 ORM 事务：事务回滚不会撤销已经写进 ES 的文档
            StaffService service = context.getBean(StaffService.class);
            assertThrows(IllegalStateException.class,
                    () -> service.insertThenFail(new Staff("9", "zed", 50, "1", true, T0)));
            assertFalse(SessionUtil.route().isOpenTransaction());
            refresh.run();
            assertNotNull(ModelSelectWrapper.newInstance(Staff.class).eq("id", "9").selectOne());
        });
    }
}
