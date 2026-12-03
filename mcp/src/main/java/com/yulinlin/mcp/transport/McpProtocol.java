package com.yulinlin.mcp.transport;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;

/** Per-request protocol selection. Never store a client's version on the singleton transport. */
final class McpProtocol {
    static final String MODERN="2026-07-28", VERSION_KEY="io.modelcontextprotocol/protocolVersion";
    static final List<String> LEGACY=List.of("2025-11-25","2025-06-18","2025-03-26");
    static final List<String> SUPPORTED=List.of(MODERN,"2025-11-25","2025-06-18","2025-03-26");
    record Problem(int code,String message,Map<String,Object> data) {
        Problem(int code,String message){this(code,message,Map.of());}
    }
    static boolean modern(String header,JsonNode params){return MODERN.equals(header)||params.path("_meta").has(VERSION_KEY);}
    static Problem validate(HttpServletRequest request,String method,JsonNode params) {
        String header=request.getHeader("MCP-Protocol-Version");
        if(Collections.list(request.getHeaders("MCP-Protocol-Version")).size()>1)return new Problem(-32020,"Duplicate MCP-Protocol-Version");
        // A legacy initialize negotiates its version in the body, including fallback from newer revisions.
        if("initialize".equals(method)&&!params.path("_meta").has(VERSION_KEY))return null;
        if(header!=null&&!SUPPORTED.contains(header))return new Problem(-32022,"Unsupported protocol version",Map.of("requested",header,"supported",SUPPORTED));
        if(!modern(header,params))return null;
        var meta=params.path("_meta");
        if(!meta.isObject()||!meta.path(VERSION_KEY).isTextual()||!meta.path("io.modelcontextprotocol/clientCapabilities").isObject())
            return new Problem(-32602,"Required protocolVersion/clientCapabilities metadata missing or invalid");
        if(!MODERN.equals(meta.path(VERSION_KEY).asText())||!Objects.equals(header,meta.path(VERSION_KEY).asText()))
            return new Problem(-32020,"MCP-Protocol-Version does not match request metadata");
        var client=meta.get("io.modelcontextprotocol/clientInfo");
        if(client!=null&&(!client.isObject()||!client.path("name").isTextual()||!client.path("version").isTextual()))
            return new Problem(-32602,"Invalid clientInfo metadata");
        if(!matches(request,"Mcp-Method",method,false))return new Problem(-32020,"Missing or mismatched Mcp-Method");
        String field=switch(method){case "tools/call","prompts/get"->"name";case "resources/read"->"uri";default->null;};
        if(field!=null&&(!params.path(field).isTextual()||!matches(request,"Mcp-Name",params.path(field).asText(),true)))
            return new Problem(-32020,"Missing or mismatched Mcp-Name");
        return null;
    }
    private static boolean matches(HttpServletRequest request,String name,String expected,boolean encoded) {
        var values=Collections.list(request.getHeaders(name));if(values.size()!=1)return false;
        try{return expected.equals(decode(values.getFirst(),encoded));}catch(IllegalArgumentException e){return false;}
    }
    private static String decode(String value,boolean encoded){
        if(value.isEmpty()||!value.equals(value.strip())||value.chars().anyMatch(c->c<32||c>126))throw new IllegalArgumentException();
        if(encoded&&value.startsWith("=?base64?")&&value.endsWith("?=")){
            byte[] bytes=Base64.getDecoder().decode(value.substring(9,value.length()-2));
            try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}
            catch(CharacterCodingException e){throw new IllegalArgumentException(e);}
        }
        return value;
    }
}
