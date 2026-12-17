package com.yulinlin.data.mcp.tools.data;

import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/** 自动配置：配置 groups 才启用；有 IdempotencyStore 时支持 requestId；配置的组不存在时启动失败；属性校验生效。 */
class DataToolsAutoConfigurationTest extends DataTestSupport {
    final Database db = new Database(false, "biz");
    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, ValidationAutoConfiguration.class, DataToolsAutoConfiguration.class))
            .withBean(McpAuthorizer.class, () -> (account, permission) -> true)
            .withPropertyValues("yulinlin.mcp.enabled=true");

    @AfterEach void close() { db.close(); }

    @Test void disabledWithoutGroups() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(DataTools.class).doesNotHaveBean(DataService.class));
    }

    @Test void registersToolsAndResourcesWhenGroupsAreConfigured() {
        runner.withPropertyValues("yulinlin.mcp.tools.data.groups=biz", "yulinlin.mcp.tools.data.max-rows=50")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(DataTools.class).hasSingleBean(DataSchemaResources.class);
                    var data = context.getBean(DataService.class);
                    assertEquals(50, data.maxRows());
                    assertFalse(data.writeEnabled());
                    assertFalse(data.requestIdSupported());
                    assertEquals(java.util.List.of("data.sources", "data.schema", "data.query"),
                            context.getBean(DataTools.class).tools().stream().map(t -> t.name()).toList());
                });
        runner.withPropertyValues("yulinlin.mcp.tools.data.groups=biz", "yulinlin.mcp.tools.data.write-groups=biz")
                .withBean(IdempotencyStore.class, MemoryIdempotencyStore::new)
                .run(context -> {
                    var data = context.getBean(DataService.class);
                    assertTrue(data.writeEnabled());
                    assertTrue(data.requestIdSupported());
                });
    }

    @Test void unknownGroupOrInvalidPropertiesFailStartup() {
        runner.withPropertyValues("yulinlin.mcp.tools.data.groups=nope")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("yulinlin.mcp.tools.data.groups=biz", "yulinlin.mcp.tools.data.max-rows=0")
                .run(context -> assertThat(context).hasFailed());
    }
}
