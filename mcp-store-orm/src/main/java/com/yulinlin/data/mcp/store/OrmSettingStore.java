package com.yulinlin.data.mcp.store;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.mcp.api.store.SettingStore;
import com.yulinlin.data.mcp.store.entity.McpSettingEntity;

/** 全局设置：yulinlin_mcp_setting。 */
public class OrmSettingStore extends OrmSupport implements SettingStore {
    public OrmSettingStore(ObjectMapper json, String applicationId, String group) { super(json, applicationId, group); }

    @Override public void initialize() { initialize(McpSettingEntity.class); }

    @Override
    public String get(String key) {
        var row = select(McpSettingEntity.class).eq("settingKey", key).selectOne();
        return row == null ? null : row.getSettingValue();
    }

    @Override
    public synchronized void put(String key, String value) {
        long now = System.currentTimeMillis();
        if (update(key, value, now) == 1) return;
        var row = new McpSettingEntity();
        row.setApplicationId(applicationId);
        row.setSettingKey(key);
        row.setSettingValue(value);
        row.setUpdatedAt(now);
        try {
            if (ModelInsertWrapper.newInstance(group(), row).execute() == 1) return;
        } catch (RuntimeException duplicate) {
            // 其他实例同时插入：唯一索引冲突后改为更新
        }
        if (update(key, value, now) != 1) throw new IllegalStateException("MCP 设置保存失败: " + key);
    }

    private int update(String key, String value, long now) {
        return ModelUpdateWrapper.newInstance(group(), McpSettingEntity.class)
                .field("settingValue", value).field("updatedAt", now)
                .eq("applicationId", applicationId).eq("settingKey", key).execute();
    }
}
