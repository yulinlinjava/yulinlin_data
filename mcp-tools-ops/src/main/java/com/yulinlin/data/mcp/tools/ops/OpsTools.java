package com.yulinlin.data.mcp.tools.ops;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.tool.ToolDefinition;
import com.yulinlin.data.mcp.api.tool.ToolHandler;
import com.yulinlin.data.mcp.api.tool.ToolProvider;
import com.yulinlin.data.mcp.tools.ops.process.ProcessControlService;
import com.yulinlin.data.mcp.tools.ops.process.ProcessOverviewService;
import com.yulinlin.data.mcp.tools.ops.task.CommandTask;
import com.yulinlin.data.mcp.tools.ops.task.CommandTasks;
import java.lang.management.ManagementFactory;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Function;

/**
 * 运维工具：server_info、command_execute、task_list / task_get / task_output / task_cancel、process_list、process_stop。
 * 只注册开关已开启的部分（服务为 null 表示未开启）。权限见 {@link OpsAccess}。
 */
public class OpsTools implements ToolProvider {
    private final OpsToolsProperties properties;
    private final OpsAccess access;
    private final OpsAuditFields audit;
    private final CommandTasks tasks;
    private final ProcessOverviewService processes;
    private final ProcessControlService controls;
    private final boolean monitor;
    private final ObjectMapper json;

    /**
     * @param tasks     null 表示 command 未开启
     * @param processes null 表示 process 未开启（controls 同时为 null）
     */
    public OpsTools(OpsToolsProperties properties, OpsAccess access, CommandTasks tasks, ProcessOverviewService processes,
                    ProcessControlService controls, ObjectMapper json) {
        this.properties = properties;
        this.access = access;
        this.audit = new OpsAuditFields(access.instanceId(), properties.getCommand().isAuditCommand());
        this.tasks = tasks;
        this.processes = processes;
        this.controls = controls;
        this.monitor = properties.getMonitor().isEnabled();
        this.json = json;
        if ((processes == null) != (controls == null)) throw new IllegalArgumentException("processes 与 controls 必须同时提供");
    }

    /** 只讲当前令牌能用的运维工具；一个都不可见时不补充说明。 */
    @Override
    public String instructions(Set<String> visible) {
        var parts = new ArrayList<String>();
        if (visible.contains("command_execute"))
            parts.add("运维命令：command_execute 在实例 " + access.instanceId() + " 上用 shell 执行命令或多行脚本（如 bash /opt/scripts/deploy.sh），立即返回后台任务 id，用 task_get / task_output 跟进结果；"
                    + "cwd 用服务器上的绝对路径；不支持交互式命令（用 top -b -n 1 这类非交互写法）；"
                    + (tasks != null && tasks.requestIdSupported() ? "变更类命令重试时带同一个 requestId，避免重复执行。" : "重试变更类命令前先用 task_list 核对是否已执行。")
                    + "命令以应用进程的系统账号执行。");
        else if (visible.stream().anyMatch(t -> t.startsWith("task_")))
            parts.add("任务工具：用 task_get / task_output 查看后台命令任务的状态和输出。");
        if (visible.contains("process_stop"))
            parts.add("进程：process_stop 必须原样使用 process_list 返回的 stopIdentity，并传 confirm=true；systemd / Docker 管理的服务请用服务管理命令停止。");
        else if (visible.contains("process_list"))
            parts.add("进程：process_list 查看进程的 CPU、内存和启动参数。");
        if (visible.contains("server_info"))
            parts.add("server_info 返回这台服务器 / 容器的系统、CPU、内存、磁盘和网卡信息。");
        return parts.isEmpty() ? null : String.join("\n", parts);
    }

