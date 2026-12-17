package com.yulinlin.data.mcp.tools.script;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.FieldError;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolHandler;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.tools.data.DataAccess;
import com.yulinlin.data.mcp.tools.data.DataAuditFields;
import com.yulinlin.data.mcp.tools.data.DataService;
import com.yulinlin.data.mcp.tools.data.DataTools;
import java.util.*;

/**
 * data.analyze：在服务端沙箱里执行 JavaScript，查询（JDBC / Elasticsearch）、加工（可选写入 JDBC）后只把结果返回给 AI。
 * 脚本要访问的数据源组必须在参数 groups 中声明，逐个要求 {@code data:<group>:read}；带 writeGroup 写入时另需
 * {@code data:<writeGroup>:read} 和 {@code data:<writeGroup>:write}。脚本访问未声明的组会报错。
 */
public class AnalyzeTool implements ToolProvider {
    public static final String NAME = "data.analyze";
    static final int MAX_GROUPS = 20;
    private final DataService data;
    private final ScriptSandbox sandbox;
    private final ScriptToolsProperties properties;
    private final ObjectMapper json;

    public AnalyzeTool(DataService data, ScriptSandbox sandbox, ScriptToolsProperties properties, ObjectMapper json) {
        this.data = data;
        this.sandbox = sandbox;
        this.properties = properties;
        this.json = json;
    }

    @Override
    public Collection<ToolDefinition> tools() {
        boolean writable = data.writeEnabled();
        var props = new LinkedHashMap<String, Object>();
        props.put("script", Map.of("type", "string", "minLength", 1, "maxLength", ScriptSandbox.MAX_SCRIPT_CHARS,
                "description", "JavaScript（ES2023）脚本正文，最后用 return 返回结果"));
        props.put("groups", Map.of("type", "array", "minItems", 1, "maxItems", MAX_GROUPS, "uniqueItems", true,
                "items", Map.of("type", "string", "minLength", 1),
                "description", "脚本要读取的数据源组（data.sources 中的 group），需要每个组的读权限；脚本只能访问这里声明的组（以及 writeGroup）"));
        if (writable) {
            props.put("writeGroup", Map.of("type", "string", "minLength", 1,
                    "description", "要写入的数据源组（data.sources 中 writable=true）。不传就是纯分析，脚本里不能调用 execute；"
                            + "传了则整个脚本在该组的一个事务里执行，需要该组的写权限"));
            props.put("dryRun", Map.of("type", "boolean",
                    "description", "传了 writeGroup 时必填。true：执行完回滚，只看结果和影响行数；false：正式提交"));
            props.put("expectAffectedRows", Map.of("type", "integer", "minimum", -1,
                    "description", "dryRun=false 时必填：预演得到的 totalAffectedRows；-1 表示无法预估（需用户同意）"));
            if (data.requestIdSupported())
                props.put("requestId", Map.of("type", "string", "pattern", "^" + DataService.REQUEST_ID_PATTERN + "$",
                        "description", "可选幂等编号；正式执行时同一编号重复提交直接返回首次结果"));
        }
        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("properties", props);
        schema.put("required", List.of("script", "groups"));
        schema.put("additionalProperties", false);
        return List.of(ToolDefinition.builder(NAME).description(description(writable)).readOnly(!writable)
                .inputSchema(json.valueToTree(schema))
                .permissions(AnalyzeTool::permissions)
                .auditFields(DataAuditFields::of)
                .handler((ToolHandler) (context, input) -> call(context, (JsonNode) input))
                .build());
    }

    /** 声明的每个读组 {@code data:<g>:read}；writeGroup 另需读和写。 */
    static List<Permission> permissions(JsonNode args) {
        var result = new ArrayList<Permission>();
        for (var group : args.path("groups")) result.add(DataAccess.read(group.asText()));
        String writeGroup = text(args, "writeGroup");
        if (writeGroup != null) {
            result.add(DataAccess.read(writeGroup));
            result.add(DataAccess.write(writeGroup));
        }
        return result;
    }

