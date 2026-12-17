package com.yulinlin.data.mcp.tools.data;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolHandler;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import java.util.*;
import java.util.function.Function;

/**
 * 注册 data.sources、data.schema、data.query，以及配置了 write-groups 时的 data.execute。
 * 权限：data.schema / data.query 需要 {@code data:<group>:read}，data.execute 需要 {@code data:<group>:write}，
 * 由 {@link ToolDefinition.Builder#permissions} 按参数声明、调用前统一校验；data.sources 只列出调用方有读权限的组。
 */
public class DataTools implements ToolProvider {
    static final String GROUP_DESCRIPTION = "数据源组名，先用 data.sources 查看";

    /** 两类数据源的命令写法，供 data.query 和 mcp-tools-script 的 data.analyze 共用。 */
    public static final String COMMAND_GUIDE = """
            command 按数据源类型书写（类型见 data.sources）：
            - jdbc：一条 SQL。只能是 SELECT / WITH / EXPLAIN / SHOW；值用 #{名称} 占位，不要拼接，不支持 ${}。方言以 data.sources 返回的 database 为准。
            - elasticsearch：JSON 对象，必须且只能有一个操作键，值是索引（可逗号分隔或前缀通配 orders-*，不能用 * 或 _all）：
              {"search": "orders", "query": {...}, "_source": [...], "sort": [...], "size": 20} 每条命中一行（含 _id、_index、_score）；
              {"aggregate": "orders", "aggs": {...}} 一行 {total, aggregations}；{"count": "orders", "query": {...}} 一行 {count}。
              其余内容就是 ES 请求体。参数写成值恰好为 "#{名称}" 的字符串，例如 {"term": {"status": "#{status}"}}。Elasticsearch 只读。
            """;

    private final DataService data;
    private final DataAccess access;
    private final ObjectMapper json;

    public DataTools(DataService data, DataAccess access, ObjectMapper json) {
        this.data = data;
        this.access = access;
        this.json = json;
    }

    public static Map<String, Object> paramsSchema() {
        return Map.of("type", "object",
                "description", "参数，键为 #{名称} 中的名称。SQL 参数只能是字符串、数字、布尔、null 或由它们组成的数组（用于 IN (#{ids})）；"
                        + "ES 命令的参数还可以是对象。日期请传字符串，必要时在 SQL 中显式转换，例如 PostgreSQL 写 cast(#{from} as timestamp)。");
    }

    /** 只讲当前令牌能用的数据工具；一个都不可见时不补充说明。 */
    @Override
    public String instructions(Set<String> visible) {
        if (visible.stream().noneMatch(t -> t.startsWith("data.") && !t.equals("data.analyze"))) return null;
        var text = new StringBuilder("数据工具：先调用 data.sources 查看你有权限的数据源、类型和数据库方言，再用 data.schema 确认表 / 索引和字段含义，不要猜测；"
                + "data.query 结果 truncated=true 时改用聚合或加条件，不要基于截断的数据下结论。"
                + "表结构也可以作为资源读取：data://{group}/schema（表清单）、data://{group}/schema/{table}（字段）。");
        if (visible.contains("data.execute"))
            text.append("修改数据时先 dryRun=true 预演，把影响行数告诉用户并确认，再 dryRun=false 并带上 expectAffectedRows 正式执行（完整步骤见提示词 data.safe_modify）。");
        return text.toString();
    }

    @Override
    public Collection<ToolDefinition> tools() {
        var tools = new ArrayList<ToolDefinition>();

        tools.add(define("data.sources", """
                列出你有读权限的数据源：group（组名）、type（jdbc / elasticsearch）、writable（是否可写：数据源允许写入且你有写权限，只有 JDBC 可写），\
                JDBC 另有 database（数据库产品和版本，决定 SQL 方言）。其他数据工具的 group 参数取自这里。""", true,
                props(), List.of(), args -> List.of(),
                (ctx, a) -> data.describeSources(g -> access.canRead(ctx.subject(), g, true), g -> canWrite(ctx, g))));

        tools.add(define("data.schema", """
                查看数据结构。不传 table 时列出全部表和视图（JDBC，含注释）/ 索引（Elasticsearch）；\
                传 table 时返回名称包含该文字的对象（最多 20 个）的字段：JDBC 为列名、类型、可空、注释和主键，ES 为映射中的字段路径和类型。\
                写查询前先确认名称和字段含义，不要猜测。需要该数据源组的读权限。""", true,
                props("group", Map.of("type", "string", "minLength", 1, "description", GROUP_DESCRIPTION),
                        "table", Map.of("type", "string", "maxLength", 128, "description", "可选，表 / 索引 / 集合名的一部分，不区分大小写")),
                List.of("group"), args -> List.of(DataAccess.read(args.path("group").asText())),
                (ctx, a) -> data.schema(text(a, "group"), text(a, "table"))));

        tools.add(define("data.query", """
                执行一条只读查询，返回 columns、rows（每行是 {字段: 值}）、truncated。需要该数据源组的读权限。
                %s
                最多返回 %d 行，超出时 truncated=true，此时请改用聚合（GROUP BY / aggs）或加过滤条件，不要基于截断的数据下结论。\
                数据量大或需要多步计算时，如果有 data.analyze 工具，请用它在服务端完成计算。
                值：日期时间为字符串（JDBC 为 yyyy-MM-dd HH:mm:ss），超出 JS 安全精度的整数和高精度小数为字符串，二进制只返回长度，ES 保留嵌套对象和数组。"""
                        .formatted(COMMAND_GUIDE, data.maxRows()), true,
                props("group", Map.of("type", "string", "minLength", 1, "description", GROUP_DESCRIPTION),
                        "command", Map.of("type", List.of("string", "object"),
                                "description", "jdbc 为 SQL 字符串；elasticsearch 为 JSON 对象（也可以是 JSON 字符串）"),
                        "params", paramsSchema(),
                        "maxRows", Map.of("type", "integer", "minimum", 1, "maximum", data.maxRows(), "default", data.maxRows(),
                                "description", "最多返回的行数，默认也是上限 " + data.maxRows())),
                List.of("group", "command"), args -> List.of(DataAccess.read(args.path("group").asText())),
                (ctx, a) -> data.query(text(a, "group"), command(a.get("command")), params(a.get("params"), "params"),
                        a.path("maxRows").isInt() ? a.get("maxRows").asInt() : data.maxRows())));

        if (data.writeEnabled()) tools.add(execute());
        return tools;
    }

