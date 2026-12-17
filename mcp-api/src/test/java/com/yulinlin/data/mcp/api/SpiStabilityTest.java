package com.yulinlin.data.mcp.api;

import org.junit.jupiter.api.Test;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 规范模块里每个公开的接口 / 注解都必须声明稳定性（{@link McpSpi}），避免扩展点在没有承诺的情况下被外部依赖。 */
class SpiStabilityTest {
    @Test void everyPublicInterfaceDeclaresItsStability() throws Exception {
        var root = Path.of("target/classes");
        var missing = new ArrayList<String>();
        int checked = 0;
        try (var files = Files.walk(root.resolve("com/yulinlin/data/mcp/api"))) {
            for (var file : files.filter(f -> f.toString().endsWith(".class") && !f.getFileName().toString().contains("$")).toList()) {
                String relative = root.relativize(file).toString().replace(java.io.File.separatorChar, '.');
                String name = relative.substring(0, relative.length() - ".class".length());
                var type = Class.forName(name);
                if (!Modifier.isPublic(type.getModifiers()) || !type.isInterface()) continue;
                if (type == McpSpi.class || type == McpInternal.class) continue;
                checked++;
                if (!type.isAnnotationPresent(McpSpi.class)) missing.add(name);
            }
        }
        assertTrue(checked > 20, "扫描到的接口数量异常: " + checked);
        assertEquals(List.of(), missing, "缺少 @McpSpi 的公开接口");
    }

    @Test void experimentalSpisAreTheOnesForLaterPhases() {
        var experimental = List.of(com.yulinlin.data.mcp.api.store.TaskStore.class, com.yulinlin.data.mcp.api.task.TaskProvider.class,
                com.yulinlin.data.mcp.api.cluster.TaskLease.class, com.yulinlin.data.mcp.api.store.IdempotencyStore.class);
        for (var type : experimental) assertEquals(McpSpi.Stability.EXPERIMENTAL, type.getAnnotation(McpSpi.class).value(), type.getName());
        assertEquals(McpSpi.Stability.STABLE, com.yulinlin.data.mcp.api.store.TokenStore.class.getAnnotation(McpSpi.class).value());
        assertEquals(McpSpi.Stability.STABLE, com.yulinlin.data.mcp.api.prompt.PromptProvider.class.getAnnotation(McpSpi.class).value());
    }
}
