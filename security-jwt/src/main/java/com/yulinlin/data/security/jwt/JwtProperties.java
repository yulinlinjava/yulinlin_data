package com.yulinlin.data.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@ConfigurationProperties("yulinlin.security.jwt")
public class JwtProperties {
    private static final Pattern HTTP_TOKEN = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");

    /** 默认 Codec 使用的 BASE64 随机签名密钥，至少 32 字节；自定义 JwtTokenCodec 时无需提供。 */
    private String secret;
    private String issuer = "yulinlin";
    /** 未开启 refresh 时默认 Codec 签发的固定有效期；自定义 Codec 以解析出的 expiresAt 为准。 */
    private Duration ttl = Duration.ofHours(2);
    /** 短 access token + refresh token 轮换；默认关闭，保持原有单 Token 行为。 */
    private final Refresh refresh = new Refresh();
    /** Token 绑定签发时的国家和业务配置的请求头（默认语言、时区）；默认关闭，可按 deviceType 分端开启。 */
    private final Binding binding = new Binding();
    /** 浏览器端用 HttpOnly Cookie 保存 Token；默认关闭，按 deviceType 开启。 */
    private final Cookie cookie = new Cookie();

    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public Duration getTtl() { return ttl; }
    public void setTtl(Duration ttl) { this.ttl = ttl; }
    public Refresh getRefresh() { return refresh; }
    public Binding getBinding() { return binding; }
    public Cookie getCookie() { return cookie; }

    /** 默认 Codec 实际使用的 access token 有效期：开启 refresh 时为 refresh.access-ttl。 */
    public Duration accessTtl() {
        return refresh.isEnabled() ? refresh.getAccessTtl() : ttl;
    }

    public void validate() {
        requireRange(ttl, Duration.ofSeconds(1), Duration.ofDays(365), "yulinlin.security.jwt.ttl 必须在 1s 到 365d 之间");
        if (refresh.isEnabled()) {
            requireRange(refresh.accessTtl, Duration.ofSeconds(1), Duration.ofDays(1),
                    "yulinlin.security.jwt.refresh.access-ttl 必须在 1s 到 1d 之间");
            requireRange(refresh.ttl, Duration.ofMinutes(1), Duration.ofDays(365),
                    "yulinlin.security.jwt.refresh.ttl 必须在 1m 到 365d 之间");
            requireRange(refresh.idleTimeout, Duration.ofMinutes(1), refresh.ttl,
                    "yulinlin.security.jwt.refresh.idle-timeout 必须在 1m 到 refresh.ttl 之间");
            if (refresh.accessTtl.compareTo(refresh.idleTimeout) >= 0) {
                throw new IllegalArgumentException("yulinlin.security.jwt.refresh.access-ttl 必须短于 idle-timeout");
            }
            requireName(refresh.header, "yulinlin.security.jwt.refresh.header");
            String store = refresh.store == null ? "" : refresh.store.strip().toLowerCase(Locale.ROOT);
            if (!store.equals("auto") && !store.equals("memory") && !store.equals("redis")) {
                throw new IllegalArgumentException("yulinlin.security.jwt.refresh.store 只能是 auto、memory 或 redis");
            }
        }
        requireHeaders(binding.headers, "yulinlin.security.jwt.binding.headers");
        binding.devices.forEach((device, override) -> {
            if (override.headers != null) requireHeaders(override.headers, "yulinlin.security.jwt.binding.devices." + device + ".headers");
        });
        if (binding.countryHeader != null && !binding.countryHeader.isEmpty()) {
            requireName(binding.countryHeader, "yulinlin.security.jwt.binding.country-header");
        }
        for (String device : binding.devices.keySet()) requireDevice(device, "yulinlin.security.jwt.binding.devices");
        if (cookie.isEnabled()) {
            if (cookie.deviceTypes.isEmpty()) {
                throw new IllegalArgumentException("已开启 yulinlin.security.jwt.cookie.enabled，请在 cookie.device-types 中列出使用 Cookie 的端，例如 web");
            }
            for (String device : cookie.deviceTypes) requireDevice(device, "yulinlin.security.jwt.cookie.device-types");
            requireName(cookie.accessName, "yulinlin.security.jwt.cookie.access-name");
            requireName(cookie.refreshName, "yulinlin.security.jwt.cookie.refresh-name");
            requireName(cookie.csrfName, "yulinlin.security.jwt.cookie.csrf-name");
            requireName(cookie.csrfHeader, "yulinlin.security.jwt.cookie.csrf-header");
            if (cookie.accessName.equalsIgnoreCase(cookie.refreshName) || cookie.accessName.equalsIgnoreCase(cookie.csrfName)
                    || cookie.refreshName.equalsIgnoreCase(cookie.csrfName)) {
                throw new IllegalArgumentException("yulinlin.security.jwt.cookie 的 access-name、refresh-name、csrf-name 不能重名");
            }
            String sameSite = cookie.sameSite == null ? "" : cookie.sameSite.strip();
            if (!sameSite.equalsIgnoreCase("Strict") && !sameSite.equalsIgnoreCase("Lax") && !sameSite.equalsIgnoreCase("None")) {
                throw new IllegalArgumentException("yulinlin.security.jwt.cookie.same-site 只能是 Strict、Lax 或 None");
            }
            if (sameSite.equalsIgnoreCase("None") && !cookie.secure) {
                throw new IllegalArgumentException("yulinlin.security.jwt.cookie.same-site=None 时必须 secure=true");
            }
            requirePath(cookie.path, "yulinlin.security.jwt.cookie.path");
            requirePath(cookie.refreshPath, "yulinlin.security.jwt.cookie.refresh-path");
            if (cookie.domain != null && !cookie.domain.isEmpty()
                    && cookie.domain.chars().anyMatch(c -> c <= ' ' || c == ';' || c == ',')) {
                throw new IllegalArgumentException("yulinlin.security.jwt.cookie.domain 不能包含空白、分号或逗号");
            }
        }
    }

