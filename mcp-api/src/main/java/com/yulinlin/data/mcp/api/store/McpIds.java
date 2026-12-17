package com.yulinlin.data.mcp.api.store;

import java.util.UUID;

public final class McpIds {
    private McpIds() { }

    /** 32 位小写十六进制随机 id。 */
    public static String newId() { return UUID.randomUUID().toString().replace("-", ""); }
}
