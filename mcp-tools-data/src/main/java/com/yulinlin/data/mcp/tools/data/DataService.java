package com.yulinlin.data.mcp.tools.data;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.cache.CacheRegistry;
import com.yulinlin.data.core.node.CommandNode;
import com.yulinlin.data.core.parse.ParseType;
import com.yulinlin.data.core.request.ExecuteRequest;
import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.request.TypedRow;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.FieldError;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * AI 读写业务数据的执行引擎。所有操作都走框架的 {@link RouteSession} 和原生命令 {@link CommandNode}，
 * 与业务代码使用同一套数据源、路由、过滤器、执行日志和编解码：
 * <ul>
 *   <li>JDBC 读：在 {@code RouteSession.transaction(…, 超时)} 中执行，结束时一律回滚；
 *       结果类型为 {@link TypedRow}，保留数字、日期等原始类型和 NULL 列；{@code CommandNode.maxRows} 在驱动层限制读取行数。</li>
 *   <li>Elasticsearch 读（只读）：原生只读命令，不参与事务；条数上限和服务端超时写进命令里（见 {@link CommandGuard}）。</li>
 *   <li>写（仅 JDBC）：一个带超时的框架事务，预演（dryRun）或影响行数与 expectAffectedRows 不符时回滚，否则提交。</li>
 *   <li>写事务进行中读取其他 JDBC 数据源时，该数据源登记到同一个框架事务（多数据源事务）；Elasticsearch 没有事务，直接执行。</li>
 * </ul>
 * 本类只校验"数据源组是否在配置上限内"；调用方对组的权限（{@code data:<group>:read|write}）由工具声明、调用前统一校验。
 * 参数错误抛带字段路径的 {@link McpToolException#invalidArgument}。
 */
public class DataService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(DataService.class);
    /** 返回给 AI 的单元格最长字符数。 */
    static final int MAX_CELL_CHARS = 2000;
    /** 沙箱脚本内部的单元格最长字符数（数据不直接返回给 AI）。 */
    static final int SCRIPT_CELL_CHARS = 65_536;
    public static final int MAX_STATEMENTS = 100;
    public static final String REQUEST_ID_PATTERN = "[A-Za-z0-9_.:-]{1,128}";

    private final DataToolsProperties properties;
    private final ObjectMapper json;
    private final Supplier<CacheRegistry> caches;
    private final IdempotencyStore idempotency;
    private final Semaphore slots;
    private volatile Map<String, Source> sources;
    private final Map<String, String> products = new ConcurrentHashMap<>();

    /**
     * @param caches      写入提交后清理 ORM 查询缓存；可以为 null
     * @param idempotency requestId 幂等记录；为 null 时不支持 requestId
     */
    public DataService(DataToolsProperties properties, ObjectMapper json, Supplier<CacheRegistry> caches, IdempotencyStore idempotency) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.json = Objects.requireNonNull(json, "json");
        this.caches = caches == null ? () -> null : caches;
        this.idempotency = idempotency;
        this.slots = new Semaphore(properties.getMaxConcurrency());
    }

    // ------------------------------------------------------------------ 配置与数据源

    /** 开放给 AI 的数据源（配置上限）。writable 只可能是 JDBC。 */
    public record Source(String group, DataKind kind, boolean writable) { }

    /** 配置了 write-groups 时注册 data.execute；不需要访问数据源，工具注册阶段即可调用。 */
    public boolean writeEnabled() { return !properties.getWriteGroups().isEmpty(); }

    /** 有 IdempotencyStore 时才支持 requestId。 */
    public boolean requestIdSupported() { return idempotency != null; }

    public int maxRows() { return properties.getMaxRows(); }

    public int timeoutSeconds() { return properties.timeoutSeconds(); }

    /** 启动时解析一次，配置的数据源组不存在或类型不支持时启动失败。 */
    public void initialize() { sources(); }

    /** 第一次使用时按配置和项目实际注册的数据源解析，之后缓存。 */
    public Map<String, Source> sources() {
        var resolved = sources;
        if (resolved != null) return resolved;
        synchronized (this) {
            if (sources == null) sources = resolve();
            return sources;
        }
    }

    private Map<String, Source> resolve() {
        RouteSession route = SessionUtil.route();
        if (route == null) throw new IllegalStateException("MCP 数据工具需要先初始化 ORM 数据源");
        var known = new TreeSet<>(route.loadBalanceList());
        var write = new LinkedHashSet<>(properties.getWriteGroups());
        boolean all = properties.getGroups().contains("*");
        var wanted = new LinkedHashSet<String>();
        if (all) wanted.addAll(known);
        properties.getGroups().stream().filter(g -> !g.equals("*")).forEach(wanted::add);
        wanted.addAll(write);
        var result = new LinkedHashMap<String, Source>();
        for (String group : wanted) {
            boolean explicit = !all || properties.getGroups().contains(group) || write.contains(group);
            if (!known.contains(group))
                throw new IllegalStateException("yulinlin.mcp.tools.data 中的数据源组不存在: " + group + "，项目中的数据源组: " + known);
            DataKind kind = DataKind.of(route.session(group));
            if (kind == null) {
                if (explicit) throw new IllegalStateException("数据源组 " + group + " 的类型不受 MCP 数据工具支持（支持 JDBC、Elasticsearch）");
                continue;
            }
            if (write.contains(group) && kind != DataKind.JDBC)
                throw new IllegalStateException("yulinlin.mcp.tools.data.write-groups 只支持 JDBC 数据源，" + group + " 是 " + kind.label());
            result.put(group, new Source(group, kind, write.contains(group)));
        }
        return Collections.unmodifiableMap(result);
    }

    /** 按配置上限查找数据源；path 是参数名，用于字段级错误。 */
    Source source(String group, boolean write, String path) {
        var all = sources();
        var source = group == null ? null : all.get(group);
        if (source == null)
            throw field(path, "未开放的数据源组: " + group + "，可用: " + all.keySet() + "（data.sources 可查看类型和权限）");
        if (write && !source.writable())
            throw field(path, "数据源组 " + group + " 不允许写入，可写的数据源组: "
                    + all.values().stream().filter(Source::writable).map(Source::group).toList());
        return source;
    }

    static McpToolException field(String path, String reason) {
        return McpToolException.invalidArgument(reason, List.of(new FieldError(path, reason)));
    }

    // ------------------------------------------------------------------ data.sources / data.schema

    /** readable：当前调用方是否有该组的读权限；没有读权限的组不出现在结果里。 */
    public Map<String, Object> describeSources(Predicate<String> readable, Predicate<String> writable) {
        var list = new ArrayList<Map<String, Object>>();
        for (var s : sources().values()) {
            if (!readable.test(s.group())) continue;
            var m = new LinkedHashMap<String, Object>();
            m.put("group", s.group());
            m.put("type", s.kind().label());
            m.put("writable", s.writable() && writable.test(s.group()));
            if (s.kind() == DataKind.JDBC) m.put("database", product(s.group()));
            list.add(m);
        }
        var out = new LinkedHashMap<String, Object>();
        out.put("sources", list);
        out.put("maxRows", maxRows());
        out.put("timeoutSeconds", timeoutSeconds());
        return out;
    }

    private String product(String group) {
        return products.computeIfAbsent(group, g -> {
            try { return JdbcMetadata.product(g); }
            catch (RuntimeException e) { log.warn("读取数据库产品名失败 group={}", g, e); return "unknown"; }
        });
    }

    /** 不传 table 列出表 / 索引；传了返回名称包含它的对象（最多 20 个）的字段。 */
    public Map<String, Object> schema(String group, String table) {
        var source = source(group, false, "group");
        return guarded(() -> {
            var out = new LinkedHashMap<String, Object>();
            out.put("group", group);
            out.put("type", source.kind().label());
            out.putAll(switch (source.kind()) {
                case JDBC -> translate(() -> JdbcMetadata.schema(group, table));
                case ELASTICSEARCH -> esSchema(group, table);
            });
            return out;
        });
    }

    private Map<String, Object> esSchema(String group, String table) {
        var rows = nativeRows(group, "{\"mapping\": \"*\"}", Map.of());
        var out = new LinkedHashMap<String, Object>();
        String needle = table == null || table.isBlank() ? null : table.strip().toLowerCase(Locale.ROOT);
        var indices = new ArrayList<Map<String, Object>>();
        for (var row : rows) {
            String index = String.valueOf(row.get("index"));
            if (needle != null && !index.toLowerCase(Locale.ROOT).contains(needle)) continue;
            var fields = new LinkedHashMap<String, Object>();
            if (row.get("mappings") instanceof Map<?, ?> mappings) flattenMapping(mappings.get("properties"), "", fields);
            var m = new LinkedHashMap<String, Object>();
            m.put("name", index);
            if (needle == null) m.put("fieldCount", fields.size());
            else m.put("fields", fields);
            indices.add(m);
            if (needle != null && indices.size() >= 20) break;
            if (indices.size() >= 1000) break;
        }
        out.put("indices", indices);
        if (needle == null) out.put("hint", "传入 table 参数（索引名的一部分）查看字段和类型");
        else if (indices.isEmpty()) out.put("hint", "没有名称包含 " + table + " 的索引，不传 table 可查看全部索引");
        return out;
    }

    private static void flattenMapping(Object properties, String prefix, Map<String, Object> out) {
        if (!(properties instanceof Map<?, ?> props)) return;
        for (var e : props.entrySet()) {
            if (out.size() >= 2000) return;
            String path = prefix + e.getKey();
            if (!(e.getValue() instanceof Map<?, ?> field)) continue;
            Object type = field.get("type");
            if (type != null) out.put(path, type);
            else if (field.containsKey("properties")) out.put(path, "object");
            flattenMapping(field.get("properties"), path + ".", out);
            if (field.get("fields") instanceof Map<?, ?> multi)
                for (var m : multi.entrySet())
                    if (m.getValue() instanceof Map<?, ?> sub && sub.get("type") != null) out.put(path + "." + m.getKey(), sub.get("type"));
        }
    }

    // ------------------------------------------------------------------ data.query

    public record QueryResult(List<String> columns, List<Map<String, Object>> rows, boolean truncated) { }

    /** data.query：单条只读查询（SQL 或 Elasticsearch 命令），超过 maxRows 截断并标记。 */
    public Map<String, Object> query(String group, Object command, Map<String, Object> params, int maxRows) {
        var source = source(group, false, "group");
        if (source.kind() == DataKind.JDBC) {
            if (!(command instanceof String sql)) throw field("command", "JDBC 数据源的 command 是一条 SQL 字符串");
            checkSql(sql, false, "command", "params", params);
        } else {
            try { CommandGuard.parse(json, command); }
            catch (IllegalArgumentException e) { throw field("command", e.getMessage()); }
        }
        int limit = Math.max(1, Math.min(maxRows, maxRows()));
        return guarded(() -> {
            long start = System.currentTimeMillis();
            var call = new Call(null, null, deadline(), Limits.forTool(limit));
            var result = call.read(group, command, params);
            var out = new LinkedHashMap<String, Object>();
            out.put("group", group);
            out.put("type", source.kind().label());
            out.put("columns", result.columns());
            out.put("rows", result.rows());
            out.put("rowCount", result.rows().size());
            out.put("truncated", result.truncated());
            out.put("elapsedMs", System.currentTimeMillis() - start);
            return out;
        });
    }

    /** 执行前的静态检查：语句类型、危险写法、占位符写法指向 sqlPath，参数缺失 / 多余 / 类型问题指向 paramsPath。 */
    private static SqlGuard.Kind checkSql(String sql, boolean inWriteTransaction, String sqlPath, String paramsPath, Map<String, Object> params) {
        SqlGuard.Kind kind;
        try { kind = SqlGuard.check(sql, inWriteTransaction); }
        catch (IllegalArgumentException e) { throw field(sqlPath, e.getMessage()); }
        if (!inWriteTransaction && kind == SqlGuard.Kind.WRITE) throw field(sqlPath, "查询里不能执行写语句");
        try { SqlText.bind(sql, params); }
        catch (SqlText.ParamException e) { throw field(paramsPath, e.getMessage()); }
        catch (IllegalArgumentException e) { throw field(sqlPath, e.getMessage()); }
        return kind;
    }

    // ------------------------------------------------------------------ data.execute

    public record Statement(String sql, Map<String, Object> params) { }

    /** data.execute：多条语句在同一事务中按顺序执行，SELECT 返回行，写语句返回影响行数。 */
    public Map<String, Object> execute(McpCallContext context, String group, List<Statement> statements,
                                       boolean dryRun, Long expect, String requestId) {
        source(group, true, "group");
        if (statements == null || statements.isEmpty()) throw field("statements", "statements 不能为空");
        if (statements.size() > MAX_STATEMENTS) throw field("statements", "一次最多 " + MAX_STATEMENTS + " 条语句");
        for (int i = 0; i < statements.size(); i++)
            checkSql(statements.get(i).sql(), true, "statements[" + i + "].sql", "statements[" + i + "].params", statements.get(i).params());
        String fingerprint = fingerprint("execute", group, statements, expect);
        return transaction(context, "data.execute", group, dryRun, expect, requestId, fingerprint, Limits.forTool(maxRows()), null, call -> {
            var results = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < statements.size(); i++) {
                var st = statements.get(i);
                var r = new LinkedHashMap<String, Object>();
                r.put("index", i);
                try {
                    if (SqlGuard.check(st.sql(), true) == SqlGuard.Kind.WRITE) {
                        r.put("type", "write");
                        r.put("affectedRows", call.write(group, st.sql(), st.params()));
                    } else {
                        var q = call.read(group, st.sql(), st.params());
                        r.put("type", "query");
                        r.put("columns", q.columns());
                        r.put("rows", q.rows());
                        r.put("truncated", q.truncated());
                    }
                } catch (IllegalArgumentException | McpToolException e) {
                    throw field("statements[" + i + "].sql", "第 " + i + " 条语句失败，整个事务已回滚: " + e.getMessage());
                }
                results.add(r);
            }
            return Map.of("results", results);
        });
    }

    /**
     * 供 mcp-tools-script 使用：脚本只能读 readGroups（以及 writeGroup）。writeGroup 为 null 时是纯分析，脚本只能查询；
     * 否则整个 body 在 writeGroup 的一个事务里执行，规则与 data.execute 相同。body 返回的 Map 会合并到结果中（例如 result、logs）。
     *
     * @param rowBudget 脚本内所有查询合计最多读取的行数
     */
    public Map<String, Object> script(McpCallContext context, Set<String> readGroups, String writeGroup, boolean dryRun, Long expect,
                                      String requestId, String scriptText, int rowBudget, Function<DataScope, Map<String, Object>> body) {
        var readable = new LinkedHashSet<String>();
        for (String g : readGroups) { source(g, false, "groups"); readable.add(g); }
        if (writeGroup == null) {
            if (expect != null) throw field("expectAffectedRows", "没有 writeGroup 时是只读分析，不需要 expectAffectedRows");
            if (requestId != null) throw field("requestId", "没有 writeGroup 时是只读分析，不需要 requestId");
            return guarded(() -> {
                long start = System.currentTimeMillis();
                var call = new Call(null, readable, deadline(), Limits.forScript(rowBudget));
                var out = new LinkedHashMap<String, Object>(body.apply(call.scope()));
                out.put("queries", call.queries);
                out.put("elapsedMs", System.currentTimeMillis() - start);
                return out;
            });
        }
        source(writeGroup, true, "writeGroup");
        readable.add(writeGroup);
        String fingerprint = fingerprint("script", writeGroup, readable, scriptText, expect);
        return transaction(context, "data.analyze", writeGroup, dryRun, expect, requestId, fingerprint, Limits.forScript(rowBudget), readable,
                call -> body.apply(call.scope()));
    }

    /** 预演或强制回滚：携带已经算好的结果穿过框架事务，让框架回滚。 */
    private static final class Rollback extends RuntimeException {
        final transient Object result;
        Rollback(Object result) { super(null, null, false, false); this.result = result; }
    }

    private Map<String, Object> transaction(McpCallContext context, String tool, String group, boolean dryRun, Long expect, String requestId,
                                            String fingerprint, Limits limits, Set<String> readable, Function<Call, Map<String, Object>> body) {
        if (!dryRun && expect == null)
            throw field("expectAffectedRows", "正式执行必须传 expectAffectedRows：先用 dryRun=true 预演，再传预演得到的影响行数；确实无法预估时传 -1");
        if (expect != null && expect < -1) throw field("expectAffectedRows", "expectAffectedRows 只能是 -1 或非负整数");
        if (requestId != null) {
            if (idempotency == null) throw field("requestId", "服务端没有配置 IdempotencyStore，不支持 requestId");
            if (!requestId.matches(REQUEST_ID_PATTERN)) throw field("requestId", "requestId 限 1–128 位字母、数字或 _.:-");
        }
        String key = !dryRun && requestId != null ? "data:" + digest(context.credentialId() + ":" + requestId) : null;
        if (key != null) {
            var replay = claim(key, tool, context.credentialId(), fingerprint);
            if (replay != null) return replay;
        }
        boolean committed = false;
        try {
            var out = guarded(() -> {
                long start = System.currentTimeMillis();
                var call = new Call(group, readable, deadline(), limits);
                Map<String, Object> result = inTransaction(call, () -> {
                    var r = new LinkedHashMap<String, Object>();
                    r.put("group", group);
                    r.put("dryRun", dryRun);
                    r.putAll(body.apply(call));
                    long total = call.affected;
                    if (!dryRun && expect != -1 && total != expect)
                        throw McpToolException.conflict("预期影响 " + expect + " 行，实际 " + total + " 行，已全部回滚。数据可能已变化，请重新预演确认");
                    r.put("committed", !dryRun);
                    r.put("totalAffectedRows", total);
                    if (dryRun) throw new Rollback(r);
                    return r;
                });
                if (expect != null) result.put("expectAffectedRows", expect);
                result.put("queries", call.queries);
                result.put("elapsedMs", System.currentTimeMillis() - start);
                if (!dryRun && expect == -1)
                    result.put("warning", "调用方未预估影响行数（expectAffectedRows=-1），实际影响 " + result.get("totalAffectedRows") + " 行");
                if (requestId != null) result.put("requestId", requestId);
                return result;
            });
            committed = !dryRun;
            if (committed) {
                long total = ((Number) out.get("totalAffectedRows")).longValue();
                log.info("MCP 数据写入已提交 tool={} credentialId={} group={} affected={} expect={} requestId={}",
                        tool, context.credentialId(), group, total, expect, requestId);
                if (total > 0) invalidateQueryCache();
            }
            if (key != null) finish(key, out);
            return out;
        } catch (RuntimeException | Error e) {
            if (key != null && !committed) release(key);
            throw e;
        }
    }

    /** 在框架事务中执行 body；Rollback 携带的结果在回滚后返回。 */
    @SuppressWarnings("unchecked")
    private <T> T inTransaction(Call call, Callable<T> body) {
        try {
            return translate(() -> route().transaction(body, call.remaining()));
        } catch (Rollback rollback) {
            return (T) rollback.result;
        }
    }

    // ------------------------------------------------------------------ 幂等（IdempotencyStore）

    /** 返回已完成的结果（重放）；返回 null 表示已占用编号，可以执行。 */
    private Map<String, Object> claim(String key, String tool, String credentialId, String fingerprint) {
        long now = System.currentTimeMillis();
        var record = new IdempotencyRecord(key, tool, credentialId, fingerprint, null, now, now + properties.getRequestIdRetention().toMillis());
        for (int attempt = 0; attempt < 2; attempt++) {
            if (idempotency.claim(record)) return null;
            var existing = idempotency.find(key);
            if (existing == null) continue; // 刚好过期被清理：再试一次
            if (!fingerprint.equals(existing.requestHash()))
                throw McpToolException.conflict("requestId 已用于不同的语句或参数，请换一个编号");
            if (existing.result() == null)
                throw McpToolException.conflict("同一 requestId 正在执行，或上次提交后结果未能保存；请先核对数据，再换编号重试");
            try {
                var replay = new LinkedHashMap<String, Object>(json.readValue(existing.result(), new TypeReference<Map<String, Object>>() { }));
                replay.put("replayed", true);
                return replay;
            } catch (Exception e) {
                throw McpToolException.conflict("requestId 的首次结果无法读取；请先核对数据，再换编号重试");
            }
        }
        throw McpToolException.conflict("同一 requestId 正在执行");
    }

    private void finish(String key, Map<String, Object> result) {
        try { idempotency.complete(key, json.writeValueAsString(result)); }
        catch (Exception e) { log.warn("MCP 数据写入幂等结果保存失败，同一 requestId 重试将被拒绝", e); }
    }

    private void release(String key) {
        try { idempotency.release(key); } catch (RuntimeException e) { log.warn("MCP 数据写入幂等编号释放失败", e); }
    }

    // ------------------------------------------------------------------ 执行细节

    private static RouteSession route() {
        RouteSession route = SessionUtil.route();
        if (route == null) throw new IllegalStateException("ORM 数据源尚未初始化");
        return route;
    }

    private long deadline() { return System.currentTimeMillis() + timeoutSeconds() * 1000L; }

    private <T> T guarded(Supplier<T> action) {
        if (!slots.tryAcquire()) throw McpToolException.rateLimited("数据工具并发调用过多，请稍后再试", 1000);
        try { return action.get(); }
        finally { slots.release(); }
    }

    /**
     * 把框架和驱动的异常转成给 AI 看的 IllegalArgumentException：超时、SQL 错误、解析错误等。
     * Rollback、McpToolException、IllegalArgumentException 和 Error 原样抛出。
     */
    private <T> T translate(Callable<T> action) {
        try {
            return action.call();
        } catch (Rollback | McpToolException | IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof McpToolException tool) throw tool;
                if (t instanceof java.sql.SQLTimeoutException || t instanceof TimeoutException)
                    throw new IllegalArgumentException("执行超时（" + timeoutSeconds() + " 秒），已回滚", e);
                if (t instanceof IllegalArgumentException iae && t != e) throw new IllegalArgumentException(iae.getMessage(), e);
                if (t instanceof java.sql.SQLException sql) throw new IllegalArgumentException("执行失败: " + sql.getMessage(), e);
            }
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new IllegalArgumentException("执行失败: " + message, e);
        }
    }

    /** JDBC 查询：框架原生 SQL，TypedRow 结果，驱动层最多读取 fetch 行。 */
    private List<TypedRow> jdbcRows(String group, SqlText.Bound bound, int fetch) {
        var command = new CommandNode<>(bound.sql(), bound.params(), ParseType.select).maxRows(fetch);
        QueryRequest<TypedRow> request = QueryRequest.newInstance(TypedRow.class, command).cache(false);
        request.setSession(group);
        return request.selectList();
    }

    /** 在一个带超时、最终回滚的框架事务中读取 JDBC 数据源。 */
    @SuppressWarnings("unchecked")
    private List<TypedRow> isolatedJdbcRows(String group, SqlText.Bound bound, int fetch, Duration timeout) {
        try {
            translate(() -> route().transaction(() -> { throw new Rollback(jdbcRows(group, bound, fetch)); }, timeout));
            throw new IllegalStateException("只读事务没有回滚");
        } catch (Rollback rollback) {
            return (List<TypedRow>) rollback.result;
        }
    }

    /** Elasticsearch 原生只读命令（已经过 CommandGuard 改写）。没有事务的数据源不登记到框架事务。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<Map<String, Object>> nativeRows(String group, String command, Map<String, Object> params) {
        return translate(() -> {
            QueryRequest<Map> request = QueryRequest.newInstance(Map.class, new CommandNode<>(command, params, ParseType.select)).cache(false);
            request.setSession(group);
            return (List) request.selectList();
        });
    }

    private void invalidateQueryCache() {
        try {
            var registry = caches.get();
            if (registry != null) registry.defaultCache().invalidateAll();
        } catch (RuntimeException e) {
            log.warn("MCP 数据写入后清理 ORM 查询缓存失败", e);
        }
    }

    record Limits(int maxRows, boolean truncate, long budget, int maxCellChars) {
        static Limits forTool(int maxRows) { return new Limits(maxRows, true, Long.MAX_VALUE, MAX_CELL_CHARS); }
        static Limits forScript(int budget) { return new Limits(budget, false, budget, SCRIPT_CELL_CHARS); }
    }

    /** 一次工具调用的执行状态：写数据源（可选）、可读的组（脚本）、截止时间、行数预算、影响行数统计。 */
    private final class Call {
        final String writeGroup;
        final Set<String> readable;
        final long deadline;
        final Limits limits;
        long rowsRead, affected;
        int queries;

        Call(String writeGroup, Set<String> readable, long deadline, Limits limits) {
            this.writeGroup = writeGroup;
            this.readable = readable;
            this.deadline = deadline;
            this.limits = limits;
        }

        Duration remaining() {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) throw new IllegalArgumentException("执行超时（" + timeoutSeconds() + " 秒），已回滚");
            return Duration.ofMillis(left);
        }

        /** 本次查询最多返回的行数：工具调用为 maxRows，脚本为剩余预算。 */
        private int cap() {
            long left = limits.budget() - rowsRead;
            if (left <= 0) throw new IllegalArgumentException("脚本内查询合计超过 " + limits.budget() + " 行，请先过滤或聚合");
            return (int) Math.min(limits.truncate() ? limits.maxRows() : left, Integer.MAX_VALUE - 1);
        }

        private void requireReadable(String group) {
            if (readable != null && !readable.contains(group))
                throw new IllegalArgumentException("脚本只能访问调用参数 groups 中声明的数据源组 " + readable + "，不能访问 " + group);
        }

        QueryResult read(String group, Object command, Map<String, Object> params) {
            requireReadable(group);
            var source = source(group, false, "groups");
            int cap = cap();
            queries++;
            List<? extends Map<String, Object>> rows;
            if (source.kind() == DataKind.JDBC) {
                if (!(command instanceof String sql)) throw new IllegalArgumentException("JDBC 数据源的 command 是一条 SQL 字符串");
                boolean inTx = group.equals(writeGroup);
                if (SqlGuard.check(sql, inTx) == SqlGuard.Kind.WRITE)
                    throw new IllegalArgumentException("查询里不能执行写语句" + (writeGroup == null ? "" : "，写入请用 execute"));
                var bound = SqlText.bind(sql, params);
                // 写事务进行中：任何 JDBC 组都登记到同一个框架事务（多数据源事务），能看到本事务的写入；否则用只读事务读完回滚
                if (route().isOpenTransaction()) rows = translate(() -> jdbcRows(group, bound, cap + 1));
                else rows = isolatedJdbcRows(group, bound, cap + 1, remaining());
            } else {
                ObjectNode parsed = CommandGuard.parse(json, command);
                long left = remaining().toMillis();
                parsed = CommandGuard.elasticsearch(parsed, cap + 1, (int) Math.max(1, left / 1000));
                rows = nativeRows(group, parsed.toString(), params == null ? Map.of() : params);
            }
            return collect(rows, cap);
        }

        private QueryResult collect(List<? extends Map<String, Object>> raw, int cap) {
            boolean truncated = false;
            if (raw.size() > cap) {
                if (!limits.truncate())
                    throw new IllegalArgumentException("脚本内查询合计超过 " + limits.budget() + " 行，请先过滤或聚合");
                truncated = true;
                raw = raw.subList(0, cap);
            }
            var columns = new LinkedHashSet<String>();
            var rows = new ArrayList<Map<String, Object>>(raw.size());
            for (var row : raw) {
                var out = new LinkedHashMap<String, Object>();
                for (var e : row.entrySet()) {
                    columns.add(e.getKey());
                    out.put(e.getKey(), DataValues.read(e.getValue(), limits.maxCellChars()));
                }
                rows.add(out);
            }
            rowsRead += rows.size();
            return new QueryResult(List.copyOf(columns), rows, truncated);
        }

        long write(String group, String sql, Map<String, Object> params) {
            if (writeGroup == null) throw new IllegalArgumentException("只读分析不能写入；需要写入时请在调用参数里声明 writeGroup");
            if (!writeGroup.equals(group))
                throw new IllegalArgumentException("一次调用只能写入 writeGroup（" + writeGroup + "），不能写 " + group);
            if (SqlGuard.check(sql, true) != SqlGuard.Kind.WRITE) throw new IllegalArgumentException("execute 只能执行写语句，查询请用 query");
            var bound = SqlText.bind(sql, params);
            remaining();
            Integer n = translate(() -> {
                ExecuteRequest<Object> request = ExecuteRequest.newInstance(bound.sql(), bound.params());
                request.setSession(group);
                return request.execute();
            });
            long count = n == null ? 0 : n;
            affected += count;
            queries++;
            return count;
        }

        DataScope scope() {
            return new DataScope() {
                public List<Map<String, Object>> query(String group, String command, Map<String, Object> params) { return read(group, command, params).rows(); }
                public Map<String, Object> queryOne(String group, String command, Map<String, Object> params) {
                    var rows = read(group, command, params).rows();
                    if (rows.size() > 1) throw new IllegalArgumentException("queryOne 期望最多一行，实际返回多行");
                    return rows.isEmpty() ? null : rows.getFirst();
                }
                public long execute(String group, String sql, Map<String, Object> params) { return write(group, sql, params); }
            };
        }
    }

    private String fingerprint(Object... parts) {
        try { return digest(json.writeValueAsString(parts)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String digest(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 32);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
