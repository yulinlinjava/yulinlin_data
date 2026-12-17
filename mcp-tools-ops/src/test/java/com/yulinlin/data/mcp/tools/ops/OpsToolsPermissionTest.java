package com.yulinlin.data.mcp.tools.ops;

import com.yulinlin.data.mcp.tools.ops.process.ProcessControlService;
import com.yulinlin.data.mcp.tools.ops.process.ProcessOverviewService;
import com.yulinlin.data.mcp.tools.ops.task.CommandTasks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.yulinlin.data.mcp.tools.ops.OpsTestSupport.Stack.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 经完整链路（令牌认证 → Schema 校验 → 授权 → 工具）验证按实例的运维权限：
 * command_execute / task_cancel 需要 host:{instance}:exec，process_stop 需要 host:{instance}:process-stop，
 * 由令牌 scope 收窄、由账号权限兜底；只能访问自己凭证的任务，其他凭证的任务需要 mcp:*:manage。
 */
class OpsToolsPermissionTest extends OpsTestSupport {
    @TempDir Path directory;
    final AtomicInteger starts = new AtomicInteger();
    final List<FakeProcess> processes = new ArrayList<>();
    CommandTasks tasks;
    Stack stack;

    @BeforeEach void setup() {
        var p = new OpsToolsProperties();
        p.getCommand().setEnabled(true);
        p.getProcess().setEnabled(true);
        p.getMonitor().setEnabled(true);
        p.getCommand().setOutputDirectory(directory);
        tasks = new CommandTasks(p.getCommand(), "test", NODE, null, new MemoryIdempotencyStore(), null, (command, cwd) -> {
            starts.incrementAndGet();
            var process = new FakeProcess("out");
            processes.add(process);
            return process;
        }, null, JSON);
        tasks.recover();
        var controls = new ProcessControlService();
        var access = new OpsAccess((account, permission) -> stack.env.authorizer.check(account, permission), NODE);
        stack = new Stack(List.of(new OpsTools(p, access, tasks, new ProcessOverviewService(controls), controls, JSON)));
    }

    @AfterEach void close() {
        processes.forEach(FakeProcess::finish);
        tasks.close();
    }

    String execute(String token) throws Exception {
        return execute(token, "echo hi");
    }

    String execute(String token, String command) throws Exception {
        return data(stack.call(token, "command_execute", "{\"command\":" + JSON.valueToTree(command) + ",\"cwd\":" + JSON.valueToTree(directory.toString()) + "}"))
                .path("id").asText();
    }

    void awaitStarts(int n) {
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> { while (starts.get() < n) Thread.sleep(5); });
    }

    @Test void restrictedTokenCannotStartCommand() throws Exception {
        String readOnly = stack.token(List.of("server_info", "host:" + NODE + ":read"));
        assertEquals(List.of("server_info"), OpsToolSchemaTest.names(stack.tools(readOnly)));
        assertFalse(stack.call(readOnly, "server_info", "{}").path("isError").asBoolean());
        assertEquals(403, stack.rpc(readOnly, "tools/call", Map.of("name", "command_execute", "arguments", Map.of("command", "echo")))
                .path("_status").asInt(), "没有工具权限：协议层 403");

        String noHost = stack.token(List.of("command_execute"));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(noHost, "command_execute", "{\"command\":\"echo\"}")), "缺少 host:node-1:exec");
        String otherHost = stack.token(List.of("command_execute", "host:node-2:exec"));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(otherHost, "command_execute", "{\"command\":\"echo\"}")), "其他实例的权限");
        assertEquals(0, starts.get());

        String exec = stack.token(List.of("command_execute", "task_*", "host:" + NODE + ":exec"));
        assertEquals(32, execute(exec).length());
        awaitStarts(1);
    }

    @Test void accountPermissionStillApplies() throws Exception {
        String token = stack.token(null);
        stack.env.authorizer.denied.add("host:" + NODE + ":exec");
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(token, "command_execute", "{\"command\":\"echo\"}")));
        stack.env.authorizer.denied.add("host:" + NODE + ":process-stop");
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(token, "process_stop",
                "{\"pid\":1,\"identity\":\"2026-01-01T00:00:00Z\",\"confirm\":true}")));
        stack.env.authorizer.denied.add("host:" + NODE + ":process-read");
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(token, "process_list", "{}")));
        assertEquals(0, starts.get());
    }

    @Test void tasksAreVisibleOnlyToTheirCredentialUnlessManager() throws Exception {
        List<String> scope = List.of("command_execute", "task_*", "host:" + NODE + ":exec");
        String a = stack.token(scope), b = stack.token(scope), admin = stack.token(null);
        String id = execute(a);

        assertEquals(1, data(stack.call(a, "task_list", "{}")).size());
        assertEquals(0, data(stack.call(b, "task_list", "{}")).size(), "B 看不到 A 的任务");
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(b, "task_get", "{\"id\":\"" + id + "\"}")));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(b, "task_output", "{\"id\":\"" + id + "\"}")));
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(b, "task_cancel", "{\"id\":\"" + id + "\"}")));

        assertEquals(id, data(stack.call(admin, "task_get", "{\"id\":\"" + id + "\"}")).path("id").asText(), "mcp:*:manage 可查看");
        assertEquals(1, data(stack.call(admin, "task_list", "{}")).size());
        stack.env.authorizer.manage = false;
        assertEquals("PERMISSION_DENIED", errorCode(stack.call(admin, "task_get", "{\"id\":\"" + id + "\"}")));

        assertEquals("cancelling", data(stack.call(a, "task_cancel", "{\"id\":\"" + id + "\"}")).path("state").asText());
    }

    @Test void requestIdIsOfferedWithIdempotencyAndInvalidArgumentsHaveFields() throws Exception {
        String token = stack.token(null);
        var tools = stack.tools(token);
        assertTrue(tools.get(1).path("inputSchema").path("properties").has("requestId"));
        String args = "{\"command\":\"deploy\",\"cwd\":" + JSON.valueToTree(directory.toString()) + ",\"requestId\":\"r-1\"}";
        String first = data(stack.call(token, "command_execute", args)).path("id").asText();
        assertEquals(first, data(stack.call(token, "command_execute", args)).path("id").asText());
        awaitStarts(1);
        Thread.sleep(50);
        assertEquals(1, starts.get(), "同一 requestId 只启动一次");

        var bad = stack.call(token, "command_execute", "{\"command\":\"ls\",\"cwd\":\"relative\"}");
        assertEquals("INVALID_ARGUMENT", errorCode(bad));
        assertEquals("cwd", bad.path("structuredContent").path("error").path("fields").get(0).path("path").asText());
        assertEquals("NOT_FOUND", errorCode(stack.call(token, "task_get", "{\"id\":\"" + "f".repeat(32) + "\"}")));
    }

    @Test void auditRecordsCommandAndInstance() throws Exception {
        String token = stack.token(null);
        execute(token, "systemctl restart nginx");
        var event = stack.audit.events.stream().filter(e -> "command_execute".equals(e.tool())).findFirst().orElseThrow();
        assertEquals(NODE, event.target().get("instance"));
        assertEquals("systemctl restart nginx", event.target().get("command"));
    }
}