    /** 指定端的环境绑定规则；未单独配置的项继承全局值。 */
    public BindingRule bindingRule(String deviceType) {
        DeviceBinding device = deviceType == null ? null : binding.devices.get(deviceKey(deviceType));
        boolean enabled = pick(device == null ? null : device.enabled, binding.enabled);
        if (!enabled) return BindingRule.NONE;
        List<HeaderBinding> headers = device == null || device.headers == null ? binding.headers : device.headers;
        return new BindingRule(pick(device == null ? null : device.country, binding.country), List.copyOf(headers));
    }

    /** 是否有任何端需要绑定国家；用于启动时检查是否接入了国家识别。 */
    public boolean anyCountryBinding() {
        if (bindingRule(null).country()) return true;
        for (String device : binding.devices.keySet()) if (bindingRule(device).country()) return true;
        return false;
    }

    /** 该端是否用 Cookie 保存 Token。 */
    public boolean usesCookie(String deviceType) {
        if (!cookie.isEnabled() || deviceType == null) return false;
        String key = deviceKey(deviceType);
        for (String device : cookie.deviceTypes) if (deviceKey(device).equals(key)) return true;
        return false;
    }

    static String deviceKey(String deviceType) { return deviceType.strip().toLowerCase(Locale.ROOT); }

    private static boolean pick(Boolean override, boolean fallback) { return override == null ? fallback : override; }

    private static void requireRange(Duration value, Duration min, Duration max, String message) {
        if (value == null || value.compareTo(min) < 0 || value.compareTo(max) > 0) throw new IllegalArgumentException(message);
    }

    private static void requireName(String value, String name) {
        if (value == null || !HTTP_TOKEN.matcher(value).matches()) {
            throw new IllegalArgumentException(name + " 必须是合法名称，不能为空或包含空白、等号、分号");
        }
    }

