package com.yulinlin.data.mcp.tools.ops.task;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.cluster.TaskLease;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.store.IdempotencyRecord;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import com.yulinlin.data.mcp.api.store.McpIds;
import com.yulinlin.data.mcp.api.store.TaskRecord;
import com.yulinlin.data.mcp.api.store.TaskStore;
import com.yulinlin.data.mcp.api.task.TaskProvider;
import com.yulinlin.data.mcp.tools.ops.OpsToolsProperties;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 后台命令任务（任务类型 {@code command}）。任务属于服务端实例而不是 HTTP 连接，不接 stdin / PTY。
 * <ul>
 *   <li>先把任务写入 {@link TaskStore}（没有时用 {@link MemoryTaskStore}，重启丢失），写入成功才启动进程；</li>
 *   <li>执行期间持有 {@link TaskLease}，记录的 leaseOwner 是实例 id；</li>
 *   <li>实例重启后，本实例未结束的任务标为 unknown：不重跑命令，也不向旧 PID 发信号（PID 可能已被复用）；</li>
 *   <li>requestId 幂等使用 {@link IdempotencyStore}（按凭证隔离），同一编号的重试返回同一任务。</li>
 * </ul>
 */
public class CommandTasks implements TaskProvider, AutoCloseable {
    public static final String TYPE = "command";
    public static final String REQUEST_ID_PATTERN = "[A-Za-z0-9_-]{1,128}";
    static final Set<String> ACTIVE = Set.of("queued", "running", "cancelling");
    public static final List<String> FINISHED = List.of("succeeded", "failed", "cancelled", "timed_out", "unknown");
    private static final Logger log = LoggerFactory.getLogger(CommandTasks.class);
    private static final int PAGE = 100, MAX_PAGES = 40;

