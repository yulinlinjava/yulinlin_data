package com.yulinlin.data.mcp.store;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.mcp.api.store.TaskRecord;
import com.yulinlin.data.mcp.api.store.TaskStore;
import com.yulinlin.data.mcp.store.entity.McpTaskEntity;
import java.util.List;

/** 通用任务：yulinlin_mcp_task，version 乐观锁。 */
public class OrmTaskStore extends OrmSupport implements TaskStore {
    public OrmTaskStore(ObjectMapper json, String applicationId, String group) { super(json, applicationId, group); }

    @Override public void initialize() { initialize(McpTaskEntity.class); }

    @Override
    public void insert(TaskRecord task) {
        if (ModelInsertWrapper.newInstance(group(), encode(task)).execute() != 1) throw new IllegalStateException("MCP 任务保存失败");
    }

    @Override
    public TaskRecord find(String id) {
        var row = select(McpTaskEntity.class).eq("id", id).selectOne();
        return row == null ? null : decode(row);
    }

    @Override
    public boolean update(TaskRecord task, long expectedVersion) {
        return ModelUpdateWrapper.newInstance(group(), McpTaskEntity.class)
                .field("state", task.state())
                .field("result", task.result())
                .field("error", task.error())
                .field("leaseOwner", task.leaseOwner())
                .field("leaseExpiresAt", task.leaseExpiresAt())
                .field("updatedAt", task.updatedAt())
                .field("version", task.version())
                .eq("applicationId", applicationId).eq("id", task.id()).eq("version", expectedVersion)
                .execute() == 1;
    }

    @Override
    public List<TaskRecord> list(String accountId, String state, int page, int size) {
        var q = select(McpTaskEntity.class);
        if (accountId != null) q.eq("accountId", accountId);
        if (state != null) q.eq("state", state);
        return q.orderBy("createdAt", false).orderBy("id", false).page(page, size).selectList().stream().map(this::decode).toList();
    }

    @Override
    public long deleteFinishedBefore(long cutoff, List<String> finishedStates) {
        if (finishedStates.isEmpty()) return 0;
        return ModelDeleteWrapper.newInstance(group(), McpTaskEntity.class)
                .eq("applicationId", applicationId).in("state", finishedStates).lt("updatedAt", cutoff).execute();
    }

    private McpTaskEntity encode(TaskRecord t) {
        var row = new McpTaskEntity();
        row.setId(t.id());
        row.setApplicationId(applicationId);
        row.setType(t.type());
        row.setCredentialId(t.credentialId());
        row.setAccountId(t.accountId());
        row.setState(t.state());
        row.setInput(t.input());
        row.setResult(t.result());
        row.setError(t.error());
        row.setLeaseOwner(t.leaseOwner());
        row.setLeaseExpiresAt(t.leaseExpiresAt());
        row.setCreatedAt(t.createdAt());
        row.setUpdatedAt(t.updatedAt());
        row.setVersion(t.version());
        return row;
    }

    private TaskRecord decode(McpTaskEntity r) {
        return new TaskRecord(r.getId(), r.getType(), r.getCredentialId(), r.getAccountId(), r.getState(), r.getInput(),
                r.getResult(), r.getError(), r.getLeaseOwner(), n(r.getLeaseExpiresAt()), n(r.getCreatedAt()),
                n(r.getUpdatedAt()), n(r.getVersion()));
    }
}
