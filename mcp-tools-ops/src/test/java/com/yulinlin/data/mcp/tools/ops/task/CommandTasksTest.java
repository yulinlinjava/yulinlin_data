package com.yulinlin.data.mcp.tools.ops.task;

import com.yulinlin.data.mcp.api.error.ErrorCode;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.store.TaskRecord;
import com.yulinlin.data.mcp.api.store.TaskStore;
import com.yulinlin.data.mcp.tools.ops.OpsTestSupport;
import com.yulinlin.data.mcp.tools.ops.OpsToolsProperties;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 移植自 mcp-ops 的 McpTaskTest。与旧行为的差异：
 * 权限在工具链授权阶段同步校验（见 OpsToolsPermissionTest），派发前不再重新加载令牌，因此去掉了“worker 启动前复查 scope / 过期”两个用例；
 * 任务记录走 TaskStore（缺省为内存），requestId 走 IdempotencyStore；错误为 McpToolException（CONFLICT / UNAVAILABLE / INVALID_ARGUMENT + 字段）。
 */
class CommandTasksTest extends OpsTestSupport {
    @TempDir Path directory;
    OpsToolsProperties properties;
    TaskStore store;
    MemoryIdempotencyStore idempotency;
    final List<CommandTasks> services = new ArrayList<>();

    @BeforeEach void setup() {
        properties = new OpsToolsProperties();
        properties.getCommand().setOutputDirectory(directory);
        properties.getCommand().setMaxOutputBytes(8);
        store = new MemoryTaskStore(100, CommandTasks.FINISHED);
        idempotency = new MemoryIdempotencyStore();
    }

    @AfterEach void close() { services.forEach(CommandTasks::close); }

    CommandTasks service(String instance, CommandExecutor executor) { return service(instance, store, executor, null); }

    CommandTasks service(String instance, TaskStore store, CommandExecutor executor, TaskOutputResolver outputs) {
        var tasks = new CommandTasks(properties.getCommand(), "test", instance, store, idempotency, null, executor, outputs, JSON);
        tasks.recover();
        services.add(tasks);
        return tasks;
    }

    CommandTask start(CommandTasks tasks, String command, int timeout, String requestId) {
        return tasks.start(ctx("cred"), command, directory.toString(), timeout, requestId);
    }

    static McpToolException assertCode(ErrorCode code, Executable action) {
        var e = assertThrows(McpToolException.class, action);
        assertEquals(code, e.code(), e::getMessage);
        return e;
    }

    @Test void persistBeforeDispatchAndRequestIdIsIdempotentAcrossServiceInstances() throws Exception {
        var starts = new AtomicInteger();
        var process = new FakeProcess("0123456789abcdefghijklmnopqrstuvwxyz");
        var service = service("local", (command, cwd) -> {
            assertEquals(1, store.list(null, null, 1, 100).size(), "任务先保存再启动进程");
            starts.incrementAndGet();
            return process;
        });
        var task = start(service, "command", 0, "request-1");
        assertEquals(task.id(), start(service, "command", 0, "request-1").id());
        process.finish();
        awaitFinished(service, task.id());
        assertEquals(1, starts.get());
        assertTrue(process.consumed.get() > 8);
        var output = service.output(task.id(), 0, 65536);
        assertEquals("01234567", output.text());
        assertTrue(output.truncated());
        assertEquals(output.text(), new String(Base64.getDecoder().decode(output.base64())));
        assertCode(ErrorCode.CONFLICT, () -> start(service, "other", 0, "request-1"));

        var another = service("local", (command, cwd) -> fail("retry must never execute again"));
        assertEquals(task.id(), start(another, "command", 0, "request-1").id());
    }

