package com.yulinlin.data.mcp.tools.ops.task;

import java.io.IOException;
import java.nio.file.Path;

/** 启动命令进程。默认 {@link LocalCommandExecutor}；应用可以提供自己的 Bean（例如容器内执行、加审计包装）。 */
@FunctionalInterface
public interface CommandExecutor {
    Process start(String command, Path directory) throws IOException;
}
