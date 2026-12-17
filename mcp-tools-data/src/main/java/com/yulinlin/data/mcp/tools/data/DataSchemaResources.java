package com.yulinlin.data.mcp.tools.data;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.resource.ResourceContent;
import com.yulinlin.data.mcp.api.resource.ResourceDescriptor;
import com.yulinlin.data.mcp.api.resource.ResourceProvider;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.*;

/**
 * 表结构资源：
 * <ul>
 *   <li>{@code data://{group}/schema}：表 / 视图（JDBC）或索引（Elasticsearch）清单；</li>
 *   <li>{@code data://{group}/schema/{table}}：一张表 / 一个索引的字段（名称不区分大小写，必须完全一致）。</li>
 * </ul>
 * resources/list 只列出每个组的清单资源（列表时不查库），且只列出调用方有 {@code data:<group>:read} 权限的组；
 * 读取时同样要求 {@code data:<group>:read}（通过 {@link #permissions(String)} 交给服务端统一授权，不另外要求 resource 权限）。
 */
public class DataSchemaResources implements ResourceProvider {
    public static final String PREFIX = "data://";
    private static final String MIME = "application/json";
    private final DataService data;
    private final DataAccess access;
    private final ObjectMapper json;

    public DataSchemaResources(DataService data, DataAccess access, ObjectMapper json) {
        this.data = data;
        this.access = access;
        this.json = json;
    }

    public static String uri(String group) { return PREFIX + group + "/schema"; }

    public static String uri(String group, String table) { return uri(group) + "/" + table; }

    @Override
    public List<ResourceDescriptor> list(Subject subject) {
        var result = new ArrayList<ResourceDescriptor>();
        for (var source : data.sources().values()) {
            if (!access.canRead(subject, source.group(), true)) continue;
            String what = source.kind() == DataKind.JDBC ? "表和视图" : "索引";
            result.add(new ResourceDescriptor(uri(source.group()), source.group() + " 的" + what,
                    "数据源组 " + source.group() + "（" + source.kind().label() + "）的" + what + "清单；单个对象的字段读取 "
                            + uri(source.group(), "{table}"), MIME));
        }
        return result;
    }

    @Override
    public boolean handles(String uri) { return uri != null && uri.startsWith(PREFIX); }

    /** 资源地址拆成数据源组和表名（表清单资源的 table 为 null）。 */
    record Address(String group, String table) {
        static Address parse(String uri) {
            String rest = uri == null || !uri.startsWith(PREFIX) ? "" : uri.substring(PREFIX.length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
                String group = rest.substring(0, slash), path = rest.substring(slash + 1);
                if (path.equals("schema")) return new Address(group, null);
                if (path.startsWith("schema/") && path.length() > "schema/".length()) return new Address(group, path.substring("schema/".length()));
            }
            throw new IllegalArgumentException("资源地址应为 data://{group}/schema 或 data://{group}/schema/{table}: " + uri);
        }
    }

    /** 与 data.schema 工具相同：{@code data:<group>:read}，不另外要求 {@code resource:<uri>:read}。 */
    @Override
    public List<Permission> permissions(String uri) { return List.of(DataAccess.read(Address.parse(uri).group())); }

    @Override
    public List<ResourceContent> read(Subject subject, String uri) throws Exception {
        var address = Address.parse(uri);
        String group = address.group(), table = address.table();
        if (!access.canRead(subject, group, true))
            throw McpException.forbidden("没有数据源组 " + group + " 的读权限（data:" + group + ":read）");
        var schema = new LinkedHashMap<>(data.schema(group, table));
        if (table != null) {
            String key = schema.containsKey("tables") ? "tables" : "indices";
            var exact = ((List<?>) schema.getOrDefault(key, List.of())).stream()
                    .filter(item -> item instanceof Map<?, ?> m && table.equalsIgnoreCase(String.valueOf(m.get("name"))))
                    .toList();
            if (exact.isEmpty()) throw McpToolException.notFound("数据源组 " + group + " 中没有名为 " + table + " 的表或索引");
            schema.put(key, exact);
            schema.remove("hint");
        }
        return List.of(new ResourceContent(uri, MIME, json.writeValueAsString(schema)));
    }
}
