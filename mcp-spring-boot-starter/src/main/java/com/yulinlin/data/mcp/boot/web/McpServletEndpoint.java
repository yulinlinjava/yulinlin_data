package com.yulinlin.data.mcp.boot.web;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.server.McpServer;
import com.yulinlin.data.security.annotation.ApiCrypto;
import com.yulinlin.data.security.annotation.ApiLimit;
import com.yulinlin.data.security.annotation.ApiPublic;
import com.yulinlin.data.security.limit.LimitBy;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import java.io.IOException;

/**
 * MCP 协议入口（Servlet 适配）。认证、状态码与错误体全部由 {@link McpServer} 决定，
 * 不经过业务的全局异常处理和登录拦截（ApiPublic）；IP 级限流在认证前兜底。
 */
@RestController
@RequestMapping("${yulinlin.mcp.transport.path:/mcp}")
@ApiPublic
@ApiCrypto(false)
public class McpServletEndpoint {
    private final McpServer server;
    private final ObjectMapper json;

    public McpServletEndpoint(McpServer server, ObjectMapper json) {
        this.server = server;
        this.json = json;
    }

    @RequestMapping(method = {RequestMethod.POST, RequestMethod.GET, RequestMethod.DELETE})
    @ApiLimit(count = 180, interval = "1m", by = LimitBy.IP)
    public void handle(HttpServletRequest request, HttpServletResponse response) throws IOException {
        var result = server.handle(new ServletMcpRequest(request));
        response.setStatus(result.status());
        result.headers().forEach(response::setHeader);
        if (result.body() == null) return;
        byte[] bytes = json.writeValueAsBytes(result.body());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}
