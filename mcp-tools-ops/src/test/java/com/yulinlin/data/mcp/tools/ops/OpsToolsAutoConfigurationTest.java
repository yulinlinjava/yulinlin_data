package com.yulinlin.data.mcp.tools.ops;

import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.store.TaskStore;
import com.yulinlin.data.mcp.tools.ops.process.ProcessOverviewService;
import com.yulinlin.data.mcp.tools.ops.task.CommandExecutor;
import com.yulinlin.data.mcp.tools.ops.task.CommandTasks;
import com.yulinlin.data.mcp.tools.ops.task.MemoryTaskStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.nio.file.Path;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自 mcp-ops 的 McpOpsConfigurationTest：开关默认关闭；全部开启时注册 8 个工具且启动时不执行命令；属性校验生效。 */
class OpsToolsAutoConfigurationTest extends OpsTestSupport {
    @TempDir Path directory;

    ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, ValidationAutoConfiguration.class, OpsToolsAutoConfiguration.class))
                .withBean(McpAuthorizer.class, () -> (account, permission) -> true)
                .withBean(tools.jackson.databind.ObjectMapper.class, () -> JSON)
                .withPropertyValues("yulinlin.mcp.enabled=true", "yulinlin.mcp.application-id=test", "yulinlin.mcp.instance-id=node-7",
                        "yulinlin.mcp.tools.ops.command.output-directory=" + directory.toString().replace(java.io.File.separatorChar, '/'));
    }

    @Test void opsToolsStillNeedSwitches() {
        runner().run(c -> {
            assertThat(c).hasNotFailed().doesNotHaveBean(CommandExecutor.class).doesNotHaveBean(CommandTasks.class)
                    .doesNotHaveBean(ProcessOverviewService.class).doesNotHaveBean(OpsPrompts.class);
            assertTrue(c.getBean(OpsTools.class).tools().isEmpty());
            assertNull(c.getBean(OpsTools.class).instructions(java.util.Set.of()));
        });
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(OpsToolsAutoConfiguration.class))
                .run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(OpsTools.class));
    }

    @Test void allOpsToolsRegisterWithoutStartingCommands() {
        runner().withBean(CommandExecutor.class, () -> (command, directory) -> { throw new AssertionError("must not execute during startup"); })
                .withPropertyValues("yulinlin.mcp.tools.ops.command.enabled=true", "yulinlin.mcp.tools.ops.process.enabled=true",
                        "yulinlin.mcp.tools.ops.monitor.enabled=true")
                .run(c -> {
                    assertThat(c).hasNotFailed().hasSingleBean(CommandTasks.class).hasSingleBean(OpsPrompts.class);
                    var tools = c.getBean(OpsTools.class);
                    assertEquals(List.of("server_info", "command_execute", "task_list", "task_get", "task_output", "task_cancel", "process_list", "process_stop"),
                            tools.tools().stream().map(t -> t.name()).toList());
                    var names = tools.tools().stream().map(t -> t.name()).collect(java.util.stream.Collectors.toSet());
                    assertThat(tools.instructions(names)).contains("command_execute", "task_get", "stopIdentity", "node-7");
                    var exec = tools.tools().stream().filter(t -> t.name().equals("command_execute")).findFirst().orElseThrow();
                    assertEquals("host:node-7:exec", exec.permissions(JSON.createObjectNode()).get(1).toString());
                    assertThat(exec.description()).contains("重启后丢失");
                    var tasks = c.getBean(CommandTasks.class);
                    assertFalse(tasks.persistent());
                    assertFalse(tasks.requestIdSupported());
                });
    }

    @Test void usesTaskStoreAndIdempotencyStoreWhenPresent() {
        runner().withBean(CommandExecutor.class, () -> (command, directory) -> { throw new AssertionError(); })
                .withBean(TaskStore.class, () -> new MemoryTaskStore(100, CommandTasks.FINISHED))
                .withBean(IdempotencyStore.class, MemoryIdempotencyStore::new)
                .withPropertyValues("yulinlin.mcp.tools.ops.command.enabled=true")
                .run(c -> {
                    var tasks = c.getBean(CommandTasks.class);
                    assertTrue(tasks.persistent());
                    assertTrue(tasks.requestIdSupported());
                    assertThat(c.getBean(OpsTools.class).tools().stream().filter(t -> t.name().equals("command_execute")).findFirst().orElseThrow()
                            .description()).doesNotContain("重启后丢失");
                });
    }

    @Test void invalidPropertiesFailStartup() {
        runner().withPropertyValues("yulinlin.mcp.tools.ops.command.enabled=true", "yulinlin.mcp.tools.ops.command.max-concurrent=0")
                .run(c -> assertThat(c).hasFailed());
        runner().withPropertyValues("yulinlin.mcp.instance-id=bad id").run(c -> assertThat(c).hasFailed());
    }
}
