package com.yulinlin.data.mcp.api.resource;

/** resources/list 中的一项。读取需要权限 {@code resource:<uri>:read}。 */
public record ResourceDescriptor(String uri, String name, String description, String mimeType) {
    public ResourceDescriptor {
        if (uri == null || uri.isBlank()) throw new IllegalArgumentException("资源 uri 不能为空");
        name = name == null ? uri : name;
    }
}
