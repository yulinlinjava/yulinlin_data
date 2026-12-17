package com.yulinlin.data.mcp.api.audit;

/** 审计查询条件；null 表示不限。结果按 startedAt 倒序。 */
public record AuditCriteria(String credentialId, String accountId, String tool, Long from, Long to, int page, int size) {
    public AuditCriteria {
        if (page < 1 || page > 10000) throw new IllegalArgumentException("page 范围 1–10000");
        if (size < 1 || size > 200) throw new IllegalArgumentException("size 范围 1–200");
    }

    public static AuditCriteria page(int page, int size) { return new AuditCriteria(null, null, null, null, null, page, size); }

    public static AuditCriteria credential(String credentialId, int size) {
        return new AuditCriteria(credentialId, null, null, null, null, 1, size);
    }
}
