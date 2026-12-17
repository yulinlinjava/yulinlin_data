package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpInternal;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.resource.ResourceContent;
import com.yulinlin.data.mcp.api.resource.ResourceProvider;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.server.Access;
import com.yulinlin.data.mcp.server.McpExchange;
import java.util.*;

/** resources/list、resources/read，按 {@link ResourceProvider#permissions(String)}（默认 {@code resource:<uri>:read}）过滤与授权。 */
@McpInternal
public final class ResourceMethods implements MethodHandler {
    private final ObjectMapper json;
    private final List<ResourceProvider> providers;
    private final Access access;
    private final String applicationId;
    private final String instanceId;

    public ResourceMethods(ObjectMapper json, List<ResourceProvider> providers, Access access, String applicationId, String instanceId) {
        this.json = json;
        this.providers = List.copyOf(providers);
        this.access = access;
        this.applicationId = applicationId;
        this.instanceId = instanceId;
    }

    @Override public Set<String> methods() { return Set.of("resources/list", "resources/read"); }

    @Override
    public JsonNode handle(McpExchange exchange) throws Exception {
        var subject = exchange.requireSubject();
        var result = json.createObjectNode();
        if ("resources/list".equals(exchange.method())) {
            var array = result.putArray("resources");
            for (var provider : providers)
                for (var resource : provider.list(subject))
                    if (allowed(subject, provider, resource.uri())) array.add(json.valueToTree(resource));
            return result;
        }
        var params = exchange.params();
        if (!params.path("uri").isTextual()) throw McpException.invalidParams("Resource uri required");
        String uri = params.path("uri").asText();
        var provider = providers.stream().filter(p -> p.handles(uri)).findFirst()
                .orElseThrow(() -> new McpException(200, -32002, "Resource not found", Map.of("uri", uri), 0));
        List<Permission> required;
        try { required = provider.permissions(uri); }
        catch (IllegalArgumentException e) { throw McpException.invalidParams(e.getMessage()); }
        for (var permission : required)
            if (!access.allowed(subject, permission, true)) throw McpException.forbidden("无此资源读取权限: " + permission);
        var context = new McpCallContext(applicationId, instanceId, exchange.requestId(), subject, null, true);
        List<ResourceContent> contents;
        try {
            contents = McpCallContext.callWith(context, () -> provider.read(subject, uri));
        } catch (McpToolException | IllegalArgumentException e) {
            throw McpException.invalidParams(e.getMessage());
        }
        var array = result.putArray("contents");
        for (var content : contents) array.add(json.valueToTree(content));
        return result;
    }

    private boolean allowed(com.yulinlin.data.mcp.api.security.Subject subject, ResourceProvider provider, String uri) {
        try {
            for (var permission : provider.permissions(uri)) if (!access.allowed(subject, permission, true)) return false;
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
