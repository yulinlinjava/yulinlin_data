package com.yulinlin.data.mcp.server.method;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * initialize / server/discover 返回的 instructions：客户端会把它放进模型上下文。配置了
 * {@code yulinlin.mcp.instructions} 时原样返回；否则由通用开头、各 Provider 按可见工具补充的段落、通用结尾组成。
 */
public final class McpInstructions {
    private McpInstructions() { }

    public static String of(String configured, String applicationId, Collection<String> visibleTools, List<String> sections) {
        if (configured != null && !configured.isBlank()) return configured.strip();
        var lines = new ArrayList<String>();
        lines.add("这是应用 " + applicationId + " 的 MCP 服务，当前凭证可用 " + visibleTools.size()
                + " 个工具；每个工具的用途、参数和返回值以 tools/list 中的说明为准，不要猜测参数。"
                + "数据范围和权限由服务端控制，被拒绝时不要换方式绕过。");
        for (String section : sections) if (section != null && !section.isBlank()) lines.add(section.strip());
        lines.add("工具失败时查看 structuredContent.error：INVALID_ARGUMENT 按 fields 修正参数；OUTCOME_UNKNOWN 表示写操作可能已执行，先查询确认当前状态，不要自动重试。");
        return String.join("\n", lines);
    }
}
