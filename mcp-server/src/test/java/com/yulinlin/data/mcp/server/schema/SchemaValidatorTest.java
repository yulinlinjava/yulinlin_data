package com.yulinlin.data.mcp.server.schema;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.api.error.FieldError;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SchemaValidatorTest {
    static final ObjectMapper JSON = new ObjectMapper();

    @Test void fieldErrorsUseDottedPathsWithArrayIndexes() throws Exception {
        var schema = new SchemaValidator().compile(JSON.readTree("""
            {"type":"object","required":["items"],"additionalProperties":false,"properties":{
              "items":{"type":"array","items":{"type":"object","required":["id"],"properties":{"id":{"type":"string","minLength":1},"a/b":{"type":"integer"}}}}}}
            """));
        var errors = schema.validate(JSON.readTree("{\"items\":[{\"id\":\"ok\"},{\"id\":\"\",\"a/b\":\"x\"},{}],\"extra\":1}"));
        var paths = errors.stream().map(FieldError::path).toList();
        assertTrue(paths.contains("items[1].id"), paths::toString);
        assertTrue(paths.contains("items[1].a/b"), paths::toString);
        assertTrue(paths.contains("items[2].id"), paths::toString);
        assertTrue(paths.contains("extra"), paths::toString);
        assertEquals(java.util.List.of(), schema.validate(JSON.readTree("{\"items\":[]}")));
        assertEquals("", SchemaValidator.Compiled.path("/"));
        assertEquals("a.b[0]", SchemaValidator.Compiled.path("$.a.b[0]"));
    }
}