    @Override
    public Collection<ToolDefinition> tools() {
        var list = new ArrayList<ToolDefinition>();
        var command = properties.getCommand();
        if (monitor)
            list.add(define("server_info", "当前服务器/容器的操作系统、Java、CPU、内存、磁盘及网卡。不是远程宿主机代理。", true,
                    Map.of(), List.of(), args -> List.of(access.read()), (ctx, args) -> serverInfo()));
        if (tasks != null) {
            var props = props("command", described(str(command.getMaxCommandBytes()), "交给配置的 Linux shell 执行的命令或多行脚本，UTF-8 字节数上限为 " + command.getMaxCommandBytes() + "；无需添加 & 或 nohup。"),
                    "cwd", described(str(4096), "服务器上已存在的绝对工作目录；省略或空白时使用应用进程的工作目录。不是业务虚拟文件路径。"),
                    "timeoutSeconds", defaulted(integer(0, 604800), "任务超时秒数，0 表示不限时；达到超时会尝试终止进程及可见子进程。", command.getDefaultTimeoutSeconds()));
            String idempotency;
            if (tasks.requestIdSupported()) {
                props.put("requestId", described(str(128), "可选幂等编号，1–128 位字母、数字、下划线或短横线。同一凭证内，重试相同命令、规范化目录和超时须复用编号；不同参数复用会冲突。保留期过后不再去重，省略时每次创建新任务。"));
                idempotency = "建议提供唯一 requestId，重试同一命令复用同一编号以免重复启动。";
            } else {
                idempotency = "服务端未配置幂等存储，不支持 requestId：重试前先用 task_list 核对是否已经执行。";
            }
            String storage = tasks.persistent() ? "" : "注意：服务端没有配置 TaskStore，任务记录只保存在本实例内存中，应用重启后丢失。";
            list.add(define("command_execute", "Linux 自定义命令/多行脚本，立即返回后台任务（id）。cwd 是服务器绝对路径，权限等同 Java 进程；不受业务文件目录限制。"
                            + "默认超时按配置，0 不限时。无需加 & 或 nohup；非交互安装请使用相应非交互参数。长期服务建议 systemd。" + idempotency + storage,
                    false, props, List.of("command"), args -> List.of(access.exec()),
                    (ctx, args) -> tasks.start(ctx, text(args, "command"), text(args, "cwd"),
                            args.path("timeoutSeconds").asInt(command.getDefaultTimeoutSeconds()), text(args, "requestId"))));
            list.add(define("task_list", "分页查看自己凭证创建的后台命令任务（有 mcp:*:manage 时为全部），每页最多 30 条；按任务页读取后再过滤凭证，页面可能为空或不足 30 条，不能单凭空页判断其他页不存在。" + storage, true,
                    props("page", defaulted(integer(1, 10000), "任务页码，从 1 开始；每页最多 30 条。", 1)), List.of(), args -> List.of(), this::taskList));
            list.add(define("task_get", "查看任务状态、命令、PID、退出码。unknown 表示应用重启后无法确认，不代表进程已停止。", true,
                    props("id", described(str(32), "command_execute 或 task_list 返回的任务 id，32 位小写十六进制；不是 PID。")), List.of("id"),
                    args -> List.of(), (ctx, args) -> task(ctx, args, true)));
            list.add(define("task_output", "按字节偏移读取合并后的 stdout/stderr，每次最多 64 KiB。使用 nextOffset 继续；base64 可无损拼接。", true,
                    props("id", described(str(32), "任务 id，32 位小写十六进制；必须访问该任务所属实例。"),
                            "offset", defaulted(integer(0, Long.MAX_VALUE), "输出文件的字节偏移，从 0 开始；下一次传上次返回的 nextOffset。不是字符下标。", 0),
                            "limit", defaulted(integer(1, 65536), "本次最多读取的字节数，最大 65536（64 KiB）。", 16384)), List.of("id"),
                    args -> List.of(), (ctx, args) -> {
                        task(ctx, args, true);
                        return tasks.output(args.get("id").asText(), args.path("offset").asLong(0), args.path("limit").asInt(16384));
                    }));
            list.add(define("task_cancel", "取消此实例跟踪的命令及可见子进程，先 TERM，3 秒后 KILL；脱离进程树的服务需另行停止。", false,
                    props("id", described(str(32), "要取消的任务 id，32 位小写十六进制；必须访问正在跟踪该任务的实例。unknown/已结束任务不能按旧 PID 取消。")), List.of("id"),
                    args -> List.of(access.exec()), (ctx, args) -> {
                        task(ctx, args, false);
                        return tasks.cancel(args.get("id").asText());
                    }));
        }
        if (processes != null) {
            list.add(define("process_list", "查看进程 PID、CPU、RSS、工作目录和完整启动参数；停止时使用返回的 stopIdentity。", true,
                    props("query", defaulted(str(100), "可选搜索词，忽略大小写，匹配 PID、名称、应用、路径、用户、父 PID 或命令行；空字符串表示不筛选。", ""),
                            "page", defaulted(integer(1, 200), "进程页码，从 1 开始，每页 50 条；超过实际总页数时返回最后一页。", 1),
                            "sort", defaulted(enumeration("memory", "cpu", "pid"), "降序排序字段：memory 为常驻内存字节数，cpu 为 CPU 占用百分比，pid 为进程 ID；不可用指标排最后。", "memory")),
                    List.of(), args -> List.of(access.processRead()),
                    (ctx, args) -> processes.list(args.path("query").asText(""), args.path("page").asInt(1), args.path("sort").asText("memory"))));
            list.add(define("process_stop", "停止指定进程，须传入列表中的身份以防 PID 重用；force=true 使用 KILL。systemd/Docker 服务可能被自动拉起，应使用服务管理命令。", false,
                    props("pid", described(integer(1, Long.MAX_VALUE), "要停止的系统进程 ID，来自 process_list；不能传后台任务 id。"),
                            "identity", described(str(64), "原样传入 process_list 对应行的 stopIdentity（精确启动时刻字符串），防止 PID 被复用。为 null 时不允许停止；不可用 startedAt 毫秒值替代。"),
                            "force", defaulted(bool(), "false 尝试正常停止；true 请求强制终止。不会因正常停止失败而自动升级为强制停止。", false),
                            "confirm", described(bool(), "明确确认停止操作，执行时必须为 true；false 会拒绝操作。")),
                    List.of("pid", "identity", "confirm"), args -> List.of(access.processStop()), (ctx, args) -> {
                        try {
                            return controls.stop(args.path("pid").asLong(0), text(args, "identity"), args.path("force").asBoolean(false), args.path("confirm").asBoolean(false));
                        } finally {
                            processes.invalidate();
                        }
                    }));
        }
        return list;
    }