    @Test void storeAdmissionFailureMustNotStartProcess() {
        var starts = new AtomicInteger();
        var broken = new MemoryTaskStore(100, CommandTasks.FINISHED) {
            @Override public synchronized void insert(TaskRecord task) { throw new IllegalStateException("database unavailable"); }
        };
        var tasks = service("local", broken, (command, cwd) -> { starts.incrementAndGet(); return new FakeProcess(""); }, null);
        assertCode(ErrorCode.UNAVAILABLE, () -> start(tasks, "x", 1, "r1"));
        assertEquals(0, starts.get());
        assertTrue(idempotency.rows.isEmpty(), "失败后释放 requestId");
    }

    @Test void failedOutputFileStillDrainsTheProcess() throws Exception {
        var process = new FakeProcess("x".repeat(1000));
        Path outputIsDirectory = Files.createDirectory(directory.resolve("output-is-a-directory"));
        var tasks = service("local", store, (command, cwd) -> process, id -> outputIsDirectory);
        var task = start(tasks, "output", 0, null);
        process.finish();
        awaitFinished(tasks, task.id());
        assertEquals("succeeded", tasks.get(task.id()).state());
        assertEquals(1000, process.consumed.get());
        assertTrue(tasks.get(task.id()).outputTruncated());
    }

