package com.yulinlin.data.security.jwt;

import jakarta.servlet.http.HttpServletRequest;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 采集并比对国家和业务配置的请求头；取不到的值记为空字符串，“没有”变成“有”同样算变化。 */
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
        for (JwtProperties.HeaderBinding header : rule.headers()) target.put(key(header), header(header, request));
    }

    /** 返回第一个变化项（country 或请求头名称），全部一致返回 null。没有当前请求时无法比对，按变化处理。 */
    String changed(JwtProperties.BindingRule rule, Map<String, String> bound, HttpServletRequest request) {
        if (!rule.enabled()) return null;
        if (request == null) return "request";
        for (JwtProperties.HeaderBinding header : rule.headers()) {
            if (!header(header, request).equals(bound.get(key(header)))) return header.getName();
        }
        // 国家识别可能最慢，放在最后。
        if (rule.country() && !country(request).equals(bound.get(COUNTRY))) return "country";
        return null;
    }

    private static String key(JwtProperties.HeaderBinding header) {
        return HEADER_PREFIX + header.getName().toLowerCase(Locale.ROOT);
    }

    private String country(HttpServletRequest request) {
        if (request == null) return "";
        if (countries == null) throw new IllegalStateException("已开启国家绑定但没有 CountryResolver");
        String value = countries.resolve(clientIp.apply(request), request);
        if (value == null) return "";
        String code = value.strip().toUpperCase(Locale.ROOT);
        return COUNTRY_CODE.matcher(code).matches() ? code : "";
    }

    private static String header(JwtProperties.HeaderBinding header, HttpServletRequest request) {
        String value = request == null ? null : read(request, header.getName());
        if (value == null || value.isBlank()) return "";
        return switch (header.getMatch()) {
            case LANGUAGE -> language(value);
            case TIME_ZONE -> timeZone(value);
            // 原值可能较长或含个人信息，Token 中只保存哈希。
            case EXACT -> JwtSecurityManager.hash(value.strip());
        };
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

    /** 权重最高的一项，规范成 zh-CN 这样的 BCP 47 标签。 */
    static String language(String header) {
        try {
            for (Locale.LanguageRange range : Locale.LanguageRange.parse(header)) {
                if (range.getWeight() <= 0 || range.getRange().contains("*")) continue;
                String tag = Locale.forLanguageTag(range.getRange()).toLanguageTag();
                return "und".equals(tag) || tag.length() > 64 ? "" : tag;
            }
        } catch (IllegalArgumentException malformed) {
            return "";
        }
        return "";
    }

    /** IANA 时区规范化后比较；非法值记为空。 */
    static String timeZone(String value) {
        if (value.length() > 64) return "";
        try {
            return ZoneId.of(value.strip()).normalized().getId();
        } catch (DateTimeException invalid) {
            return "";
        }
    }
}
