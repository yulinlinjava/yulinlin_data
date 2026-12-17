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
    /**
     * 环境检测：按 deviceType 列出要检测的项，签发后任何一项变化 Token 即失效。
     * 每项是一个请求头名称（原值比较），或 country（服务端按 IP 判断的国家）。没列出或为空的端不检测。
     */
    private Map<String, List<String>> envCheck = new LinkedHashMap<>();
    /** 可选：可信代理写入的国家码请求头（如 CF-IPCountry），只在直连方属于 trusted-proxies 时读取。 */
    private String countryHeader;
    /** 浏览器端用 HttpOnly Cookie 保存 Token；默认关闭，按 deviceType 开启。 */
    private final Cookie cookie = new Cookie();

    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public Duration getTtl() { return ttl; }
    public void setTtl(Duration ttl) { this.ttl = ttl; }
    public Refresh getRefresh() { return refresh; }
    public Map<String, List<String>> getEnvCheck() { return envCheck; }
    public void setEnvCheck(Map<String, List<String>> envCheck) { this.envCheck = envCheck == null ? new LinkedHashMap<>() : envCheck; }
    public String getCountryHeader() { return countryHeader; }
    public void setCountryHeader(String countryHeader) { this.countryHeader = countryHeader; }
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
        java.util.Set<String> devices = new java.util.HashSet<>();
        envCheck.forEach((device, items) -> {
            requireDevice(device, "yulinlin.security.jwt.env-check");
            if (!devices.add(deviceKey(device))) throw new IllegalArgumentException("yulinlin.security.jwt.env-check 中端 " + device + " 重复");
            requireItems(items, "yulinlin.security.jwt.env-check." + device);
        });
        if (countryHeader != null && !countryHeader.isEmpty()) {
            requireName(countryHeader, "yulinlin.security.jwt.country-header");
        }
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

    /** 指定端要检测的项；没列出的端返回 {@link EnvCheckRule#NONE}。端名称不区分大小写。 */
    public EnvCheckRule envCheckRule(String deviceType) {
        if (deviceType == null) return EnvCheckRule.NONE;
        String key = deviceKey(deviceType);
        for (var entry : envCheck.entrySet()) {
            if (entry.getKey() == null || !deviceKey(entry.getKey()).equals(key) || entry.getValue() == null) continue;
            boolean country = false;
            List<String> headers = new ArrayList<>();
            for (String item : entry.getValue()) {
                if (item == null) continue;
                if (item.strip().equalsIgnoreCase(EnvCheckRule.COUNTRY)) country = true;
                else headers.add(item.strip());
            }
            return new EnvCheckRule(country, List.copyOf(headers));
        }
        return EnvCheckRule.NONE;
    }

    /** 是否有任何端需要检测国家；用于启动时检查是否接入了国家识别。 */
    public boolean anyCountryCheck() {
        for (String device : envCheck.keySet()) if (device != null && envCheckRule(device).country()) return true;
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

    private static void requireRange(Duration value, Duration min, Duration max, String message) {
        if (value == null || value.compareTo(min) < 0 || value.compareTo(max) > 0) throw new IllegalArgumentException(message);
    }

    private static void requireName(String value, String name) {
        if (value == null || !HTTP_TOKEN.matcher(value).matches()) {
            throw new IllegalArgumentException(name + " 必须是合法名称，不能为空或包含空白、等号、分号");
        }
    }

    private static void requireItems(List<String> items, String name) {
        if (items == null) return;
        if (items.size() > 16) throw new IllegalArgumentException(name + " 最多 16 项");
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String item : items) {
            if (item == null || item.isBlank()) throw new IllegalArgumentException(name + " 中有空项");
            requireName(item.strip(), name);
            if (!seen.add(item.strip().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(name + " 中 " + item.strip() + " 重复");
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

    /** 某个端要检测的项：是否检测国家，以及要检测的请求头（原值比较）。 */
    public record EnvCheckRule(boolean country, List<String> headers) {
        /** 检测项中表示“国家”的保留名称，不区分大小写。 */
        public static final String COUNTRY = "country";
        public static final EnvCheckRule NONE = new EnvCheckRule(false, List.of());
        public boolean enabled() { return country || !headers.isEmpty(); }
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
