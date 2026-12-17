package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.auth.LoginException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

/** 读写 access / refresh / CSRF Cookie。access 与 refresh 为 HttpOnly，CSRF Cookie 供前端脚本读取。 */
final class JwtCookies {
    private final JwtProperties.Cookie config;

    JwtCookies(JwtProperties.Cookie config) { this.config = config; }

    String accessName() { return config.getAccessName(); }
    String refreshName() { return config.getRefreshName(); }
    String csrfHeader() { return config.getCsrfHeader(); }

    /** 同名 Cookie 出现多个且值不同（可能是子域注入）时拒绝，不猜哪一个可信。 */
    static String read(HttpServletRequest request, String name) {
        var cookies = request == null ? null : request.getCookies();
        if (cookies == null) return null;
        String found = null;
        for (var cookie : cookies) {
            if (!name.equals(cookie.getName())) continue;
            String value = cookie.getValue();
            if (found != null && !found.equals(value)) throw new LoginException("登录凭证无效，请重新登录");
            found = value;
        }
        return found == null || found.isEmpty() ? null : found;
    }

    void writeAccess(HttpServletResponse response, String token, Duration maxAge) {
        add(response, config.getAccessName(), token, config.getPath(), maxAge, true);
    }

    void writeRefresh(HttpServletResponse response, String token, Duration maxAge) {
        add(response, config.getRefreshName(), token, config.getRefreshPath(), maxAge, true);
    }

    void writeCsrf(HttpServletResponse response, String token, Duration maxAge) {
        add(response, config.getCsrfName(), token, config.getPath(), maxAge, false);
    }

    void clear(HttpServletResponse response) {
        add(response, config.getAccessName(), "", config.getPath(), Duration.ZERO, true);
        add(response, config.getRefreshName(), "", config.getRefreshPath(), Duration.ZERO, true);
        add(response, config.getCsrfName(), "", config.getPath(), Duration.ZERO, false);
    }

    private void add(HttpServletResponse response, String name, String value, String path, Duration maxAge, boolean httpOnly) {
        var cookie = ResponseCookie.from(name, value).path(path).httpOnly(httpOnly).secure(config.isSecure())
                .sameSite(normalizedSameSite()).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge);
        if (config.getDomain() != null && !config.getDomain().isBlank()) cookie.domain(config.getDomain().strip());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
    }

    private String normalizedSameSite() {
        String value = config.getSameSite().strip();
        return Character.toUpperCase(value.charAt(0)) + value.substring(1).toLowerCase(java.util.Locale.ROOT);
    }
}
