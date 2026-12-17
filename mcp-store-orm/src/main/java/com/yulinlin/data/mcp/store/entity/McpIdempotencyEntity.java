package com.yulinlin.data.mcp.store.entity;

import com.yulinlin.data.common.domain.IdEntity;
import com.yulinlin.data.core.anno.*;

/** 写工具幂等记录表 yulinlin_mcp_idempotency；(applicationId, idemKey) 唯一保证原子占用。 */
@JoinTable(value = "yulinlin_mcp_idempotency", autoSchema = true)
@JoinIndex(fields = {"applicationId", "idemKey"}, unique = true)
@JoinIndex(fields = {"applicationId", "expiresAt"})
public class McpIdempotencyEntity extends IdEntity<McpIdempotencyEntity> {
    @JoinField(textLength = 64) private String applicationId;
    @JoinField(textLength = 160) private String idemKey;
    @JoinField(textLength = 160) private String tool;
    @JoinField(textLength = 64) private String credentialId;
    @JoinField(textLength = 64) private String requestHash;
    @JoinField(textType = TextTypeEnum.text) private String result;
    @JoinField private Long createdAt;
    @JoinField private Long expiresAt;

    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String v) { applicationId = v; }
    public String getIdemKey() { return idemKey; }
    public void setIdemKey(String v) { idemKey = v; }
    public String getTool() { return tool; }
    public void setTool(String v) { tool = v; }
    public String getCredentialId() { return credentialId; }
    public void setCredentialId(String v) { credentialId = v; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String v) { requestHash = v; }
    public String getResult() { return result; }
    public void setResult(String v) { result = v; }
    public Long getCreatedAt() { return createdAt; }
    public void setCreatedAt(Long v) { createdAt = v; }
    public Long getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Long v) { expiresAt = v; }
}
