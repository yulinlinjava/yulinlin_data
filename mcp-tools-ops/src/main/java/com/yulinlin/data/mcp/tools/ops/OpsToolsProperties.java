package com.yulinlin.data.mcp.tools.ops;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 运维工具配置 {@code yulinlin.mcp.tools.ops.*}。三个开关默认全部关闭：
 * command（command_execute、task_*）、process（process_list、process_stop）、monitor（server_info）。
 * 开启 command 等同于给持有令牌且有 {@code host:<instance-id>:exec} 权限的调用方一个 shell，命令以应用进程的系统账号执行。
 */
@Validated
@ConfigurationProperties("yulinlin.mcp.tools.ops")
public class OpsToolsProperties {
    @Valid private final Command command = new Command();
    @Valid private final Switch process = new Switch();
    @Valid private final Switch monitor = new Switch();

    public Command getCommand() { return command; }
    public Switch getProcess() { return process; }
    public Switch getMonitor() { return monitor; }

    public static class Switch {
        private boolean enabled;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public static class Command extends Switch {
        /** 执行命令的 shell，以 {@code <shell> -c <command>} 启动（默认执行器只支持 Linux）。 */
        @NotBlank private String shell = "/bin/bash";
        /** 本实例同时运行的命令数上限。 */
        @Min(1) @Max(256) private int maxConcurrent = 4;
        /** 命令文本的 UTF-8 字节上限。 */
        @Min(1) @Max(1_048_576) private int maxCommandBytes = 65_536;
        /** 调用方不传 timeoutSeconds 时的默认超时，0 表示不限时。 */
        @Min(0) @Max(604_800) private int defaultTimeoutSeconds = 3600;
        /** 每个任务保存的输出上限（字节），超出部分丢弃但进程输出仍会被读完。 */
        @Min(1) @Max(1_073_741_824L) private long maxOutputBytes = 8_388_608;
        /** 审计是否记录命令原文；关闭后只记录命令长度。 */
        private boolean auditCommand = true;
        /** 输出文件目录：{@code <output-directory>/<application-id>/<instance-id>/output/<taskId>.log}。 */
        @NotNull private Path outputDirectory = Path.of("mcp-data");
        /** 已结束任务的记录和输出保留时长。 */
        @NotNull private Duration retention = Duration.ofDays(30);
        /** 没有 TaskStore 时内存中最多保留的任务数，超出时淘汰最早结束的任务。 */
        @Min(10) @Max(100_000) private int maxMemoryTasks = 2000;

        public String getShell() { return shell; }
        public void setShell(String shell) { this.shell = shell; }
        public int getMaxConcurrent() { return maxConcurrent; }
        public void setMaxConcurrent(int maxConcurrent) { this.maxConcurrent = maxConcurrent; }
        public int getMaxCommandBytes() { return maxCommandBytes; }
        public void setMaxCommandBytes(int maxCommandBytes) { this.maxCommandBytes = maxCommandBytes; }
        public int getDefaultTimeoutSeconds() { return defaultTimeoutSeconds; }
        public void setDefaultTimeoutSeconds(int defaultTimeoutSeconds) { this.defaultTimeoutSeconds = defaultTimeoutSeconds; }
        public long getMaxOutputBytes() { return maxOutputBytes; }
        public void setMaxOutputBytes(long maxOutputBytes) { this.maxOutputBytes = maxOutputBytes; }
        public boolean isAuditCommand() { return auditCommand; }
        public void setAuditCommand(boolean auditCommand) { this.auditCommand = auditCommand; }
        public Path getOutputDirectory() { return outputDirectory; }
        public void setOutputDirectory(Path outputDirectory) { this.outputDirectory = outputDirectory; }
        public Duration getRetention() { return retention; }
        public void setRetention(Duration retention) { this.retention = retention; }
        public int getMaxMemoryTasks() { return maxMemoryTasks; }
        public void setMaxMemoryTasks(int maxMemoryTasks) { this.maxMemoryTasks = maxMemoryTasks; }
    }
}
