package com.yulinlin.data.mcp.tools.ops.task;

import java.nio.file.Path;

/** 把已校验的任务 id 映射到本机输出文件；可替换以读取旧目录中的输出。 */
@FunctionalInterface
public interface TaskOutputResolver {
    Path resolve(String taskId);
}
