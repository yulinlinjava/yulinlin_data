package com.yulinlin.data.security.jwt;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * 读取可信代理写入的国家码请求头（如 CF-IPCountry、CloudFront-Viewer-Country）。
 * 只有 TCP 直连方属于 trusted-proxies 时才读取，防止客户端直连伪造；否则返回 null（未知）。
 */
public final class HeaderCountryResolver implements CountryResolver {
    private final String header;
    private final Predicate<String> trustedPeer;

    /** @param trustedPeer 判断 request.getRemoteAddr() 是否为可信代理 */
    public HeaderCountryResolver(String header, Predicate<String> trustedPeer) {
        if (header == null || header.isBlank()) throw new IllegalArgumentException("国家码请求头名称不能为空");
        this.header = header.strip();
        this.trustedPeer = Objects.requireNonNull(trustedPeer, "trustedPeer");
    }

    @Override
    public String resolve(String clientIp, HttpServletRequest request) {
        if (request == null || !trustedPeer.test(request.getRemoteAddr())) return null;
        var values = request.getHeaders(header);
        if (values == null || !values.hasMoreElements()) return null;
        String value = values.nextElement();
        // 同名头出现多次说明有人在代理之外追加，不采信。
        return values.hasMoreElements() ? null : value;
    }

    @Override public String toString() { return "HeaderCountryResolver[" + header + "]"; }
}
