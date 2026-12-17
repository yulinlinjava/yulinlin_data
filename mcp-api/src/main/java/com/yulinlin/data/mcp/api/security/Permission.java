package com.yulinlin.data.mcp.api.security;

import java.util.regex.Pattern;

/**
 * 权限三元组 {@code type:id:action}，例如 {@code tool:data.query:invoke}、{@code data:orders:read}、
 * {@code resource:data://orders/1:read}、{@code mcp:*:use}。id 可以包含冒号（如资源 URI）：
 * 第一个冒号之前是 type，最后一个冒号之后是 action，中间全部是 id。
 */
public record Permission(String type, String id, String action) {
    static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    public static final Permission MCP_USE = new Permission("mcp", "*", "use");
    public static final Permission MCP_MANAGE = new Permission("mcp", "*", "manage");

    public Permission {
        if (type == null || !NAME.matcher(type).matches()) throw new IllegalArgumentException("无效的权限类型: " + type);
        if (action == null || !NAME.matcher(action).matches()) throw new IllegalArgumentException("无效的权限动作: " + action);
        if (!validId(id)) throw new IllegalArgumentException("无效的权限 id: " + id);
    }

    public static Permission of(String type, String id, String action) { return new Permission(type, id, action); }

    /** 调用工具的基础权限 {@code tool:<name>:invoke}。 */
    public static Permission tool(String name) { return new Permission("tool", name, "invoke"); }

    public static Permission resource(String uri) { return new Permission("resource", uri, "read"); }

    public static Permission prompt(String name) { return new Permission("prompt", name, "get"); }

    public static Permission parse(String text) {
        String[] parts = split(text);
        return new Permission(parts[0], parts[1], parts[2]);
    }

    static String[] split(String text) {
        if (text == null) throw new IllegalArgumentException("权限不能为空");
        int first = text.indexOf(':'), last = text.lastIndexOf(':');
        if (first <= 0 || last == first || last == text.length() - 1)
            throw new IllegalArgumentException("权限必须是 type:id:action 格式: " + text);
        return new String[]{text.substring(0, first), text.substring(first + 1, last), text.substring(last + 1)};
    }

    static boolean validId(String id) {
        return id != null && !id.isEmpty() && id.length() <= 256 && id.chars().allMatch(c -> c > 32 && c < 127);
    }

    @Override public String toString() { return type + ":" + id + ":" + action; }
}
