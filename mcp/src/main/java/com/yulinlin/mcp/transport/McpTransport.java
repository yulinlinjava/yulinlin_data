package com.yulinlin.mcp.transport;
import com.yulinlin.mcp.*;
import com.yulinlin.mcp.auth.*;
import com.yulinlin.mcp.store.*;
import com.yulinlin.mcp.tool.*;
import com.yulinlin.security.auth.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

import com.yulinlin.security.annotation.*;
import com.yulinlin.security.limit.LimitBy;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.*;

/** Stateless JSON Streamable HTTP: legacy initialization plus 2026-07-28 per-request metadata. */
@RestController
@RequestMapping("${yulinlin.mcp.path:/mcp}")
@ApiPublic @ApiCrypto(false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix="yulinlin.mcp",name="enabled",havingValue="true")
public class McpTransport {
    private final ObjectMapper json;private final McpToolRegistry tools;private final McpAuthentication authentication;private final McpAuditService audit;private final McpProperties properties;private final McpHttpGuard guard;
    public McpTransport(ObjectMapper json,McpToolRegistry tools,McpAuthentication authentication,McpAuditService audit,McpProperties properties,McpHttpGuard guard){this.json=json;this.tools=tools;this.authentication=authentication;this.audit=audit;this.properties=properties;this.guard=guard;}
    @PostMapping
    @ApiLimit(count=180,interval="1m",by=LimitBy.IP)
    public ResponseEntity<?> post(HttpServletRequest request,HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control","no-store"); guard.check(request);
        var principal=authentication.authenticate(request);
        var user=authentication.requireUser(principal);
        var context=new McpCallContext(properties.getApplicationId(),principal,user,McpStore.id(),request.getContextPath());
        if(request.getContentType()==null || !request.getContentType().split(";",2)[0].trim().equalsIgnoreCase("application/json"))
            return ResponseEntity.status(415).build();
        String accept=request.getHeader("Accept");
        if(accept!=null && !accept.contains("application/json") && !accept.contains("*/*")) return ResponseEntity.status(406).build();
        if(request.getContentLengthLong()>properties.getMaxRequestBytes()) return ResponseEntity.status(413).build();
        byte[] bytes=request.getInputStream().readNBytes(properties.getMaxRequestBytes()+1);
        if(bytes.length>properties.getMaxRequestBytes()) return ResponseEntity.status(413).build();
        JsonNode body;
        try { body=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readTree(bytes); }
        catch(JsonProcessingException invalid) { return rpcError(null,-32700,"Parse error",400); }
        if(body==null || !body.isObject() || !"2.0".equals(body.path("jsonrpc").asText()) || !body.path("method").isTextual()
                || (body.has("id") && !(body.get("id").isTextual() || body.get("id").isIntegralNumber()))
                || (body.has("params")&&!body.get("params").isObject())) return rpcError(null,-32600,"Invalid Request",400);
        JsonNode id=body.get("id"),params=body.path("params"); String method=body.get("method").asText();
        String protocol=request.getHeader("MCP-Protocol-Version");
        var problem=McpProtocol.validate(request,method,params);
        if(problem!=null)return rpcError(id,problem.code(),problem.message(),400,problem.data());
        boolean modern=McpProtocol.modern(protocol,params)&&!("initialize".equals(method)&&!params.path("_meta").has(McpProtocol.VERSION_KEY));
        var reply=dispatch(id,params,method,protocol,context,modern);
        if(modern&&reply.getBody() instanceof ObjectNode envelope&&envelope.get("result") instanceof ObjectNode result){
            result.put("resultType","complete");
            if("server/discover".equals(method)||"tools/list".equals(method)){
                // Both results depend on current token permissions; never share across authorization contexts.
                result.put("ttlMs",0);
                result.put("cacheScope","private");
            }
            result.withObject("_meta").set("io.modelcontextprotocol/serverInfo",json.valueToTree(Map.of("name",properties.getApplicationId(),"version","3.0")));
        }
        return reply;
    }
    private ResponseEntity<?> dispatch(JsonNode id,JsonNode params,String method,String protocol,McpCallContext context,boolean modern){
        if(id==null) return method.startsWith("notifications/") ? ResponseEntity.accepted().build() : rpcError(null,-32600,"Request id required",400);
        switch(method) {
            case "server/discover":
                if(!modern)return rpcError(id,-32601,"Method not found",200);
                return result(id,Map.of("supportedVersions",McpProtocol.SUPPORTED,"capabilities",Map.of("tools",Map.of("listChanged",false)),"instructions",instructions(context)));
            case "initialize": {
                if(modern)return rpcError(id,-32601,"Use server/discover with 2026-07-28",404);
                if(!params.path("protocolVersion").isTextual() || !params.path("capabilities").isObject() || !params.path("clientInfo").isObject())
                    return rpcError(id,-32602,"Invalid initialize parameters",200);
                String wanted=params.path("protocolVersion").asText();
                if(protocol!=null&&!protocol.equals(wanted)) return rpcError(id,-32602,"Protocol version mismatch",400);
                return result(id,Map.of("protocolVersion",McpProtocol.LEGACY.contains(wanted)?wanted:"2025-11-25",
                        "capabilities",Map.of("tools",Map.of("listChanged",false)),"serverInfo",Map.of("name",properties.getApplicationId(),"version","3.0"),
                        "instructions",instructions(context)));
            }
            case "ping": return result(id,Map.of());
            case "tools/list":
                if(params.has("cursor")) return rpcError(id,-32602,"This tool list has no pagination cursor",200);
                return result(id,Map.of("tools",tools.list(context)));
            case "tools/call": return call(id,params,context);
            default: return rpcError(id,-32601,"Method not found",modern?404:200);
        }
    }
    /**
     * 只讲实际开着的东西：通用说明加上各工具模块按当前令牌可见工具补充的段落（配置了 yulinlin.mcp.instructions 时原样返回）。
     * 没引入 mcp-ops、或令牌 scope 不含命令工具时，文案里不会提命令工具。
     */
    private String instructions(McpCallContext context) {
        return McpInstructions.of(properties, tools.visibleNames(context), tools.instructions(context));
    }
    private ResponseEntity<?> call(JsonNode id,JsonNode params,McpCallContext context) {
        if(!params.path("name").isTextual()) return rpcError(id,-32602,"Tool name required",200);
        String name=params.path("name").asText();
        if(!tools.contains(name)) return rpcError(id,-32602,"Unknown tool",200);
        JsonNode args=params.has("arguments")?params.get("arguments"):json.createObjectNode();
        try { tools.validate(context,name,args); } catch(McpException e){return rpcError(id,-32003,e.getMessage(),403);} catch(IllegalArgumentException e){return rpcError(id,-32602,e.getMessage(),200);}
        // Audit starts before side effects. Database failure must not silently permit an unrecorded operation.
        McpAudit.Entry entry;
        try { entry=Objects.requireNonNull(audit.begin(context.principal(),name,args),"Audit entry required"); }
        catch(RuntimeException unavailable) { return rpcError(id,-32603,"审计存储不可用，未执行工具",500); }
        Object value;
        try { value=SecurityContext.callAs(new LoginSession(null,null,context.user(),"mcp"),()->tools.call(context,name,args)); }
        catch(Exception error) {
            try { audit.finish(entry,false); } catch(RuntimeException ignored) { /* Initial audit still records the attempted call. */ }
            String message=(error instanceof IllegalArgumentException || error instanceof McpException || error instanceof IOException)
                    ? error.getMessage():"工具执行失败，请检查服务器日志及任务状态，勿直接重复提交";
            return result(id,Map.of("content",List.of(Map.of("type","text","text",message==null?"执行失败":message)),"isError",true));
        }
        boolean auditSaved=true;
        try { audit.finish(entry,true); } catch(RuntimeException error) { auditSaved=false; }
        var payload=json.createObjectNode(); payload.set("data",json.valueToTree(value));
        try {tools.validateOutput(name,payload);}catch(RuntimeException invalid){return result(id,Map.of("content",List.of(Map.of("type","text","text","工具输出不符合 Schema；操作可能已完成，请勿自动重试")),"isError",true));}
        if(!auditSaved) payload.put("warning","操作已完成，但审计完成状态保存失败；请勿重复执行");
        var response = new LinkedHashMap<String,Object>();
        response.put("content",List.of(Map.of("type","text","text",payload.toString())));
        response.put("structuredContent",payload); response.put("isError",false);
        return result(id,response);
    }
    /*
     * 协议入口自己处理异常，只对本 Controller 生效（Controller 内的 @ExceptionHandler 优先于任何全局 @ControllerAdvice）。
     * MCP 客户端依赖协议状态码：认证失败必须是 401 + WWW-Authenticate: Bearer，暂停 / Origin / IP 白名单是 403，
     * 不能被业务的兜底异常处理改成 500 或包成 200。管理接口（/api/mcp/**）不在这里处理，交给业务的全局异常处理。
     */
    @ExceptionHandler(McpException.class)
    public ResponseEntity<?> mcpError(McpException e) {
        var builder = ResponseEntity.status(e.status()).header("Cache-Control", "no-store");
        if (e.status() == 401) builder.header("WWW-Authenticate", "Bearer");
        return builder.contentType(MediaType.APPLICATION_JSON).body(Map.of("code", e.status(), "ok", false, "msg", String.valueOf(e.getMessage())));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().header("Cache-Control", "no-store").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", 400, "ok", false, "msg", String.valueOf(e.getMessage())));
    }

    @RequestMapping(method={RequestMethod.GET,RequestMethod.DELETE})
    public ResponseEntity<Void> unsupported() { return ResponseEntity.status(405).allow(HttpMethod.POST).build(); }
    private ResponseEntity<?> result(JsonNode id,Object value) {
        var body=json.createObjectNode().put("jsonrpc","2.0"); body.set("id",id); body.set("result",json.valueToTree(value));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }
    private ResponseEntity<?> rpcError(JsonNode id,int code,String message,int status) {
        return rpcError(id,code,message,status,Map.of());
    }
    private ResponseEntity<?> rpcError(JsonNode id,int code,String message,int status,Map<String,Object> data) {
        ObjectNode body=json.createObjectNode().put("jsonrpc","2.0"); body.set("id",id==null?NullNode.instance:id);
        body.set("error",json.valueToTree(Map.of("code",code,"message",message)));
        if(!data.isEmpty())((ObjectNode)body.get("error")).set("data",json.valueToTree(data));
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
