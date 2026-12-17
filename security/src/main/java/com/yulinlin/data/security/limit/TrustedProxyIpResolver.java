package com.yulinlin.data.security.limit;

import com.yulinlin.data.security.SecurityLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 默认的客户端 IP 解析：只有直接连接方是可信代理时才读取转发请求头。
 *
 * <ul>
 *     <li>未配置 trusted-proxies（默认）：始终使用连接地址，任何转发头都不读取。</li>
 *     <li>连接方可信且 ip-header 为 X-Forwarded-For 或 Forwarded：从右往左逐跳检查，
 *         跳过可信代理，第一个不可信的地址就是客户端；客户端伪造的值只会出现在左侧，不会被采用。
 *         遇到非法值立即停止，使用已确认的最近一跳。</li>
 *     <li>其他请求头（例如 X-Real-IP、CF-Connecting-IP）：只接受单个合法 IP，否则使用连接地址。</li>
 * </ul>
 * 端口（{@code 1.2.3.4:80}、{@code [2001:db8::1]:443}）会被去掉；结果统一为规范化的 IP 文本。
 */
public final class TrustedProxyIpResolver implements IpResolver {

    private static final Logger log = LoggerFactory.getLogger(TrustedProxyIpResolver.class);
    /** 最多检查的跳数，防止超长请求头消耗 CPU。 */
    static final int MAX_HOPS = 32;
    private static final long WARNING_INTERVAL_NANOS = Duration.ofMinutes(1).toNanos();

    private enum Mode { X_FORWARDED_FOR, FORWARDED, SINGLE }

    private final String ipHeader;
    private final Mode mode;
    private final List<CidrBlock> trustedProxies;
    private final AtomicLong lastWarning = new AtomicLong(System.nanoTime() - WARNING_INTERVAL_NANOS);

    public TrustedProxyIpResolver(SecurityLimitProperties properties) {
        this.ipHeader = properties.getIpHeader();
        this.trustedProxies = parseNetworks(properties.getTrustedProxies());
        if ("X-Forwarded-For".equalsIgnoreCase(ipHeader)) mode = Mode.X_FORWARDED_FOR;
        else if ("Forwarded".equalsIgnoreCase(ipHeader)) mode = Mode.FORWARDED;
        else mode = Mode.SINGLE;
    }

    /** 是否配置了可信代理；未配置时不读取任何转发头。 */
    public boolean hasTrustedProxies() {
        return !trustedProxies.isEmpty();
    }

    @Override
    public String resolve(HttpServletRequest request) {
        if (request == null) return null;
        String raw = request.getRemoteAddr();
        String remote = normalizeIp(stripZone(raw));
        if (remote == null) return raw;
        if (!isTrusted(remote)) {
            diagnose(request, remote);
            return remote;
        }
        return switch (mode) {
            case X_FORWARDED_FOR, FORWARDED -> fromChain(request, remote);
            case SINGLE -> fromSingle(request, remote);
        };
    }

    private String fromChain(HttpServletRequest request, String remote) {
        List<String> hops = hops(request);
        String client = remote;
        for (int index = hops.size() - 1; index >= 0; index--) {
            String hop = normalizeIp(stripPort(hops.get(index)));
            // 非法值之后（更左侧）的内容不可信：停止并使用已确认的最近一跳
            if (hop == null) return client;
            client = hop;
            if (!isTrusted(hop)) return hop;
        }
        // 全部是可信代理：最左侧一跳就是发起方
        return client;
    }

    private String fromSingle(HttpServletRequest request, String remote) {
        Enumeration<String> values = request.getHeaders(ipHeader);
        if (values == null || !values.hasMoreElements()) return remote;
        String value = values.nextElement();
        if (values.hasMoreElements() || value == null || value.indexOf(',') >= 0) return remote;
        String ip = normalizeIp(stripPort(value));
        return ip == null ? remote : ip;
    }

    /** 按出现顺序取出全部跳；同名头出现多次时按顺序拼接，只保留最右侧 MAX_HOPS 个。 */
    private List<String> hops(HttpServletRequest request) {
        List<String> hops = new ArrayList<>();
        Enumeration<String> values = request.getHeaders(ipHeader);
        if (values == null) return hops;
        while (values.hasMoreElements()) {
            String value = values.nextElement();
            if (value == null) continue;
            for (String element : value.split(",", -1)) {
                hops.add(mode == Mode.FORWARDED ? forwardedFor(element) : element);
                if (hops.size() > MAX_HOPS) hops.removeFirst();
            }
        }
        return hops;
    }

