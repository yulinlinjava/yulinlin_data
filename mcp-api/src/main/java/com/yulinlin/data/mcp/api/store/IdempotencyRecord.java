package com.yulinlin.data.mcp.api.store;

/**
 * 写工具幂等记录。
 *
 * @param requestHash 参数摘要；同一 key 不同参数视为冲突
 * @param result      完成后保存的结果 JSON，进行中为 null
 */
public record IdempotencyRecord(String key, String tool, String credentialId, String requestHash, String result,
                                long createdAt, long expiresAt) { }
