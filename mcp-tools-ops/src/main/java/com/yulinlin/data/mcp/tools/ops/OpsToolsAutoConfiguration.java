package com.yulinlin.data.mcp.tools.ops;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.cluster.TaskLease;
import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.store.TaskStore;
import com.yulinlin.data.mcp.tools.ops.process.ProcessControlService;
import com.yulinlin.data.mcp.tools.ops.process.ProcessOverviewService;
import com.yulinlin.data.mcp.tools.ops.task.CommandExecutor;
import com.yulinlin.data.mcp.tools.ops.task.CommandTasks;
import com.yulinlin.data.mcp.tools.ops.task.LocalCommandExecutor;
import com.yulinlin.data.mcp.tools.ops.task.TaskOutputResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 运维工具（mcp-tools-ops）。{@code yulinlin.mcp.enabled=true} 时生效，再按开关注册：
 * {@code yulinlin.mcp.tools.ops.command.enabled}（command_execute、task_*）、{@code process.enabled}（process_*）、
 * {@code monitor.enabled}（server_info），默认全部关闭。权限按实例：{@code host:<yulinlin.mcp.instance-id>:exec} 等，见 {@link OpsAccess}。
 * <p>任务记录使用容器中唯一的 {@link TaskStore}（mcp-store-orm 提供 yulinlin_mcp_task），没有时只存内存、重启丢失；
 * 有唯一的 {@link IdempotencyStore} 时 command_execute 支持 requestId；{@link TaskLease} 没有时使用本地实现。
 */
@AutoConfiguration(afterName = "com.yulinlin.data.mcp.boot.McpAutoConfiguration")
@ConditionalOnProperty(prefix = "yulinlin.mcp", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(OpsToolsProperties.class)
public class OpsToolsAutoConfiguration {
    static String instanceId(Environment env) { return env.getProperty("yulinlin.mcp.instance-id", "local"); }

    @Bean
    @ConditionalOnMissingBean
    public OpsAccess mcpOpsAccess(McpAuthorizer authorizer, Environment env) { return new OpsAccess(authorizer, instanceId(env)); }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.mcp.tools.ops.command", name = "enabled", havingValue = "true")
    public CommandExecutor mcpCommandExecutor(OpsToolsProperties properties) { return new LocalCommandExecutor(properties.getCommand().getShell()); }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.mcp.tools.ops.command", name = "enabled", havingValue = "true")
    public CommandTasks mcpCommandTasks(OpsToolsProperties properties, Environment env, ObjectProvider<TaskStore> store,
                                        ObjectProvider<IdempotencyStore> idempotency, ObjectProvider<TaskLease> lease,
                                        CommandExecutor executor, ObjectProvider<TaskOutputResolver> outputs, ObjectMapper json) {
        return new CommandTasks(properties.getCommand(), env.getProperty("yulinlin.mcp.application-id", "default"), instanceId(env),
                store.getIfUnique(), idempotency.getIfUnique(), lease.getIfUnique(), executor, outputs.getIfUnique(), json);
    }

    /** 启动时把本实例上次运行遗留的未结束任务标为 unknown（不重跑、不信号旧 PID），之后每小时清理过期任务。 */
    @Bean
    @ConditionalOnBean(CommandTasks.class)
    public SmartInitializingSingleton mcpCommandTasksRecover(CommandTasks tasks) { return tasks::recover; }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.mcp.tools.ops.process", name = "enabled", havingValue = "true")
    public ProcessControlService mcpProcessControl() { return new ProcessControlService(); }

    /** 内置提示词 ops.diagnose_load；调用方还需要能调用 server_info 和 process_list。 */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.mcp.tools.ops.process", name = "enabled", havingValue = "true")
    public OpsPrompts mcpOpsPrompts(Environment env) { return new OpsPrompts(instanceId(env)); }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.mcp.tools.ops.process", name = "enabled", havingValue = "true")
    public ProcessOverviewService mcpProcessOverview(ProcessControlService controls) { return new ProcessOverviewService(controls); }

    @Bean
    @ConditionalOnMissingBean
    public OpsTools mcpOpsTools(OpsToolsProperties properties, OpsAccess access, ObjectProvider<CommandTasks> tasks,
                                ObjectProvider<ProcessOverviewService> processes, ObjectProvider<ProcessControlService> controls, ObjectMapper json) {
        return new OpsTools(properties, access, tasks.getIfAvailable(), processes.getIfAvailable(), controls.getIfAvailable(), json);
    }
}