    /** RFC 7239：从 {@code for=192.0.2.1;proto=https} 中取出 for 参数；没有时返回 null（按非法处理）。 */
    private static String forwardedFor(String element) {
        for (String pair : element.split(";")) {
            int equals = pair.indexOf('=');
            if (equals < 0) continue;
            if (!pair.substring(0, equals).strip().equalsIgnoreCase("for")) continue;
            String value = pair.substring(equals + 1).strip();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            return value;
        }
        return null;
    }

    /** 连接方不可信却带着转发头，且连接方是内网/本机地址时，多半是代理没有加入 trusted-proxies。 */
    private void diagnose(HttpServletRequest request, String remote) {
        if (request.getHeader(ipHeader) == null) return;
        byte[] address = parseIp(remote);
        if (address == null || !looksLikeProxy(address)) return;
        long now = System.nanoTime();
        long previous = lastWarning.get();
        if (now - previous < WARNING_INTERVAL_NANOS || !lastWarning.compareAndSet(previous, now)) return;
        log.warn("收到来自 {} 的 {} 请求头，但该地址不在 yulinlin.security.limit.trusted-proxies 中，"
                + "已按连接地址限流和检查黑名单；如果它是你的 Nginx 或网关，请把它的地址或网段加入 trusted-proxies",
                remote, ipHeader);
    }

    private static boolean looksLikeProxy(byte[] address) {
        try {
            InetAddress inet = InetAddress.getByAddress(address);
            if (inet.isLoopbackAddress() || inet.isSiteLocalAddress() || inet.isLinkLocalAddress()) return true;
            // IPv6 唯一本地地址 fc00::/7，以及运营商级 NAT 100.64.0.0/10
            if (inet instanceof Inet6Address) return (address[0] & 0xfe) == 0xfc;
            return (address[0] & 0xff) == 100 && (address[1] & 0xc0) == 64;
        } catch (UnknownHostException impossible) {
            return false;
        }
    }

    /** 地址是否属于 trusted-proxies；供需要信任代理写入请求头的扩展（如国家码请求头）使用。 */
    public boolean isTrustedProxy(String address) {
        String ip = normalizeIp(stripZone(address));
        return ip != null && isTrusted(ip);
    }

    private boolean isTrusted(String address) {
        byte[] candidate = parseIp(address);
        if (candidate == null) return false;
        for (CidrBlock network : trustedProxies) {
            if (network.matches(candidate)) return true;
        }
        return false;
    }

    private static List<CidrBlock> parseNetworks(List<String> configured) {
        if (configured == null || configured.isEmpty()) return List.of();
        List<CidrBlock> result = new ArrayList<>(configured.size());
        for (String value : configured) {
            if (value == null || value.isBlank()) continue;
            result.add(CidrBlock.parse(value.trim()));
        }
        return List.copyOf(result);
    }

    /** 去掉 IPv4 端口（1.2.3.4:80）和带方括号 IPv6 的端口（[2001:db8::1]:443）。 */
    static String stripPort(String value) {
        if (value == null) return null;
        String address = value.strip();
        if (address.startsWith("[")) {
            int close = address.indexOf(']');
            if (close < 0) return null;
            String rest = address.substring(close + 1);
            if (!rest.isEmpty() && !validPort(rest)) return null;
            return address.substring(1, close);
        }
        int colon = address.indexOf(':');
        if (colon > 0 && colon == address.lastIndexOf(':') && address.indexOf('.') >= 0) {
            if (!validPort(address.substring(colon))) return null;
            return address.substring(0, colon);
        }
        return address;
    }

    private static boolean validPort(String suffix) {
        if (suffix.length() < 2 || suffix.length() > 6 || suffix.charAt(0) != ':') return false;
        for (int index = 1; index < suffix.length(); index++) {
            char character = suffix.charAt(index);
            if (character < '0' || character > '9') return false;
        }
        return Integer.parseInt(suffix.substring(1)) <= 65535;
    }

    private static String stripZone(String value) {
        if (value == null) return null;
        int zone = value.indexOf('%');
        return zone < 0 ? value : value.substring(0, zone);
    }

    static String normalizeIp(String value) {
        if (value == null || value.isBlank() || value.indexOf(',') >= 0) return null;
        byte[] bytes = parseIp(value.trim());
        if (bytes == null) return null;
        try {
            return InetAddress.getByAddress(bytes).getHostAddress();
        } catch (UnknownHostException impossible) {
            return null;
        }
    }

