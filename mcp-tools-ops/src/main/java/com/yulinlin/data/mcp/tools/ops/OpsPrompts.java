package com.yulinlin.data.mcp.tools.ops;

import com.yulinlin.data.mcp.api.prompt.*;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.List;
import java.util.Map;

/**
 * 运维工具的内置提示词模板。服务端统一要求 {@code prompt:<name>:get}，并且调用方能调用 server_info 和 process_list；
 * host 权限仍在调用工具时校验。
 */
public final class OpsPrompts implements PromptProvider {
    public static final String DIAGNOSE_LOAD = "ops.diagnose_load";

    private final String instanceId;
    private final PromptDescriptor descriptor;

    public OpsPrompts(String instanceId) {
        this.instanceId = instanceId;
        this.descriptor = new PromptDescriptor(DIAGNOSE_LOAD, "排查服务器负载",
                "排查实例 " + instanceId + " 的 CPU、内存、磁盘负载高的原因：先只读收集信息，给出结论和建议，任何变更都先征得同意",
                List.of(new PromptArgument("symptom", "看到的现象，例如“接口变慢”“CPU 一直 100%”“磁盘快满了”；不填则做全面检查", false)));
    }

    @Override public List<PromptDescriptor> list(Subject subject) { return List.of(descriptor); }

    @Override public boolean handles(String name) { return DIAGNOSE_LOAD.equals(name); }

    @Override public List<String> requiredTools(String name) {
        return DIAGNOSE_LOAD.equals(name) ? List.of("server_info", "process_list") : List.of();
    }

    @Override
    public PromptResult get(Subject subject, String name, Map<String, String> arguments) {
        if (!DIAGNOSE_LOAD.equals(name)) throw new IllegalArgumentException("未知提示词: " + name);
        String symptom = arguments.get("symptom");
        String goal = symptom == null || symptom.isBlank() ? "做一次全面的负载检查。" : "现象：" + symptom.trim();
        return new PromptResult(descriptor.description(), List.of(PromptMessage.user("""
                请排查服务器实例 %s 的负载问题。%s

                只读收集信息，按顺序进行：
                1. 用 server_info 查看 CPU 核数与负载、内存、各磁盘使用率和网卡，先判断瓶颈在 CPU、内存还是磁盘。
                2. 用 process_list 按 CPU、内存排序查看占用最高的进程，结合启动参数判断它们是什么服务。
                3. 如果可以使用 command_execute，只执行只读、非交互的命令进一步确认，例如 top -b -n 1、free -m、df -h、du -sh <目录>、iostat、tail 日志；用 task_get / task_output 读取结果。不要执行需要交互输入的命令。
                4. 给出结论：瓶颈是什么、可能的原因、依据的数据。

                任何变更（停止进程、清理文件、重启服务、修改配置）都只作为建议列出，说明影响，等我明确同意后再做；停止进程必须用 process_list 返回的 stopIdentity。
                """.formatted(instanceId, goal))));
    }
}
