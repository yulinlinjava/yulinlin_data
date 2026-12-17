package com.yulinlin.data.mcp.api.tool;

import java.util.LinkedHashMap;
import java.util.Map;

/** 工具行为提示，映射到协议的 {@code annotations}（readOnlyHint / destructiveHint / idempotentHint / openWorldHint）。 */
public record ToolHints(boolean readOnly, boolean destructive, boolean idempotent, boolean openWorld) {
    public ToolHints {
        if (readOnly) { destructive = false; idempotent = true; }
    }

    public static ToolHints readOnlyTool() { return new ToolHints(true, false, true, false); }

    public static ToolHints writeTool() { return new ToolHints(false, true, false, false); }

    public Map<String, Object> annotations() {
        var map = new LinkedHashMap<String, Object>();
        map.put("readOnlyHint", readOnly);
        map.put("destructiveHint", destructive);
        map.put("idempotentHint", idempotent);
        map.put("openWorldHint", openWorld);
        return map;
    }
}
