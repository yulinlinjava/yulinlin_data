package com.yulinlin.mcp.tools.data;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/**
 * 数据工具（data.*）写进审计 target 的字段：数据源组、命令（或脚本）开头、预演和预期行数。参数值（params）不记录。
 * 各工具通过 ToolDefinition.auditFields(args) 使用，作用同注解工具的 {@code @McpAudit}。
 */
public final class DataAuditFields {
    private static final int MAX_CHARS = 500;

    private DataAuditFields() { }

    public static Map<String, String> of(JsonNode args) {
        if (args == null || !args.isObject()) return Map.of();
        var target = new LinkedHashMap<String, String>();
        put(target, "group", args.path("group"));
        put(target, "groups", args.path("groups"));
        put(target, "writeGroup", args.path("writeGroup"));
        put(target, "dryRun", args.path("dryRun"));
        put(target, "expectAffectedRows", args.path("expectAffectedRows"));
        put(target, "requestId", args.path("requestId"));
        put(target, "table", args.path("table"));
        put(target, "command", args.path("command"));
        put(target, "script", args.path("script"));
        var statements = args.path("statements");
        if (statements.isArray()) {
            target.put("statements", String.valueOf(statements.size()));
            for (int i = 0; i < Math.min(statements.size(), 8); i++) put(target, "sql" + i, statements.get(i).path("sql"));
        }
        return target;
    }

    private static void put(Map<String, String> target, String key, JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return;
        String text = value.isTextual() ? value.asText() : value.toString();
        target.put(key, text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) + "…" : text);
    }
}
