package com.yulinlin.data.mcp.api.security;

/**
 * 权限匹配模式。每段可以使用 {@code *} 通配任意字符（含空），也可以用 {@code |} 列出备选，
 * 例如 {@code tool:netdisk.*:invoke}、{@code data:orders:read|write}、{@code *:*:*}。
 */
public record PermissionPattern(String type, String id, String action) {
    public PermissionPattern {
        for (String segment : new String[]{type, action})
            if (segment == null || !segment.matches("[A-Za-z0-9_.\\-*|]{1,64}")) throw new IllegalArgumentException("无效的权限模式段: " + segment);
        if (!Permission.validId(id)) throw new IllegalArgumentException("无效的权限模式 id: " + id);
    }

    public static PermissionPattern parse(String text) {
        String[] parts = Permission.split(text);
        return new PermissionPattern(parts[0], parts[1], parts[2]);
    }

    public static PermissionPattern of(Permission permission) {
        return new PermissionPattern(permission.type(), permission.id(), permission.action());
    }

    public boolean matches(Permission permission) {
        return permission != null && segment(type, permission.type()) && segment(id, permission.id()) && segment(action, permission.action());
    }

    /** 不含通配和备选，可以转换成具体权限。 */
    public boolean exact() { return !toString().contains("*") && !toString().contains("|"); }

    public Permission toPermission() {
        if (!exact()) throw new IllegalStateException("不是具体权限: " + this);
        return new Permission(type, id, action);
    }

    private static boolean segment(String pattern, String value) {
        for (String option : pattern.split("\\|", -1)) if (glob(option, value)) return true;
        return false;
    }

    /** {@code *} 匹配任意字符序列，其余字符精确匹配。 */
    static boolean glob(String pattern, String value) {
        int p = 0, v = 0, star = -1, mark = 0;
        while (v < value.length()) {
            if (p < pattern.length() && pattern.charAt(p) != '*' && pattern.charAt(p) == value.charAt(v)) { p++; v++; }
            else if (p < pattern.length() && pattern.charAt(p) == '*') { star = p++; mark = v; }
            else if (star >= 0) { p = star + 1; v = ++mark; }
            else return false;
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') p++;
        return p == pattern.length();
    }

    @Override public String toString() { return type + ":" + id + ":" + action; }
}
