package com.yulinlin.data.mcp.boot.security;

import com.yulinlin.data.mcp.server.tool.ToolInterceptor;
import com.yulinlin.data.mcp.server.tool.ToolInvocation;
import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.auth.LoginSession;
import com.yulinlin.data.security.auth.SecurityContext;

/** 工具执行期间把凭证所属账号绑定到 security 模块的 SecurityContext（只在本线程、结束即恢复）。 */
public final class SecurityContextToolInterceptor implements ToolInterceptor {
    public static final String AUTH_TYPE = "mcp";

    @Override public int order() { return SECURITY_CONTEXT; }

    @Override
    public Object around(ToolInvocation invocation, ToolChain chain) throws Exception {
        if (!(invocation.context().account().source() instanceof IUserDetails user)) return chain.proceed(invocation);
        return SecurityContext.callAs(new LoginSession(null, null, user, AUTH_TYPE), () -> chain.proceed(invocation));
    }
}
