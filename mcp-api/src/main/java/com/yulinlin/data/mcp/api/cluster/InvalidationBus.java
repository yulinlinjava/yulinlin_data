package com.yulinlin.data.mcp.api.cluster;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.function.Consumer;

/** 缓存失效广播。默认只在本进程内投递；多实例时由 mcp-cluster-redis 提供跨实例实现。 */
@McpSpi
public interface InvalidationBus {
    String TOKEN = "mcp.token";
    String SETTING = "mcp.setting";
    String ACCOUNT = "mcp.account";

    /** 投递失败只影响其他实例的可见延迟（最多到缓存过期），不得抛异常。 */
    void publish(String topic, String key);

    /** 返回值关闭即取消订阅。 */
    AutoCloseable subscribe(String topic, Consumer<String> listener);
}
