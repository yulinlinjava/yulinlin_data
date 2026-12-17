package com.yulinlin.data.mcp.tools.ops.task;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/** 以 {@code <shell> -c <command>} 启动，stderr 合并到 stdout；只支持 Linux。 */
public class LocalCommandExecutor implements CommandExecutor {
    private final String shell;

    public LocalCommandExecutor(String shell) { this.shell = shell; }

    @Override
    public Process start(String command, Path directory) throws IOException {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux"))
            throw new IllegalStateException("默认命令执行器只支持 Linux");
        return new ProcessBuilder(shell, "-c", command).directory(directory.toFile()).redirectErrorStream(true).start();
    }
}
