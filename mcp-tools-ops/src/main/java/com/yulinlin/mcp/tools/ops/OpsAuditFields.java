package com.yulinlin.mcp.tools.ops;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 运维工具写入审计 target 的字段（取代 mcp-ops 的 OpsAuditTargets）。运维最需要回答“谁、在哪台机器、执行了什么”：
 * 所有运维工具记录 instance；command_execute 记录命令原文（单个值最多 512 字符）、工作目录、超时和 requestId。
 * 命令里不要写明文密码；确实不能落审计时关闭 {@code yulinlin.mcp.tools.ops.command.audit-command}，只记录命令长度。
 */
public final class OpsAuditFields {
    static final int MAX_VALUE = 512;
    private final String instanceId;
    private final boolean auditCommand;

    public OpsAuditFields(String instanceId, boolean auditCommand) {
        this.instanceId = instanceId;
        this.auditCommand = auditCommand;
    }

    public Map<String, String> of(String tool, JsonNode args) {
        var target = new LinkedHashMap<String, String>();
        target.put("instance", instanceId);
        if (args == null) return target;
        switch (tool) {
            case "command_execute" -> {
                String command = args.path("command").asText("");
                if (auditCommand) target.put("command", limit(command));
                else target.put("commandLength", String.valueOf(command.length()));
                put(target, "cwd", args.path("cwd"));
                put(target, "timeoutSeconds", args.path("timeoutSeconds"));
                put(target, "requestId", args.path("requestId"));
            }
            case "task_get", "task_output", "task_cancel" -> put(target, "taskId", args.path("id"));
            case "process_stop" -> {
                put(target, "pid", args.path("pid"));
                put(target, "force", args.path("force"));
            }
            default -> { }
        }
        return target;
    }

    private static void put(Map<String, String> target, String key, JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return;
        target.put(key, limit(value.isTextual() ? value.asText() : value.toString()));
    }

    private static String limit(String value) { return value.length() <= MAX_VALUE ? value : value.substring(0, MAX_VALUE); }
}
