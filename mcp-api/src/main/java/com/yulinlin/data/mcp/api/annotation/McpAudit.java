package com.yulinlin.data.mcp.api.annotation;

import com.yulinlin.data.mcp.api.McpSpi;

import java.lang.annotation.*;

/**
 * 写进审计 target 的参数字段（JSON Pointer，例如 {@code /order_id}）。只列出可以公开展示的标识，
 * 不要记录命令原文、文件内容、令牌等敏感数据。未声明时审计不记录任何参数。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@McpSpi
public @interface McpAudit {
    String[] fields();
}