    private final OpsToolsProperties.Command properties;
    private final String instanceId;
    private final TaskStore store;
    private final boolean persistent;
    private final IdempotencyStore idempotency;
    private final TaskLease lease;
    private final CommandExecutor executor;
    private final TaskOutputResolver outputs;
    private final ObjectMapper json;
    private final String runId = McpIds.newId();
    private final ConcurrentMap<String, Running> running = new ConcurrentHashMap<>();
    private final Semaphore slots;
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService cleaner =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("mcp-command-tasks-clean").factory());
    private volatile boolean ready, stopping;

    /**
     * @param store       null 时使用内存存储（重启丢失）
     * @param idempotency null 时不支持 requestId
     * @param lease       null 时使用 {@link LocalTaskLease}
     * @param outputs     null 时使用 {@code <output-directory>/<applicationId>/<instanceId>/output/<id>.log}
     */
    public CommandTasks(OpsToolsProperties.Command properties, String applicationId, String instanceId, TaskStore store,
                        IdempotencyStore idempotency, TaskLease lease, CommandExecutor executor, TaskOutputResolver outputs, ObjectMapper json) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
        this.persistent = store != null;
        this.store = store != null ? store : new MemoryTaskStore(properties.getMaxMemoryTasks(), FINISHED);
        this.idempotency = idempotency;
        this.lease = lease != null ? lease : new LocalTaskLease();
        this.executor = Objects.requireNonNull(executor, "executor");
        this.outputs = outputs != null ? outputs : defaultOutputs(properties, applicationId, instanceId);
        this.json = Objects.requireNonNull(json, "json");
        this.slots = new Semaphore(properties.getMaxConcurrent());
    }

    public static TaskOutputResolver defaultOutputs(OpsToolsProperties.Command properties, String applicationId, String instanceId) {
        Path root = properties.getOutputDirectory().toAbsolutePath().normalize().resolve(applicationId).resolve(instanceId).resolve("output");
        return id -> root.resolve(id + ".log");
    }

    @Override public String type() { return TYPE; }

    /** 任务记录是否持久化（有 TaskStore Bean）；否则只在内存中，重启丢失。 */
    public boolean persistent() { return persistent; }

    public boolean requestIdSupported() { return idempotency != null; }

    public String instanceId() { return instanceId; }

    // ------------------------------------------------------------------ 恢复与清理

    /** 启动时调用一次：本实例上一次运行遗留的未结束任务标为 unknown，然后开始每小时清理。 */
    public synchronized void recover() {
        if (ready) return;
        var stale = new ArrayList<TaskRecord>();
        for (String state : ACTIVE) {
            for (int page = 1; page <= MAX_PAGES; page++) {
                var batch = store.list(null, state, page, PAGE);
                for (var record : batch) if (TYPE.equals(record.type()) && local(record) && !runId.equals(task(record).runId())) stale.add(record);
                if (batch.size() < PAGE) break;
            }
        }
        for (var record : stale) markUnknown(record);
        ready = true;
        long hour = TimeUnit.HOURS.toSeconds(1);
        cleaner.scheduleWithFixedDelay(this::clean, hour, hour, TimeUnit.SECONDS);
    }

    @Override
    public void recover(String taskId) {
        var record = store.find(taskId);
        if (record != null && TYPE.equals(record.type()) && local(record) && ACTIVE.contains(record.state()) && !running.containsKey(taskId))
            markUnknown(record);
    }

    private void markUnknown(TaskRecord record) {
        var old = task(record);
        // 不重跑命令，也不向记录里的 PID 发信号：它可能已被复用。
        var next = old.with("unknown", old.startedAt(), System.currentTimeMillis(), old.pid(), null,
                "应用已重启，进程状态未知；请通过 process_list 核对", old.outputTruncated(), runId);
        if (!store.update(record(next, record.accountId(), record.createdAt(), record.version() + 1), record.version()))
            log.warn("MCP 命令任务 {} 恢复时记录已被修改，跳过", record.id());
    }

    /** 删除超过保留期的已结束任务（本实例的输出文件 + 所有实例的记录）。 */
    public void clean() {
        if (!ready) return;
        long cutoff = System.currentTimeMillis() - properties.getRetention().toMillis();
        try {
            for (String state : FINISHED) {
                for (int page = 1; page <= MAX_PAGES; page++) {
                    var batch = store.list(null, state, page, PAGE);
                    for (var record : batch)
                        if (TYPE.equals(record.type()) && local(record) && record.updatedAt() < cutoff && !running.containsKey(record.id()))
                            Files.deleteIfExists(outputPath(record.id()));
                    if (batch.size() < PAGE) break;
                }
            }
            store.deleteFinishedBefore(cutoff, FINISHED);
        } catch (IOException | RuntimeException e) {
            log.warn("MCP 命令任务清理失败", e);
        }
    }

    // ------------------------------------------------------------------ 启动

    public synchronized CommandTask start(McpCallContext context, String command, String cwd, int timeoutSeconds, String requestId) {
        if (!ready || stopping) throw McpToolException.unavailable("任务服务尚未就绪或正在停止");
        if (command == null || command.isBlank() || command.indexOf('\0') >= 0)
            throw McpToolException.invalidArgument("command", "命令不能为空，且不能包含 NUL 字符");
        if (command.getBytes(StandardCharsets.UTF_8).length > properties.getMaxCommandBytes())
            throw McpToolException.invalidArgument("command", "命令超过 " + properties.getMaxCommandBytes() + " 字节（UTF-8）上限");
        if (timeoutSeconds < 0 || timeoutSeconds > 604_800)
            throw McpToolException.invalidArgument("timeoutSeconds", "超时为 0（不限时）或 1–604800 秒");
        Path directory;
        try {
            directory = cwd == null || cwd.isBlank() ? Path.of(System.getProperty("user.dir")) : Path.of(cwd);
            if (!directory.isAbsolute() || !Files.isDirectory(directory)) throw new IOException("not a directory");
            directory = directory.toRealPath();
        } catch (IOException | InvalidPathException e) {
            throw McpToolException.invalidArgument("cwd", "工作目录必须是服务器上已存在的绝对路径");
        }
        command = command.replace("\r\n", "\n");
        String key = null, id = McpIds.newId(), fingerprint = digest(command + "\0" + directory + "\0" + timeoutSeconds);
        if (requestId != null) {
            if (idempotency == null) throw McpToolException.invalidArgument("requestId", "服务端没有配置 IdempotencyStore，不支持 requestId");
            if (!requestId.matches(REQUEST_ID_PATTERN)) throw McpToolException.invalidArgument("requestId", "requestId 限 1–128 位字母、数字、下划线或短横线");
            id = digest(context.credentialId() + ":" + requestId);
            key = "ops.command:" + id;
            var replay = claim(key, context.credentialId(), fingerprint, id);
            if (replay != null) return replay;
        }
        if (!slots.tryAcquire()) {
            release(key);
            throw McpToolException.rateLimited("本实例并发命令已满（" + properties.getMaxConcurrent() + "），稍后再试", 5000);
        }
        long now = System.currentTimeMillis();
        var task = new CommandTask(id, context.credentialId(), command, directory.toString(), "queued", now, null, null, null, null,
                timeoutSeconds, null, false, instanceId, runId);
        var item = new Running(task, 0);
        running.put(id, item);
        boolean dispatched = false;
        try {
            try { store.insert(record(task, context.accountId(), now, 0)); }
            catch (RuntimeException e) {
                log.warn("MCP 命令任务 {} 保存失败，命令未执行", id, e);
                failUndispatched(id);
                throw McpToolException.unavailable("任务记录保存失败，命令没有执行：" + e.getMessage());
            }
            if (!lease.acquire(id, instanceId, leaseTtl(timeoutSeconds))) {
                failUndispatched(id);
                throw McpToolException.conflict("任务正在其他实例执行");
            }
            if (key != null) complete(key, id);
            workers.submit(() -> execute(item));
            dispatched = true;
            return task;
        } finally {
            if (!dispatched) {
                running.remove(id);
                slots.release();
                release(key);
            }
        }
    }

    /** 已有同一 requestId 的任务时返回它；返回 null 表示编号已占用，可以创建。 */
    private CommandTask claim(String key, String credentialId, String fingerprint, String id) {
        long now = System.currentTimeMillis();
        var record = new IdempotencyRecord(key, "command_execute", credentialId, fingerprint, null, now, now + properties.getRetention().toMillis());
        for (int attempt = 0; attempt < 2; attempt++) {
            if (idempotency.claim(record)) return null;
            var existing = idempotency.find(key);
            if (existing == null) continue; // 刚好过期被清理：再试一次
            if (!fingerprint.equals(existing.requestHash()))
                throw McpToolException.conflict("requestId 已用于不同的命令、工作目录或超时，请换一个编号");
            // 并发提交：等首个请求把任务写入存储
            long deadline = System.currentTimeMillis() + 3000;
            while (true) {
                var task = find(id);
                if (task != null) return task;
                if (System.currentTimeMillis() > deadline) break;
                try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
            }
            throw McpToolException.conflict("同一 requestId 的命令正在提交或记录已被清理；请用 task_list 核对后换编号重试");
        }
        throw McpToolException.conflict("同一 requestId 正在提交");
    }

    private void complete(String key, String id) {
        try { idempotency.complete(key, id); }
        catch (RuntimeException e) { log.warn("MCP 命令幂等结果保存失败，同一 requestId 重试时将按任务 id 查找", e); }
    }

    private void release(String key) {
        if (key == null) return;
        try { idempotency.release(key); } catch (RuntimeException e) { log.warn("MCP 命令幂等编号释放失败", e); }
    }

    /** 记录可能已写入但进程不会启动：标为 failed，避免残留一条看起来可执行的 queued 记录。 */
    private void failUndispatched(String id) {
        try {
            var record = store.find(id);
            if (record == null || !"queued".equals(record.state())) return;
            var old = task(record);
            store.update(record(old.with("failed", null, System.currentTimeMillis(), null, null, "任务未能派发", false, runId),
                    record.accountId(), record.createdAt(), record.version() + 1), record.version());
        } catch (RuntimeException e) {
            log.warn("MCP 命令任务 {} 状态更新失败", id, e);
        }
    }

    private static Duration leaseTtl(int timeoutSeconds) {
        return timeoutSeconds == 0 ? Duration.ofDays(30) : Duration.ofSeconds(timeoutSeconds + 60L);
    }

    // ------------------------------------------------------------------ 执行

    private void execute(Running item) {
        Future<?> reader = null;
        String state = "failed", message = null;
        Integer exit = null;
        try {
            synchronized (item) {
                if (item.cancel) { state = "cancelled"; return; }
                if (stopping) { message = "应用正在停止，命令没有启动"; return; }
                Path output = outputPath(item.task.id());
                Files.createDirectories(output.getParent());
                if (Files.getFileStore(output.getParent()).supportsFileAttributeView("posix"))
                    Files.setPosixFilePermissions(output.getParent(), PosixFilePermissions.fromString("rwx------"));
                // shell -c：不写临时脚本；关闭 stdin；不受请求生命周期影响
                item.process = executor.start(item.task.command(), Path.of(item.task.cwd()));
                item.process.getOutputStream().close();
                var old = item.task;
                persist(item, old.with("running", System.currentTimeMillis(), null, item.process.pid(), null, null, false, runId));
                reader = workers.submit(() -> drain(item, output));
            }
            int timeout = item.task.timeoutSeconds();
            boolean timedOut = timeout != 0 && !item.process.waitFor(timeout, TimeUnit.SECONDS);
            if (timedOut) terminate(item, true);
            else if (timeout == 0) item.process.waitFor();
            if (item.process.isAlive()) item.process.waitFor(5, TimeUnit.SECONDS);
            exit = item.process.isAlive() ? null : item.process.exitValue();
            state = timedOut ? "timed_out" : item.cancel ? "cancelled" : exit != null && exit == 0 ? "succeeded" : "failed";
            if (reader != null) {
                try { reader.get(2, TimeUnit.SECONDS); }
                catch (TimeoutException ignored) { /* 脱离的子进程可能一直占着 stdout：跟踪结束时关闭 */ }
            }
        } catch (Exception error) {
            message = error instanceof InterruptedException ? "执行监控中断" : "执行失败：" + error.getMessage();
            if (item.process != null && item.process.isAlive()) terminate(item, true);
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            if (item.process != null) try { item.process.getInputStream().close(); } catch (IOException ignored) { }
            if (reader != null) reader.cancel(true);
            synchronized (item) {
                var old = item.task;
                try {
                    persist(item, old.with(state, old.startedAt(), System.currentTimeMillis(), old.pid(), exit, message, item.truncated, runId));
                } catch (RuntimeException error) {
                    log.error("MCP 命令任务结果保存失败 task={}", old.id(), error);
                }
            }
            lease.release(item.task.id(), instanceId);
            slots.release();
            // 内存里只留运行中的任务；结果和有限的输出已持久化
            running.remove(item.task.id());
        }
    }

    private void drain(Running item, Path output) {
        long written = 0, limit = properties.getMaxOutputBytes();
        OutputStream sink = OutputStream.nullOutputStream();
        try { sink = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, LinkOption.NOFOLLOW_LINKS); }
        catch (IOException e) { item.truncated = true; }
        try (var input = item.process.getInputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                int keep = (int) Math.min(count, Math.max(0, limit - written));
                if (keep > 0) {
                    try { sink.write(buffer, 0, keep); sink.flush(); }
                    catch (IOException e) {
                        item.truncated = true;
                        try { sink.close(); } catch (IOException ignored) { }
                        sink = OutputStream.nullOutputStream();
                    }
                    written += keep;
                }
                if (keep < count) item.truncated = true;
            }
        } catch (IOException e) {
            item.truncated = true;
        } finally {
            try { sink.close(); } catch (IOException ignored) { }
        }
    }

    private void terminate(Running item, boolean force) {
        var process = item.process;
        if (process == null) return;
        var descendants = process.descendants().limit(10_000).toList();
        descendants.reversed().forEach(handle -> { if (force) handle.destroyForcibly(); else handle.destroy(); });
        if (force) process.destroyForcibly(); else process.destroy();
        if (!force) workers.submit(() -> {
            try { Thread.sleep(3000); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            descendants.reversed().forEach(handle -> { if (handle.isAlive()) handle.destroyForcibly(); });
            if (process.isAlive()) process.destroyForcibly();
        });
    }

    // ------------------------------------------------------------------ 查询与取消

    /** 任务不存在时返回 null。 */
    public CommandTask find(String id) {
        var item = running.get(id);
        if (item != null) return item.task;
        var record = store.find(id);
        return record == null || !TYPE.equals(record.type()) ? null : task(record);
    }

    public CommandTask get(String id) {
        validateId(id);
        var task = find(id);
        if (task == null) throw McpToolException.notFound("任务不存在: " + id);
        return task;
    }

    /** accountId 为 null 表示全部账号；结果再由调用方按凭证过滤。 */
    public List<CommandTask> list(String accountId, int page) {
        return store.list(accountId, null, page, 30).stream().filter(r -> TYPE.equals(r.type())).map(r -> {
            var item = running.get(r.id());
            return item == null ? task(r) : item.task;
        }).toList();
    }

    public TaskOutput output(String id, long offset, int limit) throws IOException {
        var task = get(id);
        requireLocal(task);
        if (offset < 0) throw McpToolException.invalidArgument("offset", "偏移必须非负");
        if (limit < 1 || limit > 65_536) throw McpToolException.invalidArgument("limit", "每次最多读取 65536 字节");
        Path file = outputPath(id);
        if (!Files.exists(file)) return new TaskOutput("", "", 0, false, task.outputTruncated());
        try (var input = new RandomAccessFile(file.toFile(), "r")) {
            long size = input.length();
            if (offset > size) throw McpToolException.invalidArgument("offset", "偏移超出输出大小 " + size);
            input.seek(offset);
            byte[] bytes = new byte[(int) Math.min(limit, size - offset)];
            input.readFully(bytes);
            var active = running.get(id);
            // Base64 保留被分页切开的 UTF-8 字节，客户端可无损拼接
            return new TaskOutput(new String(bytes, StandardCharsets.UTF_8), Base64.getEncoder().encodeToString(bytes), offset + bytes.length,
                    offset + bytes.length < size, task.outputTruncated() || (active != null && active.truncated));
        }
    }

    public CommandTask cancel(String id) {
        var task = get(id);
        requireLocal(task);
        var item = running.get(id);
        if (item == null) {
            if (!ACTIVE.contains(task.state())) return task;
            throw McpToolException.conflict("该任务不由当前运行的实例跟踪（重启前创建），不能按旧 PID 取消；请用 process_list 核对");
        }
        synchronized (item) {
            if (!ACTIVE.contains(item.task.state())) return item.task;
            item.cancel = true;
            if (item.process != null && item.process.isAlive()) terminate(item, false);
            var old = item.task;
            persist(item, old.with("cancelling", old.startedAt(), old.finishedAt(), old.pid(), old.exitCode(), old.message(), item.truncated, runId));
        }
        return item.task;
    }

    @Override
    public void close() {
        stopping = true;
        cleaner.shutdownNow();
        // 应用重启不等于取消任务：下次启动时把未跟踪完的任务标为 unknown
        workers.shutdown();
    }

    // ------------------------------------------------------------------ 记录转换

    private boolean local(TaskRecord record) {
        return instanceId.equals(record.leaseOwner()) || (record.leaseOwner() == null && "local".equals(instanceId));
    }

    private void requireLocal(CommandTask task) {
        if (!instanceId.equals(task.instanceId()) && !(task.instanceId() == null && "local".equals(instanceId)))
            throw McpToolException.conflict("任务属于实例 " + task.instanceId() + "，请访问该实例读取输出或取消");
    }

    /** 本实例是任务的唯一写入方：版本冲突时以当前记录版本覆盖。 */
    private void persist(Running item, CommandTask next) {
        item.task = next;
        var current = store.find(next.id());
        long createdAt = current == null ? next.createdAt() : current.createdAt();
        String account = current == null ? null : current.accountId();
        long version = current == null ? item.version : current.version();
        if (!store.update(record(next, account, createdAt, version + 1), version))
            throw new IllegalStateException("任务记录更新冲突: " + next.id());
        item.version = version + 1;
    }

    private TaskRecord record(CommandTask task, String accountId, long createdAt, long version) {
        ObjectNode input = json.createObjectNode().put("command", task.command()).put("cwd", task.cwd()).put("timeoutSeconds", task.timeoutSeconds());
        ObjectNode result = json.createObjectNode().put("outputTruncated", task.outputTruncated()).put("runId", task.runId());
        if (task.startedAt() != null) result.put("startedAt", task.startedAt());
        if (task.finishedAt() != null) result.put("finishedAt", task.finishedAt());
        if (task.pid() != null) result.put("pid", task.pid());
        if (task.exitCode() != null) result.put("exitCode", task.exitCode());
        long now = System.currentTimeMillis();
        return new TaskRecord(task.id(), TYPE, task.credentialId(), accountId, task.state(), input.toString(), result.toString(), task.message(),
                task.instanceId(), 0, createdAt, now, version);
    }

    private CommandTask task(TaskRecord r) {
        try {
            var input = r.input() == null ? json.createObjectNode() : json.readTree(r.input());
            var result = r.result() == null ? json.createObjectNode() : json.readTree(r.result());
            return new CommandTask(r.id(), r.credentialId(), input.path("command").asText(""), input.path("cwd").asText(""), r.state(),
                    r.createdAt(), longOrNull(result, "startedAt"), longOrNull(result, "finishedAt"), longOrNull(result, "pid"),
                    result.hasNonNull("exitCode") ? result.get("exitCode").asInt() : null, input.path("timeoutSeconds").asInt(0), r.error(),
                    result.path("outputTruncated").asBoolean(false), r.leaseOwner(), result.hasNonNull("runId") ? result.get("runId").asText() : null);
        } catch (tools.jackson.core.JacksonException e) {
            throw new IllegalStateException("任务记录无法解析: " + r.id(), e);
        }
    }

    private static Long longOrNull(tools.jackson.databind.JsonNode node, String name) {
        return node.hasNonNull(name) ? node.get(name).asLong() : null;
    }

    private Path outputPath(String id) {
        validateId(id);
        return outputs.resolve(id).toAbsolutePath().normalize();
    }

    private static void validateId(String id) {
        if (id == null || !id.matches("[a-f0-9]{32}")) throw McpToolException.invalidArgument("id", "任务 id 是 32 位小写十六进制");
    }

    private static String digest(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 32);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Running {
        volatile CommandTask task;
        volatile long version;
        Process process;
        volatile boolean cancel, truncated;

        Running(CommandTask task, long version) { this.task = task; this.version = version; }
    }
}
