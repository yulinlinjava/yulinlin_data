package com.yulinlin.data.mcp.tools.ops;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.server.schema.SchemaValidator;
import com.yulinlin.data.mcp.tools.ops.process.ProcessControlService;
import com.yulinlin.data.mcp.tools.ops.process.ProcessOverviewService;
import com.yulinlin.data.mcp.tools.ops.task.CommandTask;
import com.yulinlin.data.mcp.tools.ops.task.CommandTasks;
import com.yulinlin.data.mcp.tools.ops.task.TaskOutput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.yulinlin.data.mcp.tools.ops.OpsTestSupport.Stack.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 移植自 mcp-ops 的 McpSystemToolSchemaTest：tools/list 的描述、输入默认值和输出 Schema 完整；
 * 真实结果经服务端输出校验（OutputValidationInterceptor）通过；process_list 行使用 current 字段，server_info 不含旧的 netdiskPid。
 */
class OpsToolSchemaTest extends OpsTestSupport {
    final CommandTasks tasks = mock(CommandTasks.class);
    final ProcessOverviewService processes = mock(ProcessOverviewService.class);
    final ProcessControlService controls = mock(ProcessControlService.class);
    OpsTools tools;
    Stack stack;
    String token;

    @BeforeEach void setup() {
        var p = new OpsToolsProperties();
        p.getCommand().setEnabled(true);
        p.getProcess().setEnabled(true);
        p.getMonitor().setEnabled(true);
        p.getCommand().setDefaultTimeoutSeconds(17);
        when(tasks.persistent()).thenReturn(true);
        tools = new OpsTools(p, new OpsAccess((account, permission) -> stack.env.authorizer.check(account, permission), NODE),
                tasks, processes, controls, JSON);
        stack = new Stack(List.of(tools));
        token = stack.token(null);
    }

    @Test void actualToolsListPublishesDescriptionsResultsAndConfiguredDefaults() throws Exception {
        JsonNode list = stack.tools(token);
        assertEquals(List.of("server_info", "command_execute", "task_list", "task_get", "task_output", "task_cancel", "process_list", "process_stop"),
                names(list));
        for (var tool : list) {
            assertFalse(tool.path("description").asText().isBlank(), tool.path("name").asText());
            assertDocumented(tool.path("inputSchema"));
            assertDocumented(tool.path("outputSchema"));
            assertTrue(tool.path("outputSchema").path("properties").has("data"));
        }
        assertEquals(17, list.get(1).path("inputSchema").path("properties").path("timeoutSeconds").path("default").asInt());
        assertFalse(list.get(1).path("inputSchema").path("properties").has("requestId"), "没有 IdempotencyStore 时不提供 requestId");
        assertEquals(16384, list.get(4).path("inputSchema").path("properties").path("limit").path("default").asInt());
        assertTrue(list.get(4).path("outputSchema").path("properties").path("data").path("properties").path("hasMore").path("description").asText().contains("不代表任务已结束"));
        var row = list.get(6).path("outputSchema").path("properties").path("data").path("properties").path("items").path("items").path("properties");
        assertTrue(row.has("current"));
        assertFalse(row.has("netdisk"));
        assertFalse(list.get(0).path("outputSchema").path("properties").path("data").path("properties").has("netdiskPid"));
        assertTrue(list.get(1).path("annotations").path("destructiveHint").asBoolean());
        assertTrue(list.get(0).path("annotations").path("readOnlyHint").asBoolean());
    }

    @Test void realResultsPassServerOutputValidation() throws Exception {
        String id = "a".repeat(32);
        var credential = stack.env.tokens.rows.values().iterator().next().id();
        var task = new CommandTask(id, credential, "echo ok", "/tmp", "queued", 1, null, null, null, null, 17, null, false, NODE, "run");
        when(tasks.start(any(), eq("echo ok"), isNull(), eq(17), isNull())).thenReturn(task);
        when(tasks.get(id)).thenReturn(task);
        when(tasks.list(isNull(), eq(1))).thenReturn(List.of(task));
        when(tasks.cancel(id)).thenReturn(task);
        when(tasks.output(id, 0, 16384)).thenReturn(new TaskOutput("ok", "b2s=", 2, false, true));
        var process = new ProcessOverviewService.Row(42, "java", null, null, null, null, false, null, "protected", null, null, null, null, null, null, null, false);
        when(processes.list("", 1, "memory")).thenReturn(new ProcessOverviewService.Page(List.of(process), 1, 1, 1, 1, false));
        when(controls.stop(42, "observed-start", false, true)).thenReturn(new ProcessControlService.StopResult(42, "requested", false));
        var args = new LinkedHashMap<String, String>();
        args.put("server_info", "{}");
        args.put("command_execute", "{\"command\":\"echo ok\"}");
        args.put("task_list", "{}");
        for (var name : List.of("task_get", "task_output", "task_cancel")) args.put(name, "{\"id\":\"" + id + "\"}");
        args.put("process_list", "{}");
        args.put("process_stop", "{\"pid\":42,\"identity\":\"observed-start\",\"confirm\":true}");
        for (var entry : args.entrySet()) {
            var result = stack.call(token, entry.getKey(), entry.getValue());
            assertNotNull(data(result), entry.getKey());
        }
        assertEquals(1, data(stack.call(token, "task_list", "{}")).size());
        verify(tasks).start(any(), eq("echo ok"), isNull(), eq(17), isNull());
        verify(processes, atLeastOnce()).invalidate();
    }

    @Test void invalidResultsAndNullableFields() throws Exception {
        var schemas = new SchemaValidator();
        var byName = new HashMap<String, SchemaValidator.Compiled>();
        for (var tool : tools.tools()) byName.put(tool.name(), schemas.compile(tool.outputSchema()));
        var task = new CommandTask("a", "c", "echo", "/tmp", "queued", 1, null, null, null, null, 0, null, false, null, null);
        var invalid = JSON.createObjectNode();
        invalid.set("data", JSON.valueToTree(task));
        assertTrue(byName.get("task_get").validate(invalid).isEmpty());
        ((tools.jackson.databind.node.ObjectNode) invalid.get("data")).put("state", "invented");
        assertFalse(byName.get("task_get").validate(invalid).isEmpty());
        invalid.put("warning", "audit incomplete");
        assertTrue(byName.get("task_get").validate(JSON.readTree("""
                {"data":{"id":"a","credentialId":"c","command":"echo","cwd":"/tmp","state":"queued","createdAt":1,"timeoutSeconds":0,"outputTruncated":false},
                 "warning":"audit incomplete"}
                """)).isEmpty());
        assertTrue(byName.get("server_info").validate(JSON.readTree("""
                {"data":{"os":"test","arch":"test","javaVersion":"25","executionUser":"app","processors":1,"loadAverage":-1,"pid":42,"disks":[],"network":[]}}
                """)).isEmpty());
        assertFalse(byName.get("server_info").validate(JSON.readTree("""
                {"data":{"os":"test","arch":"test","javaVersion":"25","executionUser":"app","processors":1,"loadAverage":-1,"pid":42,"disks":[],"network":[],"netdiskPid":1}}
                """)).isEmpty(), "旧字段 netdiskPid 已移除");
    }

    private void assertDocumented(JsonNode schema) {
        assertFalse(schema.path("description").asText().isBlank(), schema.toString());
        schema.path("properties").forEach(this::assertDocumented);
        if (schema.has("items")) assertDocumented(schema.get("items"));
    }

    static List<String> names(JsonNode tools) {
        var names = new ArrayList<String>();
        tools.forEach(t -> names.add(t.path("name").asText()));
        return names;
    }
}
