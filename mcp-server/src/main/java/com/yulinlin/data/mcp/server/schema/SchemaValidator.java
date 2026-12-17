package com.yulinlin.data.mcp.server.schema;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.Dialects;
import com.yulinlin.data.mcp.api.error.FieldError;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** JSON Schema 2020-12 编译与校验，错误转换为字段路径（例如 {@code items[0].id}）。 */
public final class SchemaValidator {
    private static final int MAX_ERRORS = 20;
    private final SchemaRegistry registry = SchemaRegistry.withDialect(Dialects.getDraft202012());
    private final Schema meta = registry.getSchema(SchemaLocation.of(Dialects.getDraft202012().getId()));

    public Compiled compile(JsonNode schema) {
        if (schema == null || !schema.isObject()) throw new IllegalArgumentException("Invalid MCP JSON Schema");
        if (!meta.validate(schema.toString(), InputFormat.JSON).isEmpty()) throw new IllegalArgumentException("Invalid MCP JSON Schema");
        return new Compiled(registry.getSchema(schema.toString(), InputFormat.JSON));
    }

    public static final class Compiled {
        private final Schema schema;

        private Compiled(Schema schema) { this.schema = schema; }

        public List<FieldError> validate(JsonNode value) {
            var errors = new LinkedHashSet<FieldError>();
            for (var error : schema.validate(value)) {
                String path = path(error.getInstanceLocation() == null ? "" : error.getInstanceLocation().toString());
                if (error.getProperty() != null && ("required".equals(error.getKeyword()) || "additionalProperties".equals(error.getKeyword())))
                    path = path.isEmpty() ? error.getProperty() : path + "." + error.getProperty();
                errors.add(new FieldError(path, reason(error.getKeyword(), error.getMessage())));
                if (errors.size() >= MAX_ERRORS) break;
            }
            return new ArrayList<>(errors);
        }

        /** 实例位置（JSON Pointer {@code /items/0/id} 或 JSONPath {@code $.items[0].id}）→ {@code items[0].id}。 */
        static String path(String location) {
            if (location.isEmpty() || location.equals("$") || location.equals("/")) return "";
            if (location.startsWith("$.")) return location.substring(2);
            if (location.startsWith("$")) return location.substring(1);
            if (!location.startsWith("/")) return location;
            var path = new StringBuilder();
            for (String raw : location.substring(1).split("/", -1)) {
                String segment = raw.replace("~1", "/").replace("~0", "~");
                if (!segment.isEmpty() && segment.chars().allMatch(Character::isDigit)) path.append('[').append(segment).append(']');
                else path.append(path.isEmpty() ? "" : ".").append(segment);
            }
            return path.toString();
        }

        private static String reason(String keyword, String message) {
            if (keyword == null) return message;
            return switch (keyword) {
                case "required" -> "必填";
                case "additionalProperties" -> "不允许的字段";
                case "type" -> "类型不正确: " + message;
                default -> message;
            };
        }
    }
}