    private Object taskList(McpCallContext ctx, JsonNode args) {
        boolean manage = access.canManageTasks(ctx.subject(), true);
        return tasks.list(manage ? null : ctx.accountId(), args.path("page").asInt(1)).stream()
                .filter(t -> manage || ctx.credentialId().equals(t.credentialId())).toList();
    }

    /** 只能访问自己凭证的任务；其他凭证的任务需要 mcp:*:manage。 */
    private CommandTask task(McpCallContext ctx, JsonNode args, boolean readOnly) {
        var task = tasks.get(args.path("id").asText(null));
        if (!ctx.credentialId().equals(task.credentialId()) && !access.canManageTasks(ctx.subject(), readOnly))
            throw McpToolException.permissionDenied("无权访问其他凭证的任务（需要 mcp:*:manage）");
        return task;
    }

    static Map<String, Object> serverInfo() throws Exception {
        var os = ManagementFactory.getOperatingSystemMXBean();
        var result = new LinkedHashMap<String, Object>();
        result.put("os", os.getName());
        result.put("arch", os.getArch());
        result.put("javaVersion", System.getProperty("java.version"));
        result.put("executionUser", System.getProperty("user.name"));
        result.put("processors", os.getAvailableProcessors());
        result.put("loadAverage", os.getSystemLoadAverage());
        result.put("pid", ProcessHandle.current().pid());
        if (os instanceof com.sun.management.OperatingSystemMXBean extended) {
            result.put("cpuLoad", extended.getCpuLoad());
            result.put("memoryTotal", extended.getTotalMemorySize());
            result.put("memoryFree", extended.getFreeMemorySize());
            result.put("swapTotal", extended.getTotalSwapSpaceSize());
        }
        var disks = new ArrayList<Object>();
        for (var root : FileSystems.getDefault().getRootDirectories()) {
            try {
                var disk = Files.getFileStore(root);
                disks.add(Map.of("path", root.toString(), "totalBytes", disk.getTotalSpace(), "usableBytes", disk.getUsableSpace()));
            } catch (java.io.IOException ignored) { }
        }
        result.put("disks", disks);
        var network = new ArrayList<Object>();
        var interfaces = java.net.NetworkInterface.getNetworkInterfaces();
        if (interfaces != null)
            for (var nic : Collections.list(interfaces))
                network.add(Map.of("name", nic.getName(), "addresses",
                        Collections.list(nic.getInetAddresses()).stream().map(java.net.InetAddress::getHostAddress).toList()));
        result.put("network", network);
        return result;
    }

    private ToolDefinition define(String name, String description, boolean readOnly, Map<String, Object> props, List<String> required,
                                  Function<JsonNode, List<Permission>> permissions, Handler handler) {
        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "object");
        schema.put("description", description);
        schema.put("properties", props);
        schema.put("required", required);
        schema.put("additionalProperties", false);
        return ToolDefinition.builder(name).description(description).readOnly(readOnly)
                .inputSchema(json.valueToTree(schema))
                .outputSchema(json.valueToTree(OpsToolSchemas.output(name)))
                .permissions(permissions)
                .auditFields(args -> audit.of(name, args))
                .handler(handler)
                .build();
    }

    /** 参数已通过 JSON Schema 校验，input 就是参数对象。 */
    @FunctionalInterface
    interface Handler extends ToolHandler {
        Object call(McpCallContext context, JsonNode args) throws Exception;
        @Override default Object execute(McpCallContext context, Object input) throws Exception { return call(context, (JsonNode) input); }
    }

    private static String text(JsonNode args, String name) {
        var v = args.get(name);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static Map<String, Object> props(Object... values) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }
    private static Map<String, Object> str(int max) { return Map.of("type", "string", "maxLength", max); }
    private static Map<String, Object> integer(long min, long max) { return Map.of("type", "integer", "minimum", min, "maximum", max); }
    private static Map<String, Object> bool() { return Map.of("type", "boolean"); }
    private static Map<String, Object> enumeration(String... choices) { return Map.of("type", "string", "enum", List.of(choices)); }
    private static Map<String, Object> described(Map<String, Object> schema, String description) {
        var result = new LinkedHashMap<>(schema);
        result.put("description", description);
        return result;
    }
    private static Map<String, Object> defaulted(Map<String, Object> schema, String description, Object value) {
        var result = described(schema, description);
        result.put("default", value);
        return result;
    }
}
