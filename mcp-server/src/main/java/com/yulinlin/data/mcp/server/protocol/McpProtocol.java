package com.yulinlin.data.mcp.server.protocol;

import com.yulinlin.data.mcp.api.McpInternal;

import tools.jackson.databind.JsonNode;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 逐请求的协议版本判定与 2026-07-28 元数据校验。不要把客户端版本保存在单例上。 */
@McpInternal
public final class McpProtocol {
    public static final String MODERN = "2026-07-28";
    public static final String VERSION_KEY = "io.modelcontextprotocol/protocolVersion";
    public static final String CAPABILITIES_KEY = "io.modelcontextprotocol/clientCapabilities";
    public static final String CLIENT_INFO_KEY = "io.modelcontextprotocol/clientInfo";
    public static final String SERVER_INFO_KEY = "io.modelcontextprotocol/serverInfo";
    public static final String LATEST_LEGACY = "2025-11-25";
    public static final List<String> LEGACY = List.of("2025-11-25", "2025-06-18", "2025-03-26");
    public static final List<String> SUPPORTED = List.of(MODERN, "2025-11-25", "2025-06-18", "2025-03-26");

    private McpProtocol() { }

    public record Problem(int code, String message, Map<String, Object> data) {
        Problem(int code, String message) { this(code, message, Map.of()); }
    }

    /** 旧式 initialize 在消息体里协商版本，不按新协议处理。 */
    public static boolean modern(McpRequest request, String method, JsonNode params) {
        if ("initialize".equals(method) && !params.path("_meta").has(VERSION_KEY)) return false;
        return MODERN.equals(request.header("MCP-Protocol-Version")) || params.path("_meta").has(VERSION_KEY);
    }

    /** 返回 null 表示通过。 */
    public static Problem validate(McpRequest request, String method, JsonNode params) {
        String header = request.header("MCP-Protocol-Version");
        if (request.headers("MCP-Protocol-Version").size() > 1) return new Problem(-32020, "Duplicate MCP-Protocol-Version");
        if ("initialize".equals(method) && !params.path("_meta").has(VERSION_KEY)) return null;
        if (header != null && !SUPPORTED.contains(header))
            return new Problem(-32022, "Unsupported protocol version", Map.of("requested", header, "supported", SUPPORTED));
        if (!modern(request, method, params)) return null;
        var meta = params.path("_meta");
        if (!meta.isObject() || !meta.path(VERSION_KEY).isTextual() || !meta.path(CAPABILITIES_KEY).isObject())
            return new Problem(-32602, "Required protocolVersion/clientCapabilities metadata missing or invalid");
        String version = meta.path(VERSION_KEY).asText();
        if (!MODERN.equals(version) || !Objects.equals(header, version))
            return new Problem(-32020, "MCP-Protocol-Version does not match request metadata");
        var client = meta.get(CLIENT_INFO_KEY);
        if (client != null && (!client.isObject() || !client.path("name").isTextual() || !client.path("version").isTextual()))
            return new Problem(-32602, "Invalid clientInfo metadata");
        if (!matches(request, "Mcp-Method", method, false)) return new Problem(-32020, "Missing or mismatched Mcp-Method");
        String field = switch (method) {
            case "tools/call", "prompts/get" -> "name";
            case "resources/read" -> "uri";
            default -> null;
        };
        if (field != null && (!params.path(field).isTextual() || !matches(request, "Mcp-Name", params.path(field).asText(), true)))
            return new Problem(-32020, "Missing or mismatched Mcp-Name");
        return null;
    }

    private static boolean matches(McpRequest request, String name, String expected, boolean encoded) {
        var values = request.headers(name);
        if (values.size() != 1) return false;
        try { return expected.equals(decode(values.getFirst(), encoded)); }
        catch (IllegalArgumentException e) { return false; }
    }

    private static String decode(String value, boolean encoded) {
        if (value.isEmpty() || !value.equals(value.strip()) || value.chars().anyMatch(c -> c < 32 || c > 126))
            throw new IllegalArgumentException();
        if (encoded && value.startsWith("=?base64?") && value.endsWith("?=")) {
            byte[] bytes = Base64.getDecoder().decode(value.substring(9, value.length() - 2));
            try {
                return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException(e);
            }
        }
        return value;
    }
}
