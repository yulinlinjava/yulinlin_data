package com.yulinlin.data.security.jwt;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 采集并比对国家和配置的请求头；取不到的值记为空字符串，“没有”变成“有”同样算变化。 */
final class EnvironmentBinding {
    static final String COUNTRY = "env.country";
    static final String HEADER_PREFIX = "env.h.";
    private static final int MAX_HEADER_LENGTH = 1024;
    private static final Pattern COUNTRY_CODE = Pattern.compile("[A-Z]{2}");

    private final CountryResolver countries;
    private final Function<HttpServletRequest, String> clientIp;

    EnvironmentBinding(CountryResolver countries, Function<HttpServletRequest, String> clientIp) {
        this.countries = countries;
        this.clientIp = clientIp;
    }

    /** 签发时采集；request 为 null（非 Web 登录）时全部记为空。 */
    void capture(JwtProperties.BindingRule rule, HttpServletRequest request, Map<String, String> target) {
        if (rule.country()) target.put(COUNTRY, country(request));
        for (String header : rule.headers()) target.put(key(header), header(header, request));
    }

    /** 返回第一个变化项（country 或请求头名称），全部一致返回 null。没有当前请求时无法比对，按变化处理。 */
    String changed(JwtProperties.BindingRule rule, Map<String, String> bound, HttpServletRequest request) {
        if (!rule.enabled()) return null;
        if (request == null) return "request";
        for (String header : rule.headers()) {
            if (!header(header, request).equals(bound.get(key(header)))) return header;
        }
        // 国家识别可能最慢，放在最后。
        if (rule.country() && !country(request).equals(bound.get(COUNTRY))) return JwtProperties.BindingRule.COUNTRY;
        return null;
    }

    private static String key(String header) {
        return HEADER_PREFIX + header.toLowerCase(Locale.ROOT);
    }

    private String country(HttpServletRequest request) {
        if (request == null) return "";
        if (countries == null) throw new IllegalStateException("已开启国家绑定但没有 CountryResolver");
        String value = countries.resolve(clientIp.apply(request), request);
        if (value == null) return "";
        String code = value.strip().toUpperCase(Locale.ROOT);
        return COUNTRY_CODE.matcher(code).matches() ? code : "";
    }

    /** 去掉首尾空白后原值比较；原值可能较长或含个人信息，Token 中只保存哈希。 */
    private static String header(String name, HttpServletRequest request) {
        String value = request == null ? null : read(request, name);
        return value == null || value.isBlank() ? "" : JwtSecurityManager.hash(value.strip());
    }

    /** 同名头出现多次时按顺序用逗号拼接；过长视为没有。 */
    private static String read(HttpServletRequest request, String name) {
        Enumeration<String> values = request.getHeaders(name);
        if (values == null || !values.hasMoreElements()) return null;
        StringBuilder text = new StringBuilder();
        while (values.hasMoreElements()) {
            String value = values.nextElement();
            if (value == null) continue;
            if (!text.isEmpty()) text.append(',');
            text.append(value);
            if (text.length() > MAX_HEADER_LENGTH) return null;
        }
        return text.toString();
    }
}