    @Test void concurrentRequestsAcrossInstancesOnlyDispatchOneCommand() throws Exception {
        var process = new FakeProcess("output");
        var starts = new AtomicInteger();
        CommandExecutor executor = (command, cwd) -> { starts.incrementAndGet(); return process; };
        var first = service("local", executor);
        var second = service("second", executor);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var barrier = new CountDownLatch(1);
            var a = pool.submit(() -> { barrier.await(); return start(first, "same", 0, "retry"); });
            var b = pool.submit(() -> { barrier.await(); return start(second, "same", 0, "retry"); });
            barrier.countDown();
            var one = a.get(5, TimeUnit.SECONDS);
            var two = b.get(5, TimeUnit.SECONDS);
            assertEquals(one.id(), two.id());
            process.finish();
            awaitFinished("local".equals(one.instanceId()) ? first : second, one.id());
            assertEquals(1, starts.get());
            assertEquals(1, store.list(null, null, 1, 100).size());
        } finally {
            process.finish();
        }
    }

    @Test void customResolverCanReadLegacyOutputWithoutMovingFiles() throws Exception {
        String id = "c".repeat(32);
        Files.writeString(directory.resolve(id + ".log"), "legacy output");
        store.insert(old(id, "local", "succeeded"));
        var tasks = service("local", store, (command, cwd) -> fail("must not restart"), key -> directory.resolve(key + ".log"));
        assertEquals("legacy output", tasks.output(id, 0, 100).text());
    }

    @Test void timeoutsAndCancellationAreTrackedWithoutKillingUnrelatedProcesses() throws Exception {
        var processes = new CopyOnWriteArrayList<FakeProcess>();
        var service = service("local", (command, cwd) -> { var p = new FakeProcess("output"); processes.add(p); return p; });
        var timed = start(service, "slow", 1, null);
        awaitFinished(service, timed.id());
        assertEquals("timed_out", service.get(timed.id()).state());
        var cancelled = start(service, "cancel", 0, null);
        service.cancel(cancelled.id());
        awaitFinished(service, cancelled.id());
        assertEquals("cancelled", service.get(cancelled.id()).state());
        assertTrue(processes.stream().noneMatch(Process::isAlive));
    }

    @Test void restartOnlyMarksLocalActiveTasksUnknownAndNeverReruns() {
        String local = "a".repeat(32), remote = "b".repeat(32);
        store.insert(old(local, "local", "running"));
        store.insert(old(remote, "other", "running"));
        var service = service("local", (command, cwd) -> fail("recovery must not execute"));
        assertEquals("unknown", service.get(local).state());
        assertEquals("running", service.get(remote).state());
        assertEquals("unknown", service.cancel(local).state(), "已结束（unknown）的任务不会按旧 PID 取消");
        assertCode(ErrorCode.CONFLICT, () -> service.output(remote, 0, 10));
        assertCode(ErrorCode.CONFLICT, () -> service.cancel(remote));
    }

    @Test void withoutTaskStoreTasksLiveOnlyInMemory() throws Exception {
        var process = new FakeProcess("ok");
        var first = new CommandTasks(properties.getCommand(), "test", "local", null, null, null, (c, d) -> process, null, JSON);
        services.add(first);
        first.recover();
        assertFalse(first.persistent());
        assertFalse(first.requestIdSupported());
        var task = start(first, "echo", 0, null);
        process.finish();
        awaitFinished(first, task.id());
        var restarted = new CommandTasks(properties.getCommand(), "test", "local", null, null, null, (c, d) -> process, null, JSON);
        services.add(restarted);
        restarted.recover();
        assertCode(ErrorCode.NOT_FOUND, () -> restarted.get(task.id()));
        var e = assertCode(ErrorCode.INVALID_ARGUMENT, () -> start(first, "echo", 0, "r1"));
        assertEquals("requestId", e.fields().get(0).path());
    }

    @Test void invalidArgumentsReportTheField() {
        properties.getCommand().setMaxCommandBytes(4);
        var tasks = service("local", (command, cwd) -> fail("must not start"));
        assertEquals("command", assertCode(ErrorCode.INVALID_ARGUMENT, () -> start(tasks, "12345", 0, null)).fields().get(0).path());
        assertEquals("cwd", assertCode(ErrorCode.INVALID_ARGUMENT,
                () -> tasks.start(ctx("cred"), "ls", "relative/dir", 0, null)).fields().get(0).path());
        assertEquals("timeoutSeconds", assertCode(ErrorCode.INVALID_ARGUMENT, () -> start(tasks, "ls", -1, null)).fields().get(0).path());
        assertEquals("requestId", assertCode(ErrorCode.INVALID_ARGUMENT, () -> start(tasks, "ls", 0, "bad id")).fields().get(0).path());
        assertEquals("id", assertCode(ErrorCode.INVALID_ARGUMENT, () -> tasks.get("PID-42")).fields().get(0).path());
        assertCode(ErrorCode.NOT_FOUND, () -> tasks.get("d".repeat(32)));
    }

    @Test void concurrencyLimitIsRateLimited() {
        properties.getCommand().setMaxConcurrent(1);
        var process = new FakeProcess("");
        var tasks = service("local", (command, cwd) -> process);
        try {
            start(tasks, "first", 0, null);
            var e = assertCode(ErrorCode.RATE_LIMITED, () -> start(tasks, "second", 0, "r2"));
            assertTrue(e.retryAfterMs() > 0);
            assertTrue(idempotency.rows.isEmpty(), "被拒绝的 requestId 已释放，可以重试");
        } finally {
            process.finish();
        }
    }

    @Test void cleanRemovesExpiredRecordsAndOutput() throws Exception {
        properties.getCommand().setRetention(Duration.ZERO);
        var process = new FakeProcess("done");
        var tasks = service("local", (command, cwd) -> process);
        var task = start(tasks, "echo", 0, null);
        process.finish();
        awaitFinished(tasks, task.id());
        Path output = CommandTasks.defaultOutputs(properties.getCommand(), "test", "local").resolve(task.id());
        assertTrue(Files.exists(output));
        Thread.sleep(5);
        tasks.clean();
        assertFalse(Files.exists(output));
        assertCode(ErrorCode.NOT_FOUND, () -> tasks.get(task.id()));
    }

    TaskRecord old(String id, String instance, String state) {
        String input = "{\"command\":\"old\",\"cwd\":" + JSON.valueToTree(directory.toString()) + ",\"timeoutSeconds\":0}";
        String result = "{\"startedAt\":2,\"pid\":12345,\"outputTruncated\":false,\"runId\":\"previous-run\"}";
        return new TaskRecord(id, CommandTasks.TYPE, "cred", "admin", state, input, result, null, instance, 0, 1, 2, 0);
    }

    static void awaitFinished(CommandTasks service, String id) {
        assertTimeoutPreemptively(Duration.ofSeconds(8), () -> {
            while (service.get(id).finishedAt() == null) Thread.sleep(10);
        });
    }
}
