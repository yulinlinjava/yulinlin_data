package com.yulinlin.data.mcp.store.entity;

import com.yulinlin.data.common.domain.IdEntity;
import com.yulinlin.data.core.anno.*;

/** 全局设置表 yulinlin_mcp_setting。 */
@JoinTable(value = "yulinlin_mcp_setting", autoSchema = true)
@JoinIndex(fields = {"applicationId", "settingKey"}, unique = true)
public class McpSettingEntity extends IdEntity<McpSettingEntity> {
    @JoinField(textLength = 64) private String applicationId;
    @JoinField(textLength = 64) private String settingKey;
    @JoinField(textType = TextTypeEnum.text) private String settingValue;
    @JoinField private Long updatedAt;

    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String v) { applicationId = v; }
    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String v) { settingKey = v; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String v) { settingValue = v; }
    public Long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Long v) { updatedAt = v; }
}
