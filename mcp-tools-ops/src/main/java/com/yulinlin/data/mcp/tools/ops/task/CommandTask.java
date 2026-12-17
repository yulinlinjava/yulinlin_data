package com.yulinlin.data.mcp.tools.ops.task;

/**
 * 一条后台命令任务（command_execute / task_get 的返回值）。
 *
 * @param instanceId 任务所属实例，读取输出和取消必须访问该实例
 * @param runId      创建或恢复记录的应用运行批次，用于区分重启
 */
public record CommandTask(String id, String credentialId, String command, String cwd, String state, long createdAt, Long startedAt,
                          Long finishedAt, Long pid, Integer exitCode, int timeoutSeconds, String message, boolean outputTruncated,
                          String instanceId, String runId) {
    CommandTask with(String state, Long startedAt, Long finishedAt, Long pid, Integer exitCode, String message, boolean outputTruncated, String runId) {
        return new CommandTask(id, credentialId, command, cwd, state, createdAt, startedAt, finishedAt, pid, exitCode, timeoutSeconds,
                message, outputTruncated, instanceId, runId);
    }

    @Override public String toString() { return "CommandTask[id=" + id + ",state=" + state + "]"; }
}
