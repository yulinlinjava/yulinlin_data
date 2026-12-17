package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.SecurityAuthProperties;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.web.LoginContextInterceptor;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 开启 Cookie 模式时使用的登录拦截器：先读请求头（安卓等端），没有再读 access Cookie（浏览器）。
 * 把 Token 来源记到请求属性里，JwtSecurityManager 据此检查来源是否与该端配置一致，并对 Cookie 来源的写请求校验 CSRF。
 * 自定义拦截器请继承本类，不要直接继承 LoginContextInterceptor，否则 Cookie 端的 Token 会因来源未知被拒绝。
 */
public class JwtLoginInterceptor extends LoginContextInterceptor {
    /** 请求属性：本次 Token 的来源，值为 {@link #SOURCE_HEADER} 或 {@link #SOURCE_COOKIE}。 */
    public static final String TOKEN_SOURCE_ATTRIBUTE = JwtLoginInterceptor.class.getName() + ".tokenSource";
    public static final String SOURCE_HEADER = "header";
    public static final String SOURCE_COOKIE = "cookie";

    private final String accessCookie;

    public JwtLoginInterceptor(Supplier<ISecurityManager> managers, SecurityAuthProperties properties, JwtProperties jwt) {
        super(managers, properties);
        Objects.requireNonNull(jwt, "jwt");
        this.accessCookie = jwt.getCookie().isEnabled() ? jwt.getCookie().getAccessName() : null;
    }

    @Override
    protected String resolveToken(HttpServletRequest request) {
        request.removeAttribute(TOKEN_SOURCE_ATTRIBUTE);
        String header = super.resolveToken(request);
        if (header != null) {
            request.setAttribute(TOKEN_SOURCE_ATTRIBUTE, SOURCE_HEADER);
            return header;
        }
        if (accessCookie == null) return null;
        String cookie = JwtCookies.read(request, accessCookie);
        if (cookie == null) return null;
        request.setAttribute(TOKEN_SOURCE_ATTRIBUTE, SOURCE_COOKIE);
        return cookie;
    }
}
