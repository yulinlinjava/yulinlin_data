package com.yulinlin.data.mcp.store;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.store.McpIds;
import com.yulinlin.data.mcp.store.entity.McpIdempotencyEntity;

/** 幂等记录：yulinlin_mcp_idempotency，唯一索引保证跨实例原子占用。 */
public class OrmIdempotencyStore extends OrmSupport implements IdempotencyStore {
    public OrmIdempotencyStore(ObjectMapper json, String applicationId, String group) { super(json, applicationId, group); }

    @Override public void initialize() { initialize(McpIdempotencyEntity.class); }

    @Override
    public IdempotencyRecord find(String key) {
        var r = select(McpIdempotencyEntity.class).eq("idemKey", key).selectOne();
        return r == null ? null : new IdempotencyRecord(r.getIdemKey(), r.getTool(), r.getCredentialId(), r.getRequestHash(),
                r.getResult(), n(r.getCreatedAt()), n(r.getExpiresAt()));
    }

    @Override
    public boolean claim(IdempotencyRecord record) {
        var row = new McpIdempotencyEntity();
        row.setId(McpIds.newId());
        row.setApplicationId(applicationId);
        row.setIdemKey(record.key());
        row.setTool(record.tool());
        row.setCredentialId(record.credentialId());
        row.setRequestHash(record.requestHash());
        row.setResult(record.result());
        row.setCreatedAt(record.createdAt());
        row.setExpiresAt(record.expiresAt());
        try {
            return ModelInsertWrapper.newInstance(group(), row).execute() == 1;
        } catch (RuntimeException e) {
            if (find(record.key()) != null) return false;
            throw e;
        }
    }

    @Override
    public void complete(String key, String result) {
        ModelUpdateWrapper.newInstance(group(), McpIdempotencyEntity.class).field("result", result)
                .eq("applicationId", applicationId).eq("idemKey", key).execute();
    }

    @Override
    public boolean release(String key) {
        return ModelDeleteWrapper.newInstance(group(), McpIdempotencyEntity.class)
                .eq("applicationId", applicationId).eq("idemKey", key).isNull("result").execute() > 0;
    }

    @Override
    public long deleteExpired(long now) {
        return ModelDeleteWrapper.newInstance(group(), McpIdempotencyEntity.class)
                .eq("applicationId", applicationId).lt("expiresAt", now).execute();
    }
}