    private static void requireHeaders(List<HeaderBinding> headers, String name) {
        if (headers == null) throw new IllegalArgumentException(name + " 不能为 null，不绑定请求头请写空列表 []");
        if (headers.size() > 16) throw new IllegalArgumentException(name + " 最多 16 个请求头");
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (HeaderBinding header : headers) {
            if (header == null) throw new IllegalArgumentException(name + " 中有空项");
            requireName(header.name, name + ".name");
            if (header.match == null) throw new IllegalArgumentException(name + ".match 只能是 exact、language 或 time-zone");
            if (!seen.add(header.name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(name + " 中请求头 " + header.name + " 重复");
            }
        }
    }

    private static void requireDevice(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 64) {
            throw new IllegalArgumentException(name + " 中的 deviceType 不能为空且不超过 64 个字符");
        }
    }

    private static void requirePath(String value, String name) {
        if (value == null || !value.startsWith("/") || value.chars().anyMatch(c -> c <= ' ' || c == ';' || c == ',')) {
            throw new IllegalArgumentException(name + " 必须以 / 开头且不能包含空白、分号或逗号");
        }
    }

    /** 某个端最终生效的环境绑定项：是否绑定国家，以及要绑定的请求头。 */
    public record BindingRule(boolean country, List<HeaderBinding> headers) {
        public static final BindingRule NONE = new BindingRule(false, List.of());
        public boolean enabled() { return country || !headers.isEmpty(); }
    }

    /** 请求头的比较方式。 */
    public enum Match {
        /** 原值比较（去掉首尾空白）；Token 中只保存哈希。适合 App 渠道、设备型号等自定义头。 */
        EXACT,
        /** 按 Accept-Language 规则取权重最高的语言，规范成 zh-CN 这样的标签后比较。 */
        LANGUAGE,
        /** 按 IANA 时区（如 Asia/Shanghai）规范化后比较，非法值视为没有。 */
        TIME_ZONE
    }

    /** 一个要绑定的请求头。 */
    public static class HeaderBinding {
        private String name;
        private Match match = Match.EXACT;

        public HeaderBinding() { }

        public HeaderBinding(String name, Match match) {
            this.name = name;
            this.match = match;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Match getMatch() { return match; }
        public void setMatch(Match match) { this.match = match; }
    }

    public static class Refresh {
        private boolean enabled;
        /** 开启 refresh 后 access token 的有效期。 */
        private Duration accessTtl = Duration.ofMinutes(15);
        /** 一次登录（同一设备的 refresh 链）的最长有效期，从登录时算起，轮换不会延长。 */
        private Duration ttl = Duration.ofDays(30);
        /** 超过这么久没有刷新，refresh token 失效。 */
        private Duration idleTimeout = Duration.ofDays(7);
        /** refresh token 存储：auto（有 StringRedisTemplate 时用 Redis，否则内存）、memory、redis；自定义 RefreshTokenStore Bean 优先。 */
        private String store = "auto";
        /** Redis 键前缀。 */
        private String redisKeyPrefix = "yulinlin:jwt:refresh:";
        /** 请求头端（如安卓）调用 renew() 时读取 refresh token 的请求头。 */
        private String header = "X-Refresh-Token";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public Duration getAccessTtl() { return accessTtl; }
        public void setAccessTtl(Duration accessTtl) { this.accessTtl = accessTtl; }
        public Duration getTtl() { return ttl; }
        public void setTtl(Duration ttl) { this.ttl = ttl; }
        public Duration getIdleTimeout() { return idleTimeout; }
        public void setIdleTimeout(Duration idleTimeout) { this.idleTimeout = idleTimeout; }
        public String getStore() { return store; }
        public void setStore(String store) { this.store = store; }
        public String getRedisKeyPrefix() { return redisKeyPrefix; }
        public void setRedisKeyPrefix(String redisKeyPrefix) { this.redisKeyPrefix = redisKeyPrefix; }
        public String getHeader() { return header; }
        public void setHeader(String header) { this.header = header; }
    }

