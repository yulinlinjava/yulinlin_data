package com.yulinlin.data.mcp.api.audit;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.List;

/**
 * 可选的审计查询 SPI。框架默认只把审计写到日志（见 mcp-server 的 LogAuditSink），不落库也不提供查询；
 * 应用把审计写进自己的存储（ELK、数据库……）并提供本接口的实现后，管理端才注册审计列表和令牌用量接口。
 */
@McpSpi
public interface AuditQuery {
    List<AuditRecord> list(AuditCriteria criteria);
}
