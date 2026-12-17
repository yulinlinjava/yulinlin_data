package com.yulinlin.data.mcp.auth;

import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.auth.scope.McpScope;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自旧 mcp 模块 McpScopeTest，规范写法改为 type:id:action。 */
class McpScopeTest {
    @Test void normalizesBareNamesWildcardsAndPermissionPatterns() {
        assertEquals(List.of("*:*:*"), McpScope.normalize(null));
        assertEquals(List.of("*:*:*"), McpScope.normalize(List.of("*")));
        assertEquals(List.of("*:*:*"), McpScope.normalize(List.of("*:*:*", "*")));
        assertEquals(List.of("tool:echo:invoke", "tool:netdisk.*:invoke", "@readonly", "resource:file://docs/*:read", "data:orders:read|write"),
                McpScope.normalize(List.of(" echo ", "tool:echo:invoke", "netdisk.*", "@readonly", "resource:file://docs/*:read", "data:orders:read|write")));
        // 规范写法幂等，读回值可以直接再次提交
        var picked = List.of("risk_calibration", "order_query");
        var normalized = McpScope.normalize(picked);
        assertEquals(List.of("tool:risk_calibration:invoke", "tool:order_query:invoke"), normalized);
        assertEquals(normalized, McpScope.normalize(normalized));
        for (var bad : List.<List<String>>of(List.of(), List.of("*", "echo"), List.of("bad name"), List.of("other:x"),
                List.of("resource:x"), List.of(""), Arrays.asList((String) null), List.of("tool:a b:invoke")))
            assertThrows(IllegalArgumentException.class, () -> McpScope.normalize(bad), bad.toString());
        var tooMany = new ArrayList<String>();
        for (int i = 0; i < 257; i++) tooMany.add("t" + i);
        assertThrows(IllegalArgumentException.class, () -> McpScope.normalize(tooMany));
    }

    @Test void matchesExactPrefixAlternativesAndReadOnlyOnlyForReadOnlyTools() {
        var scope = McpScope.parse(List.of("echo", "netdisk.*", "@readonly", "resource:x://a:read", "data:orders:read|write"));
        assertTrue(scope.covers(Permission.tool("echo"), false));
        assertTrue(scope.covers(Permission.tool("netdisk.list"), false));
        assertTrue(scope.covers(Permission.tool("server_info"), true));
        assertTrue(scope.covers(Permission.of("data", "anything", "read"), true), "@readonly 覆盖只读工具声明的全部权限");
        assertFalse(scope.covers(Permission.tool("command_execute"), false));
        assertFalse(scope.covers(Permission.tool("echo2"), false));
        assertTrue(scope.covers(Permission.of("data", "orders", "write"), false));
        assertFalse(scope.covers(Permission.of("data", "orders", "delete"), false));
        assertTrue(scope.covers(Permission.resource("x://a"), false));
        assertFalse(McpScope.parse(List.of("resource:x://a:read")).covers(Permission.tool("echo"), true));
        assertTrue(McpScope.parse(null).covers(Permission.tool("anything"), false));
        assertFalse(scope.covers(null, true));
        assertEquals(List.of(Permission.tool("echo"), Permission.resource("x://a")), scope.exactPermissions());
    }
}