    public static class Binding {
        /** 全局开关；devices 中可按端覆盖。 */
        private boolean enabled;
        /** 是否绑定国家（服务端按 IP 判断，需要 CountryResolver 或 country-header）。 */
        private boolean country = true;
        /** 要绑定的请求头，业务自行决定；默认 Accept-Language（按语言比较）和 X-Time-Zone（按时区比较）。 */
        private List<HeaderBinding> headers = new ArrayList<>(List.of(
                new HeaderBinding("Accept-Language", Match.LANGUAGE),
                new HeaderBinding("X-Time-Zone", Match.TIME_ZONE)));
        /** 可选：可信代理写入的国家码请求头（如 CF-IPCountry），只在直连方属于 trusted-proxies 时读取。 */
        private String countryHeader;
        /** 按 deviceType 覆盖；未写的项继承全局值。 */
        private Map<String, DeviceBinding> devices = new LinkedHashMap<>();

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public boolean isCountry() { return country; }
        public void setCountry(boolean country) { this.country = country; }
        public List<HeaderBinding> getHeaders() { return headers; }
        public void setHeaders(List<HeaderBinding> headers) { this.headers = headers; }
        public String getCountryHeader() { return countryHeader; }
        public void setCountryHeader(String countryHeader) { this.countryHeader = countryHeader; }
        public Map<String, DeviceBinding> getDevices() { return devices; }
        public void setDevices(Map<String, DeviceBinding> devices) {
            Map<String, DeviceBinding> normalized = new LinkedHashMap<>();
            if (devices != null) devices.forEach((key, value) -> normalized.put(
                    key == null ? null : deviceKey(key), value == null ? new DeviceBinding() : value));
            this.devices = normalized;
        }
    }

    public static class DeviceBinding {
        private Boolean enabled;
        private Boolean country;
        /** 不写则继承全局 headers；写了则整体替换（写 [] 表示该端不绑定任何请求头）。 */
        private List<HeaderBinding> headers;

        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public Boolean getCountry() { return country; }
        public void setCountry(Boolean country) { this.country = country; }
        public List<HeaderBinding> getHeaders() { return headers; }
        public void setHeaders(List<HeaderBinding> headers) { this.headers = headers; }
    }

    public static class Cookie {
        private boolean enabled;
        /** 用 Cookie 保存 Token 的 deviceType，例如 web；其他端继续用请求头。 */
        private List<String> deviceTypes = new ArrayList<>();
        private String accessName = "YL_AT";
        private String refreshName = "YL_RT";
        /** 前端可读的 CSRF Cookie，写请求需把它的值放到 csrf-header。 */
        private String csrfName = "YL_CSRF";
        private String csrfHeader = "X-CSRF-Token";
        private String domain;
        private String path = "/";
        /** refresh token Cookie 的 Path，建议设为刷新接口路径，减少携带范围。 */
        private String refreshPath = "/";
        private boolean secure = true;
        private String sameSite = "Lax";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public List<String> getDeviceTypes() { return deviceTypes; }
        public void setDeviceTypes(List<String> deviceTypes) { this.deviceTypes = deviceTypes == null ? new ArrayList<>() : deviceTypes; }
        public String getAccessName() { return accessName; }
        public void setAccessName(String accessName) { this.accessName = accessName; }
        public String getRefreshName() { return refreshName; }
        public void setRefreshName(String refreshName) { this.refreshName = refreshName; }
        public String getCsrfName() { return csrfName; }
        public void setCsrfName(String csrfName) { this.csrfName = csrfName; }
        public String getCsrfHeader() { return csrfHeader; }
        public void setCsrfHeader(String csrfHeader) { this.csrfHeader = csrfHeader; }
        public String getDomain() { return domain; }
        public void setDomain(String domain) { this.domain = domain; }
        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }
        public String getRefreshPath() { return refreshPath; }
        public void setRefreshPath(String refreshPath) { this.refreshPath = refreshPath; }
        public boolean isSecure() { return secure; }
        public void setSecure(boolean secure) { this.secure = secure; }
        public String getSameSite() { return sameSite; }
        public void setSameSite(String sameSite) { this.sameSite = sameSite; }
    }
}
