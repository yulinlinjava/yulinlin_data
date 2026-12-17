package com.yulinlin.data.mcp.api.store;

import com.yulinlin.data.mcp.api.McpSpi;

/** 全局设置（yulinlin_mcp_setting），按 applicationId 隔离。 */
@McpSpi
public interface SettingStore {
    String ENABLED = "enabled";

    default void initialize() { }

    /** 不存在时返回 null。 */
    String get(String key);

    void put(String key, String value);
}
