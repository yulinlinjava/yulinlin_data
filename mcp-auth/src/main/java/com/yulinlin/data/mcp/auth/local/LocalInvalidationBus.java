package com.yulinlin.data.mcp.auth.local;

import com.yulinlin.data.mcp.api.cluster.InvalidationBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** 进程内失效广播：同步投递给本实例的订阅者。多实例部署时用 mcp-cluster-redis 替换。 */
public final class LocalInvalidationBus implements InvalidationBus {
    private static final Logger log = LoggerFactory.getLogger(LocalInvalidationBus.class);
    private final Map<String, List<Consumer<String>>> listeners = new ConcurrentHashMap<>();

    @Override
    public void publish(String topic, String key) {
        for (var listener : listeners.getOrDefault(topic, List.of())) {
            try { listener.accept(key); }
            catch (RuntimeException e) { log.warn("MCP 失效通知处理失败 topic={}", topic, e); }
        }
    }

    @Override
    public AutoCloseable subscribe(String topic, Consumer<String> listener) {
        var list = listeners.computeIfAbsent(topic, t -> new CopyOnWriteArrayList<>());
        list.add(listener);
        return () -> list.remove(listener);
    }
}
