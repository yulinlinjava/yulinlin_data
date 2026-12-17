package com.yulinlin.data.mcp.api.store;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.List;

/** 任务存储（yulinlin_mcp_task）。 */
@McpSpi(McpSpi.Stability.EXPERIMENTAL)
public interface TaskStore {
    default void initialize() { }

    void insert(TaskRecord task);

    TaskRecord find(String id);

    /** 乐观锁更新，version 不匹配返回 false。 */
    boolean update(TaskRecord task, long expectedVersion);

    /** accountId / state 为 null 表示不限，按 createdAt 倒序。 */
    List<TaskRecord> list(String accountId, String state, int page, int size);

    long deleteFinishedBefore(long cutoff, List<String> finishedStates);
}
