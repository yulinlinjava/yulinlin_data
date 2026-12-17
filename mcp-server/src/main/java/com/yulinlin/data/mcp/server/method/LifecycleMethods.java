package com.yulinlin.data.mcp.server.method;

import com.yulinlin.data.mcp.api.McpInternal;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.server.McpExchange;
import com.yulinlin.data.mcp.server.protocol.McpProtocol;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import java.util.*;
import java.util.function.Supplier;

/** initialize（旧协议）、server/discover（2026-07-28）、ping。 */
@McpInternal
public final class LifecycleMethods implements MethodHandler {
    private final ObjectMapper json;
    private final ToolRegistry tools;
    private final Map<String, Object> serverInfo;
    private final Supplier<Map<String, Object>> capabilities;
    private final String applicationId;
    private final Supplier<String> configuredInstructions;

    public LifecycleMethods(ObjectMapper json, ToolRegistry tools, Map<String, Object> serverInfo,
                            Supplier<Map<String, Object>> capabilities, String applicationId, Supplier<String> configuredInstructions) {
        this.json = json;
        this.tools = tools;
        this.serverInfo = Map.copyOf(serverInfo);
        this.capabilities = capabilities;
        this.applicationId = applicationId;
        this.configuredInstructions = configuredInstructions;
    }

    @Override public Set<String> methods() { return Set.of("initialize", "server/discover", "ping"); }

    @Override
    public JsonNode handle(McpExchange exchange) {
        var params = exchange.params();
        return switch (exchange.method()) {
            case "ping" -> json.createObjectNode();
            case "server/discover" -> {
                if (!exchange.modern()) throw new McpException(200, -32601, "Method not found", Map.of(), 0);
                var result = new LinkedHashMap<String, Object>();
                result.put("supportedVersions", McpProtocol.SUPPORTED);
                result.put("capabilities", capabilities.get());
                result.put("instructions", instructions(exchange));
                yield json.valueToTree(result);
            }
            case "initialize" -> {
                if (exchange.modern()) throw new McpException(404, -32601, "Use server/discover with " + McpProtocol.MODERN, Map.of(), 0);
                if (!params.path("protocolVersion").isTextual() || !params.path("capabilities").isObject() || !params.path("clientInfo").isObject())
                    throw McpException.invalidParams("Invalid initialize parameters");
                String wanted = params.path("protocolVersion").asText();
                String header = exchange.request().header("MCP-Protocol-Version");
                if (header != null && !header.equals(wanted)) throw new McpException(400, -32602, "Protocol version mismatch", Map.of(), 0);
                var result = new LinkedHashMap<String, Object>();
                result.put("protocolVersion", McpProtocol.LEGACY.contains(wanted) ? wanted : McpProtocol.LATEST_LEGACY);
                result.put("capabilities", capabilities.get());
                result.put("serverInfo", serverInfo);
                result.put("instructions", instructions(exchange));
                yield json.valueToTree(result);
            }
            default -> throw new IllegalStateException(exchange.method());
        };
    }

    private String instructions(McpExchange exchange) {
        var visible = tools.visibleNames(exchange.requireSubject());
        return McpInstructions.of(configuredInstructions.get(), applicationId, visible, tools.instructions(visible));
    }
}
