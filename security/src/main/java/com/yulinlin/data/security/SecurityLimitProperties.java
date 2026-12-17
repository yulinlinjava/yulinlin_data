package com.yulinlin.data.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** Local API rate-limit settings. */
@ConfigurationProperties("yulinlin.security.limit")
public class SecurityLimitProperties {

    /** Enables @ApiLimit processing. */
    private boolean enabled = true;

    /** Maximum number of active endpoint and client counters retained locally. */
    private long maximumSize = 50_000;

    /**
     * 可信代理传递客户端地址的请求头，只在连接方属于 trusted-proxies 时读取。
     * X-Forwarded-For、Forwarded 按多跳从右往左解析；其他名称（如 X-Real-IP）只接受单个 IP。
     */
    private String ipHeader = "X-Forwarded-For";

    /** Client-generated device identifier header. */
    private String deviceIdHeader = "Device-Id";

    /** 自己的 Nginx、网关、负载均衡的地址或 CIDR；为空（默认）时不读取任何转发头，直接使用连接地址。 */
    private List<String> trustedProxies = new ArrayList<>();
    /** IPv6 客户端按这个前缀长度合并限流计数（一个用户通常拥有整个 /64）；128 表示按单个地址计数。 */
    private int ipv6PrefixLength = 64;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getMaximumSize() {
        return maximumSize;
    }

    public void setMaximumSize(long maximumSize) {
        if (maximumSize <= 0) throw new IllegalArgumentException("maximum-size must be positive");
        this.maximumSize = maximumSize;
    }

    public String getIpHeader() {
        return ipHeader;
    }

    public void setIpHeader(String ipHeader) {
        this.ipHeader = requireHeader(ipHeader, "ip-header");
    }

    public String getDeviceIdHeader() {
        return deviceIdHeader;
    }

    public void setDeviceIdHeader(String deviceIdHeader) {
        this.deviceIdHeader = requireHeader(deviceIdHeader, "device-id-header");
    }

    public List<String> getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies == null
                ? new ArrayList<>()
                : new ArrayList<>(trustedProxies);
    }

    public int getIpv6PrefixLength() {
        return ipv6PrefixLength;
    }

    public void setIpv6PrefixLength(int ipv6PrefixLength) {
        if (ipv6PrefixLength < 32 || ipv6PrefixLength > 128) {
            throw new IllegalArgumentException("ipv6-prefix-length must be between 32 and 128");
        }
        this.ipv6PrefixLength = ipv6PrefixLength;
    }

    private static String requireHeader(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(property + " must not be blank");
        }
        return value.trim();
    }
}
