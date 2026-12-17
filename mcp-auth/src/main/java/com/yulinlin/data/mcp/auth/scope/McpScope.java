package com.yulinlin.data.mcp.auth.scope;

import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.PermissionPattern;
import com.yulinlin.data.mcp.api.security.Scope;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 凭证访问范围。每项是权限模式 {@code type:id:action}（每段可用 {@code *} 通配、{@code |} 备选），另有三种简写：
 * <ul>
 *   <li>{@code *}：不收窄，规范写法 {@code *:*:*}，不能与其他项混用</li>
 *   <li>不含冒号的工具名或前缀通配，例如 {@code echo}、{@code netdisk.*}：等价于 {@code tool:echo:invoke}</li>
 *   <li>{@code @readonly}：只读工具声明的全部权限</li>
 * </ul>
 * 保存和返回的都是规范写法。scope 只做收窄，最终仍由 McpAuthorizer 判断账号本身是否拥有权限。
 */
public final class McpScope implements Scope {
    public static final String ALL = "*:*:*";
    public static final String READ_ONLY = "@readonly";
    private static final Pattern TOOL = Pattern.compile("[A-Za-z0-9_.*-]{1,128}");

    private final List<String> entries;
    private final List<PermissionPattern> patterns;
    private final boolean readOnly;

    private McpScope(List<String> entries) {
        this.entries = entries;
        this.readOnly = entries.contains(READ_ONLY);
        this.patterns = entries.stream().filter(e -> !e.equals(READ_ONLY)).map(PermissionPattern::parse).toList();
    }

    public static McpScope parse(Collection<String> entries) { return new McpScope(normalize(entries)); }

    /** null 视为 {@code *}；返回去重后的规范写法。 */
    public static List<String> normalize(Collection<String> entries) {
        if (entries == null) return List.of(ALL);
        if (entries.size() > 256) throw new IllegalArgumentException("范围最多 256 项");
        var result = new LinkedHashSet<String>();
        for (String raw : entries) {
            if (raw == null || raw.isBlank()) throw new IllegalArgumentException("范围项不能为空");
            result.add(canonical(raw.strip()));
        }
        if (result.isEmpty()) throw new IllegalArgumentException("范围不能为空");
        if (result.contains(ALL) && result.size() > 1) throw new IllegalArgumentException("* 不能和其他范围混用");
        return List.copyOf(result);
    }

    private static String canonical(String entry) {
        if (entry.equals("*")) return ALL;
        if (entry.equals(READ_ONLY)) return READ_ONLY;
        if (entry.indexOf(':') < 0) {
            if (!TOOL.matcher(entry).matches()) throw new IllegalArgumentException("无效的范围: " + entry);
            return "tool:" + entry + ":invoke";
        }
        try {
            return PermissionPattern.parse(entry).toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("无效的范围: " + entry);
        }
    }

    @Override
    public boolean covers(Permission permission, boolean readOnlyTool) {
        if (permission == null) return false;
        if (readOnly && readOnlyTool) return true;
        for (var pattern : patterns) if (pattern.matches(permission)) return true;
        return false;
    }

    @Override public List<String> entries() { return entries; }

    /** 不含通配的具体权限，签发时逐项校验账号是否拥有。 */
    public List<Permission> exactPermissions() {
        return patterns.stream().filter(PermissionPattern::exact).map(PermissionPattern::toPermission).toList();
    }

    @Override public String toString() { return "McpScope" + entries; }
}
