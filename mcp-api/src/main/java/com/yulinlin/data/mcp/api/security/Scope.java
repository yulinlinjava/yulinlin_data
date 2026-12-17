package com.yulinlin.data.mcp.api.security;

import com.yulinlin.data.mcp.api.McpSpi;

import java.util.List;

/** 凭证的访问范围：只能收窄账号本身的权限，最终仍需 {@link McpAuthorizer} 通过。解析规则见 mcp-auth 的 McpScope。 */
@McpSpi
public interface Scope {
    /**
     * @param readOnlyTool 本次请求权限的工具是否只读（{@code @readonly} 只覆盖只读工具声明的权限）
     */
    boolean covers(Permission permission, boolean readOnlyTool);

    /** 规范写法，用于展示和保存。 */
    List<String> entries();

    /** 不收窄（等价于 {@code *:*:*}）。 */
    static Scope unrestricted() {
        return new Scope() {
            public boolean covers(Permission permission, boolean readOnlyTool) { return true; }
            public List<String> entries() { return List.of("*:*:*"); }
            @Override public String toString() { return "Scope[*:*:*]"; }
        };
    }
}