    private ToolDefinition execute() {
        var statement = new LinkedHashMap<String, Object>();
        statement.put("sql", Map.of("type", "string", "minLength", 1, "maxLength", 100_000, "description", "单条语句，用 #{名称} 引用参数"));
        statement.put("params", paramsSchema());
        var properties = props("group", Map.of("type", "string", "minLength", 1, "description", "可写的数据源组名（data.sources 中 writable=true）"),
                "statements", Map.of("type", "array", "minItems", 1, "maxItems", DataService.MAX_STATEMENTS, "description", "按顺序执行的语句",
                        "items", Map.of("type", "object", "additionalProperties", false, "required", List.of("sql"), "properties", statement)),
                "dryRun", Map.of("type", "boolean", "description", "true：执行后回滚，只看影响行数；false：正式执行并提交"),
                "expectAffectedRows", Map.of("type", "integer", "minimum", -1,
                        "description", "dryRun=false 时必填：预演得到的写语句影响行数合计；-1 表示无法预估（需用户同意）"));
        String idempotency;
        if (data.requestIdSupported()) {
            properties.put("requestId", Map.of("type", "string", "pattern", "^" + DataService.REQUEST_ID_PATTERN + "$",
                    "description", "可选幂等编号；同一编号重复提交会直接返回首次结果（replayed=true），不会重复执行"));
            idempotency = "建议正式执行时带上 requestId，网络重试时同一编号不会重复执行。";
        } else {
            idempotency = "本服务不支持 requestId 幂等：正式执行失败或超时后，先用 data.query 核对数据再决定是否重试。";
        }
        return define("data.execute", """
                在可写的 JDBC 数据源（data.sources 中 writable=true）上，用同一个事务按顺序执行一条或多条 SQL，任何一条失败都整体回滚。\
                写语句返回 affectedRows，查询语句返回 rows（能看到本事务之前的写入）。需要该数据源组的写权限。
                只允许 INSERT / UPDATE / DELETE / MERGE 和查询；UPDATE、DELETE 必须带 WHERE；DDL、事务控制一律拒绝；值用 #{名称} 占位。
                必须：先 dryRun=true 预演（执行后回滚，totalAffectedRows 是实际影响行数），把行数告诉用户并得到确认，\
                再 dryRun=false 正式执行并填 expectAffectedRows（不一致会回滚报错）；-1 只能在用户同意后用于无法预演的情况。\
                完整步骤见提示词 data.safe_modify。""" + idempotency, false,
                properties, List.of("group", "statements", "dryRun"), args -> List.of(DataAccess.write(args.path("group").asText())),
                (ctx, a) -> data.execute(ctx, text(a, "group"), statements(a.get("statements")), a.get("dryRun").asBoolean(),
                        a.hasNonNull("expectAffectedRows") ? a.get("expectAffectedRows").asLong() : null, text(a, "requestId")));
    }

    private boolean canWrite(McpCallContext context, String group) {
        try { return access.allowed(context.subject(), DataAccess.write(group), false); }
        catch (IllegalArgumentException invalidGroupName) { return false; }
    }

    private ToolDefinition define(String name, String description, boolean readOnly, Map<String, Object> props, List<String> required,
                                  Function<JsonNode, List<Permission>> permissions, Handler handler) {
        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("properties", props);
        schema.put("required", required);
        schema.put("additionalProperties", false);
        return ToolDefinition.builder(name).description(description).readOnly(readOnly)
                .inputSchema(json.valueToTree(schema))
                .permissions(permissions)
                .auditFields(DataAuditFields::of)
                .handler(handler)
                .build();
    }

    /** 参数已通过 JSON Schema 校验，input 就是参数对象。 */
    @FunctionalInterface
    interface Handler extends ToolHandler {
        Object call(McpCallContext context, JsonNode args) throws Exception;
        @Override default Object execute(McpCallContext context, Object input) throws Exception { return call(context, (JsonNode) input); }
    }

    static Map<String, Object> props(Object... pairs) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    static String text(JsonNode args, String name) {
        var v = args.get(name);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    /** params 对象 → Map；不合法时报告字段路径。 */
    static Map<String, Object> params(JsonNode node, String path) {
        try { return DataValues.params(node); }
        catch (IllegalArgumentException e) { throw DataService.field(path, e.getMessage()); }
    }

    /** 字符串原样（SQL 或 JSON 文本），对象保留为 JsonNode，由服务按数据源类型处理。 */
    private static Object command(JsonNode node) {
        if (node == null || node.isNull()) throw DataService.field("command", "command 不能为空");
        return node.isTextual() ? node.asText() : node;
    }

    private static List<DataService.Statement> statements(JsonNode node) {
        var list = new ArrayList<DataService.Statement>();
        int i = 0;
        for (JsonNode item : node) {
            list.add(new DataService.Statement(item.get("sql").asText(), params(item.get("params"), "statements[" + i + "].params")));
            i++;
        }
        return list;
    }
}
