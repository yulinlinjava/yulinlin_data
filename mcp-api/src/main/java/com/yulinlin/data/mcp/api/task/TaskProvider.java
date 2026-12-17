package com.yulinlin.data.mcp.api.task;

import com.yulinlin.data.mcp.api.McpSpi;

/**
 * 长任务能力（第三阶段实现通用任务模型）。每种任务类型由一个 Provider 负责执行和恢复，
 * 任务记录保存在 {@link com.yulinlin.data.mcp.api.store.TaskStore}。
 */
@McpSpi(McpSpi.Stability.EXPERIMENTAL)
public interface TaskProvider {
    /** 任务类型，例如 {@code command}。 */
    String type();

    /** 实例重启后恢复本实例持有租约、仍在运行的任务。默认不恢复。 */
    default void recover(String taskId) { }
}