    /**
     * 限流计数用的客户端标识：IPv6 按前缀聚合（一个用户通常拥有整个 /64，可以随意更换地址），
     * IPv4 和无法解析的值保持原样。
     */
    public static String limitKey(String ip, int ipv6PrefixLength) {
        byte[] bytes = parseIp(ip);
        if (bytes == null || bytes.length != 16 || ipv6PrefixLength >= 128) return ip;
        byte[] masked = new byte[16];
        CidrBlock.mask(bytes, masked, ipv6PrefixLength);
        try {
            return InetAddress.getByAddress(masked).getHostAddress() + "/" + ipv6PrefixLength;
        } catch (UnknownHostException impossible) {
            return ip;
        }
    }

    static byte[] parseIp(String value) {
        if (value == null || value.isBlank()) return null;
        String address = value.trim();
        if (address.startsWith("[") && address.endsWith("]")) {
            address = address.substring(1, address.length() - 1);
        }
        if (address.indexOf(':') >= 0) {
            for (int index = 0; index < address.length(); index++) {
                char character = address.charAt(index);
                boolean hexadecimal = character >= '0' && character <= '9'
                        || character >= 'a' && character <= 'f'
                        || character >= 'A' && character <= 'F';
                if (!hexadecimal && character != ':' && character != '.') return null;
            }
            try {
                return InetAddress.getByName(address).getAddress();
            } catch (UnknownHostException ignored) {
                return null;
            }
        }
        String[] parts = address.split("\\.", -1);
        if (parts.length != 4) return null;
        byte[] bytes = new byte[4];
        for (int index = 0; index < parts.length; index++) {
            String part = parts[index];
            if (part.isEmpty() || part.length() > 3) return null;
            int number = 0;
            for (int offset = 0; offset < part.length(); offset++) {
                char character = part.charAt(offset);
                if (character < '0' || character > '9') return null;
                number = number * 10 + character - '0';
            }
            if (number > 255) return null;
            bytes[index] = (byte) number;
        }
        return bytes;
    }

    private record CidrBlock(byte[] network, int prefixLength) {
        private static CidrBlock parse(String value) {
            int slash = value.indexOf('/');
            String address = slash < 0 ? value : value.substring(0, slash);
            byte[] bytes = parseIp(address);
            if (bytes == null) throw new IllegalArgumentException(
                    "Invalid yulinlin.security.limit.trusted-proxies entry: " + value);
            int maximumPrefix = bytes.length * Byte.SIZE;
            int prefix = maximumPrefix;
            if (slash >= 0) {
                if (slash != value.lastIndexOf('/') || slash == value.length() - 1) {
                    throw new IllegalArgumentException(
                            "Invalid yulinlin.security.limit.trusted-proxies CIDR: " + value);
                }
                try {
                    prefix = Integer.parseInt(value.substring(slash + 1));
                } catch (NumberFormatException error) {
                    throw new IllegalArgumentException(
                            "Invalid yulinlin.security.limit.trusted-proxies CIDR: " + value, error);
                }
                if (prefix < 0 || prefix > maximumPrefix) {
                    throw new IllegalArgumentException(
                            "Invalid yulinlin.security.limit.trusted-proxies prefix: " + value);
                }
            }
            return new CidrBlock(Arrays.copyOf(bytes, bytes.length), prefix);
        }

        private static void mask(byte[] source, byte[] target, int prefixLength) {
            int completeBytes = prefixLength / Byte.SIZE;
            int remainingBits = prefixLength % Byte.SIZE;
            System.arraycopy(source, 0, target, 0, completeBytes);
            if (remainingBits > 0) {
                target[completeBytes] = (byte) (source[completeBytes] & (0xff << (Byte.SIZE - remainingBits)));
            }
        }

        private boolean matches(byte[] candidate) {
            if (candidate.length != network.length) return false;
            int completeBytes = prefixLength / Byte.SIZE;
            int remainingBits = prefixLength % Byte.SIZE;
            for (int index = 0; index < completeBytes; index++) {
                if (candidate[index] != network[index]) return false;
            }
            if (remainingBits == 0) return true;
            int mask = 0xff << (Byte.SIZE - remainingBits);
            return (candidate[completeBytes] & mask) == (network[completeBytes] & mask);
        }
    }

    @Override
    public String toString() {
        return "TrustedProxyIpResolver[header=" + ipHeader.toLowerCase(Locale.ROOT)
                + ", trustedProxies=" + trustedProxies.size() + "]";
    }
}
