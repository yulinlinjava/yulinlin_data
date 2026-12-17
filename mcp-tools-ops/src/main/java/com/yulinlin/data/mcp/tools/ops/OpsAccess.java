package com.yulinlin.data.mcp.tools.ops;

import com.yulinlin.data.mcp.api.security.McpAuthorizer;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.Objects;

/**
 * 运维权限，按实例（{@code yulinlin.mcp.instance-id}）授权：
 * <ul>
 *   <li>{@code host:<instance>:read}：server_info</li>
 *   <li>{@code host:<instance>:process-read}：process_list（含完整启动参数）</li>
 *   <li>{@code host:<instance>:process-stop}：process_stop</li>
 *   <li>{@code host:<instance>:exec}：command_execute、task_cancel</li>
 *   <li>task_list / task_get / task_output 只需工具权限，只能看自己凭证的任务；看其他凭证的任务需要 {@code mcp:*:manage}</li>
 * </ul>
 * 与服务端工具链规则一致：凭证 scope 覆盖 且 账号本身拥有（{@link McpAuthorizer}）。
 */
public final class OpsAccess {
    private final McpAuthorizer authorizer;
    private final String instanceId;

    public OpsAccess(McpAuthorizer authorizer, String instanceId) {
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
        this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
        host("read"); // instance-id 不能作为权限 id 时启动失败
    }

    public String instanceId() { return instanceId; }

    public Permission host(String action) { return Permission.of("host", instanceId, action); }

    public Permission read() { return host("read"); }
    public Permission processRead() { return host("process-read"); }
    public Permission processStop() { return host("process-stop"); }
    public Permission exec() { return host("exec"); }

    /** 能否查看、取消其他凭证创建的任务。 */
    public boolean canManageTasks(Subject subject, boolean readOnlyTool) {
        return subject.scope().covers(Permission.MCP_MANAGE, readOnlyTool) && authorizer.check(subject.account(), Permission.MCP_MANAGE);
    }
}
