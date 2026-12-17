package com.yulinlin.data.security.jwt;

import jakarta.servlet.http.HttpServletRequest;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 采集并比对国家、语言、时区；取不到的值记为空字符串，“没有”变成“有”同样算变化。 */
final class EnvironmentBinding {
    static final String COUNTRY = "env.country";
    static final String LANGUAGE = "env.language";
    static final String TIME_ZONE = "env.timeZone";
    private static final Pattern COUNTRY_CODE = Pattern.compile("[A-Z]{2}");

    private final String timeZoneHeader;
    private final CountryResolver countries;
    private final Function<HttpServletRequest, String> clientIp;

    EnvironmentBinding(JwtProperties properties, CountryResolver countries, Function<HttpServletRequest, String> clientIp) {
        this.timeZoneHeader = properties.getBinding().getTimeZoneHeader();
        this.countries = countries;
        this.clientIp = clientIp;
    }

    /** 签发时采集；request 为 null（非 Web 登录）时全部记为空。 */
    void capture(JwtProperties.BindingRule rule, HttpServletRequest request, Map<String, String> target) {
        if (rule.country()) target.put(COUNTRY, country(request));
        if (rule.language()) target.put(LANGUAGE, language(request));
        if (rule.timeZone()) target.put(TIME_ZONE, timeZone(request));
    }

    /** 返回第一个变化项的名称，全部一致返回 null。没有当前请求时无法比对，按变化处理。 */
    String changed(JwtProperties.BindingRule rule, Map<String, String> bound, HttpServletRequest request) {
        if (!rule.enabled()) return null;
        if (request == null) return "request";
        if (rule.timeZone() && !timeZone(request).equals(bound.get(TIME_ZONE))) return "timeZone";
        if (rule.language() && !language(request).equals(bound.get(LANGUAGE))) return "language";
        // 国家识别可能最慢，放在最后。
        if (rule.country() && !country(request).equals(bound.get(COUNTRY))) return "country";
        return null;
    }

    private String country(HttpServletRequest request) {
        if (request == null) return "";
        if (countries == null) throw new IllegalStateException("已开启国家绑定但没有 CountryResolver");
        String value = countries.resolve(clientIp.apply(request), request);
        if (value == null) return "";
        String code = value.strip().toUpperCase(Locale.ROOT);
        return COUNTRY_CODE.matcher(code).matches() ? code : "";
    }

    /** Accept-Language 中权重最高的一项，规范成 zh-CN 这样的 BCP 47 标签。 */
    static String language(HttpServletRequest request) {
        if (request == null) return "";
        String header = request.getHeader("Accept-Language");
        if (header == null || header.isBlank() || header.length() > 1024) return "";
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

    /** 客户端上报的 IANA 时区，规范化后比较；非法值记为空。 */
    String timeZone(HttpServletRequest request) {
        if (request == null) return "";
        String value = request.getHeader(timeZoneHeader);
        if (value == null || value.isBlank() || value.length() > 64) return "";
        try {
            return ZoneId.of(value.strip()).normalized().getId();
        } catch (DateTimeException invalid) {
            return "";
        }
    }
}
