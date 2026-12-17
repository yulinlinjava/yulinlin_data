package com.yulinlin.data.mcp.api.resource;

import com.yulinlin.data.mcp.api.McpSpi;

import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.List;

/**
 * 资源能力（例如表结构）。服务端按 {@link #permissions(String)} 过滤列表并在读取前逐条授权
 * （凭证 scope 覆盖且账号拥有），默认是 {@code resource:<uri>:read}。
 */
@McpSpi
public interface ResourceProvider {
    List<ResourceDescriptor> list(Subject subject);

    /** 是否由本 Provider 处理该 uri。 */
    boolean handles(String uri);

    List<ResourceContent> read(Subject subject, String uri) throws Exception;

    /**
     * 读取该资源需要的权限，列表过滤与读取前授权都使用。默认 {@code resource:<uri>:read}；
     * 资源属于某个业务对象时可以改用业务权限，例如表结构资源使用 {@code data:<group>:read}，与对应工具的权限一致。
     * uri 无法确定权限时抛 IllegalArgumentException（读取时视为参数错误）。
     */
    default List<Permission> permissions(String uri) { return List.of(Permission.resource(uri)); }
}
