package com.yulinlin.data.mcp.api.tool;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.Collection;
import java.util.Set;

/** 显式注册工具。工具模块（mcp-tools-*）通过它提供工具，并可以给 initialize 的 instructions 补充一段说明。 */
@FunctionalInterface
@McpSpi
public interface ToolProvider {
    Collection<ToolDefinition> tools();

    /**
     * 本 Provider 的工具怎么用。visibleTools 是当前调用方能看到的全部工具名；
     * 本 Provider 的工具都不可见时应返回 null，避免模型读到用不了的工具说明。
     */
    default String instructions(Set<String> visibleTools) { return null; }
}