    @Override
    public String instructions(Set<String> visible) {
        if (!visible.contains(NAME)) return null;
        return "数据量大或需要跨表、跨数据源多步计算时，用 data.analyze 在服务端执行 JavaScript，只把结论返回，不要把大量原始行拉回来自己算；"
                + "脚本用到的数据源组要写进 groups。";
    }

    private Object call(McpCallContext context, JsonNode args) {
        var groups = new LinkedHashSet<String>();
        for (var group : args.path("groups")) groups.add(group.asText());
        String writeGroup = text(args, "writeGroup");
        boolean dryRun = false;
        Long expect = args.hasNonNull("expectAffectedRows") ? args.get("expectAffectedRows").asLong() : null;
        String requestId = text(args, "requestId");
        if (writeGroup != null) {
            if (!args.hasNonNull("dryRun"))
                throw McpToolException.invalidArgument("传了 writeGroup 时必须明确 dryRun：先 true 预演，再 false 正式执行",
                        List.of(new FieldError("dryRun", "传了 writeGroup 时必填")));
            dryRun = args.get("dryRun").asBoolean();
        }
        String script = args.get("script").asText();
        long timeout = data.timeoutSeconds() * 1000L;
        return data.script(context, groups, writeGroup, dryRun, expect, requestId, script, properties.getRowBudget(), scope -> {
            var output = sandbox.run(script, scope, timeout);
            var result = new LinkedHashMap<String, Object>();
            result.put("result", output.result());
            result.put("logs", output.logs());
            return result;
        });
    }

    private static String text(JsonNode args, String name) {
        var v = args.get(name);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    private String description(boolean writable) {
        String write = !writable ? "" : """

                写入（传 writeGroup，需要该组的写权限，只支持 JDBC）：
                - execute(group, sql, params) 返回影响行数，group 必须等于 writeGroup；整个脚本在一个事务里，任何未捕获的错误都会整体回滚。
                - 读 writeGroup 能看到本次已执行的写入；Elasticsearch 没有事务，直接查询。写事务里允许 SELECT ... FOR UPDATE。
                - 流程：先 dryRun=true 预演（执行后回滚，返回 totalAffectedRows），告诉用户并确认；再 dryRun=false 正式执行，expectAffectedRows 填预演的行数，不一致会回滚。
                - 更新时在 WHERE 中带上读出时的旧值（如 and level = #{from}），防止读出后数据被他人修改。
                - throw new Error('原因') 可以主动放弃并回滚。
                """;
        return """
                在服务端 JavaScript 沙箱里查询并加工数据，只把 return 的结果返回给你。原始数据量大、需要跨表或跨数据源关联、分组排名、去重或精确计算时使用，比把大量行拉回来自己算更准确。
                脚本要读取的数据源组必须写进参数 groups（需要每个组的读权限），脚本访问未声明的组会报错。
                可用函数：
                - query(group, command, params) 返回行数组 [{字段: 值}]
                - queryOne(group, command, params) 返回一行或 null，多于一行报错
                - log(...args) 记录调试信息，随结果返回（最多 100 行）
                %s
                JS 里 Elasticsearch 的 command 直接写对象即可。值的类型：数字是数字，JDBC 日期时间是 'yyyy-MM-dd HH:mm:ss' 字符串，NULL 是 null，超出精度的大整数是字符串。金额精确汇总请在 SQL / 聚合里做。
                没有 require、import、网络、文件、定时器，也不能访问 Java。
                限制：总时长 %d 秒；所有查询合计最多读取 %d 行（超出报错，请先过滤或聚合）；return 的结果序列化后最多 1 MB。
                """.formatted(DataTools.COMMAND_GUIDE, data.timeoutSeconds(), properties.getRowBudget()) + write + """

                返回：{result: 脚本返回值, logs, queries, elapsedMs}，写入时另有 dryRun、committed、totalAffectedRows。""";
    }
}
