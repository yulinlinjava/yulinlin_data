package com.yulinlin.data.mcp.store.entity;

import com.yulinlin.data.common.domain.IdEntity;
import com.yulinlin.data.core.anno.*;

/** 通用任务表 yulinlin_mcp_task；version 乐观锁，leaseOwner / leaseExpiresAt 记录执行实例。 */
@JoinTable(value = "yulinlin_mcp_task", autoSchema = true)
@JoinIndex(fields = {"applicationId", "accountId", "createdAt"})
@JoinIndex(fields = {"applicationId", "state", "updatedAt"})
public class McpTaskEntity extends IdEntity<McpTaskEntity> {
    @JoinField(textLength = 64) private String applicationId;
    @JoinField(textLength = 64) private String type;
    @JoinField(textLength = 64) private String credentialId;
    @JoinField(textLength = 512) private String accountId;
    @JoinField(textLength = 32) private String state;
    @JoinField(textType = TextTypeEnum.text) private String input;
    @JoinField(textType = TextTypeEnum.text) private String result;
    @JoinField(textType = TextTypeEnum.text) private String error;
    @JoinField(textLength = 64) private String leaseOwner;
    @JoinField private Long leaseExpiresAt;
    @JoinField private Long createdAt;
    @JoinField private Long updatedAt;
    @JoinField private Long version;

    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String v) { applicationId = v; }
    public String getType() { return type; }
    public void setType(String v) { type = v; }
    public String getCredentialId() { return credentialId; }
    public void setCredentialId(String v) { credentialId = v; }
    public String getAccountId() { return accountId; }
    public void setAccountId(String v) { accountId = v; }
    public String getState() { return state; }
    public void setState(String v) { state = v; }
    public String getInput() { return input; }
    public void setInput(String v) { input = v; }
    public String getResult() { return result; }
    public void setResult(String v) { result = v; }
    public String getError() { return error; }
    public void setError(String v) { error = v; }
    public String getLeaseOwner() { return leaseOwner; }
    public void setLeaseOwner(String v) { leaseOwner = v; }
    public Long getLeaseExpiresAt() { return leaseExpiresAt; }
    public void setLeaseExpiresAt(Long v) { leaseExpiresAt = v; }
    public Long getCreatedAt() { return createdAt; }
    public void setCreatedAt(Long v) { createdAt = v; }
    public Long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Long v) { updatedAt = v; }
    public Long getVersion() { return version; }
    public void setVersion(Long v) { version = v; }
}
