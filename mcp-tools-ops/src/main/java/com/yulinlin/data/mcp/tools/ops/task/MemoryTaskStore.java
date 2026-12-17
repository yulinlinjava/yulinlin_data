package com.yulinlin.data.mcp.tools.ops.task;

import com.yulinlin.data.mcp.api.store.TaskRecord;
import com.yulinlin.data.mcp.api.store.TaskStore;
import java.util.*;

/**
 * 没有 TaskStore Bean 时使用的内存任务存储：记录只在本实例内存中，应用重启后丢失。
 * 超过上限时淘汰最早结束的任务；全部是进行中的任务时拒绝新任务。
 */
public class MemoryTaskStore implements TaskStore {
    private final Map<String, TaskRecord> rows = new LinkedHashMap<>();
    private final int max;
    private final Set<String> finishedStates;

    public MemoryTaskStore(int max, Collection<String> finishedStates) {
        this.max = max;
        this.finishedStates = Set.copyOf(finishedStates);
    }

    @Override
    public synchronized void insert(TaskRecord task) {
        if (rows.containsKey(task.id())) throw new IllegalStateException("任务已存在: " + task.id());
        if (rows.size() >= max) {
            var oldest = rows.values().stream().filter(r -> finishedStates.contains(r.state()))
                    .min(Comparator.comparingLong(TaskRecord::updatedAt)).orElse(null);
            if (oldest == null) throw new IllegalStateException("内存任务记录已满（" + max + " 条，均未结束）");
            rows.remove(oldest.id());
        }
        rows.put(task.id(), task);
    }

    @Override public synchronized TaskRecord find(String id) { return rows.get(id); }

    @Override
    public synchronized boolean update(TaskRecord task, long expectedVersion) {
        var current = rows.get(task.id());
        if (current == null || current.version() != expectedVersion) return false;
        rows.put(task.id(), task);
        return true;
    }

    @Override
    public synchronized List<TaskRecord> list(String accountId, String state, int page, int size) {
        return rows.values().stream()
                .filter(r -> accountId == null || accountId.equals(r.accountId()))
                .filter(r -> state == null || state.equals(r.state()))
                .sorted(Comparator.comparingLong(TaskRecord::createdAt).thenComparing(TaskRecord::id).reversed())
                .skip((long) Math.max(0, page - 1) * size).limit(size).toList();
    }

    @Override
    public synchronized long deleteFinishedBefore(long cutoff, List<String> states) {
        long before = rows.size();
        rows.values().removeIf(r -> states.contains(r.state()) && r.updatedAt() < cutoff);
        return before - rows.size();
    }
}
