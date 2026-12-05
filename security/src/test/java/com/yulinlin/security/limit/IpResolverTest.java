package com.yulinlin.security.limit;

import com.yulinlin.security.SecurityLimitProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IpResolverTest {
    private final IpResolver resolver = new HeaderIpResolver();

    @Test void followsHeaderPriorityAndTrimsFirstForwardedAddress() {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", " 192.0.2.1 , 192.0.2.2");
        request.addHeader("Proxy-Client-IP", "192.0.2.3");
        assertEquals("192.0.2.1", resolver.resolve(request));
        request.removeHeader("X-Forwarded-For");
        request.addHeader("WL-Proxy-Client-IP", "192.0.2.4");
        assertEquals("192.0.2.3", resolver.resolve(request));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Proxy-Client-IP", "WL-Proxy-Client-IP", "HTTP_X_FORWARDED_FOR",
            "HTTP_X_FORWARDED", "HTTP_X_CLUSTER_CLIENT_IP", "HTTP_CLIENT_IP",
            "HTTP_FORWARDED_FOR", "HTTP_FORWARDED", "HTTP_VIA", "REMOTE_ADDR"})
    void supportsEachLegacyFallbackHeader(String header) {
        var request = new MockHttpServletRequest();
        request.addHeader(header, " 192.0.2.10 ");
        assertEquals("192.0.2.10", resolver.resolve(request));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "UNKNOWN", " unknown ", ",", " ,192.0.2.2", "unknown,192.0.2.2"})
    void missingOrUnknownFirstForwardedAddressUsesNextHeader(String value) {
        var request = new MockHttpServletRequest();
        if (value != null) request.addHeader("X-Forwarded-For", value);
        request.addHeader("Proxy-Client-IP", " unknown ");
        request.addHeader("WL-Proxy-Client-IP", " 192.0.2.20 ");
        assertEquals("192.0.2.20", resolver.resolve(request));
    }

    @Test void supportsIpv6RemoteFallbackAndNoRequest() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("2001:db8::1");
        request.addHeader("X-Real-IP", "192.0.2.30");
        assertEquals("2001:db8::1", resolver.resolve(request), "保持指定顺序，不额外增加 X-Real-IP");
        request.addHeader("X-Forwarded-For", "2001:db8::2, 2001:db8::3");
        assertEquals("2001:db8::2", resolver.resolve(request));
        assertNull(resolver.resolve(null));
    }

    @Test void trustedProxyImplementationPreservesPreviousPolicy() {
        var properties = new SecurityLimitProperties();
        properties.setIpHeader("X-Real-IP");
        properties.setTrustedProxies(List.of("192.0.2.0/24", "2001:db8::/32"));
        var trusted = new TrustedProxyIpResolver(properties);
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.1");
        request.addHeader("X-Real-IP", "203.0.113.1");
        assertEquals("198.51.100.1", trusted.resolve(request));
        request.setRemoteAddr("192.0.2.5");
        assertEquals("203.0.113.1", trusted.resolve(request));
        request.setRemoteAddr("2001:db8::5");
        assertEquals("203.0.113.1", trusted.resolve(request));
        request.removeHeader("X-Real-IP");
        request.addHeader("X-Real-IP", "203.0.113.1, 203.0.113.2");
        request.setRemoteAddr("192.0.2.5");
        assertEquals("192.0.2.5", trusted.resolve(request));
        assertNull(trusted.resolve(null));
    }

    private static TrustedProxyIpResolver trusting(String header, String... proxies) {
        var properties = new SecurityLimitProperties();
        if (header != null) properties.setIpHeader(header);
        properties.setTrustedProxies(List.of(proxies));
        return new TrustedProxyIpResolver(properties);
    }

    private static MockHttpServletRequest from(String remote, String header, String... values) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(remote);
        for (String value : values) request.addHeader(header, value);
        return request;
    }

    @Test void defaultsIgnoreEveryForwardingHeader() {
        var properties = new SecurityLimitProperties();
        assertEquals("X-Forwarded-For", properties.getIpHeader());
        assertTrue(properties.getTrustedProxies().isEmpty());
        var resolver = new TrustedProxyIpResolver(properties);
        assertFalse(resolver.hasTrustedProxies());
        var request = from("127.0.0.1", "X-Forwarded-For", "203.0.113.1");
        request.addHeader("X-Real-IP", "203.0.113.2");
        request.addHeader("Proxy-Client-IP", "203.0.113.3");
        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    @Test void forwardedForIsReadRightToLeftSoForgedLeftEntriesAreIgnored() {
        var resolver = trusting(null, "10.0.0.0/8");
        // 客户端伪造了 1.1.1.1，Nginx 用 $proxy_add_x_forwarded_for 追加了真实连接地址
        assertEquals("203.0.113.7", resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "1.1.1.1, 203.0.113.7")));
        // 两层代理：CDN 节点在内网之外时需要它也被信任，否则返回 CDN 地址
        assertEquals("198.51.100.9",
                resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "203.0.113.7, 198.51.100.9, 10.0.0.3")));
        var withCdn = trusting(null, "10.0.0.0/8", "198.51.100.0/24");
        assertEquals("203.0.113.7",
                withCdn.resolve(from("10.0.0.2", "X-Forwarded-For", "1.1.1.1, 203.0.113.7, 198.51.100.9, 10.0.0.3")));
        // 全部是可信代理：最左侧就是发起方
        assertEquals("10.0.0.5", resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "10.0.0.5, 10.0.0.3")));
        // 没有转发头：连接地址
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "X-Forwarded-For")));
    }

    @Test void untrustedRemoteNeverReadsHeaders() {
        var resolver = trusting(null, "10.0.0.0/8");
        assertEquals("203.0.113.50", resolver.resolve(from("203.0.113.50", "X-Forwarded-For", "10.0.0.9")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "", "not-an-ip", "999.1.1.1", "example.com", "1.2.3.4:99999", "[2001:db8::1"})
    void invalidHopStopsTheWalk(String invalid) {
        var resolver = trusting(null, "10.0.0.0/8");
        assertEquals("10.0.0.3",
                resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "203.0.113.1, " + invalid + ", 10.0.0.3")));
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "203.0.113.1, " + invalid)));
    }

    @Test void multipleHeaderLinesAreJoinedInOrder() {
        var resolver = trusting(null, "10.0.0.0/8");
        assertEquals("203.0.113.8",
                resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "1.1.1.1", "203.0.113.8, 10.0.0.4")));
    }

    @Test void portsBracketsZonesAndIpv6AreNormalized() {
        var resolver = trusting(null, "10.0.0.0/8", "fd00::/8");
        assertEquals("203.0.113.1", resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "203.0.113.1:51234")));
        assertEquals("2001:db8:0:0:0:0:0:1",
                resolver.resolve(from("10.0.0.2", "X-Forwarded-For", "[2001:db8::1]:443")));
        assertEquals("2001:db8:0:0:0:0:0:1", resolver.resolve(from("fd00::1", "X-Forwarded-For", " 2001:DB8::1 ")));
        assertEquals("2001:db8:0:0:0:0:0:2", resolver.resolve(from("fd00::1%eth0", "X-Forwarded-For", "2001:db8::2")));
        assertEquals("0:0:0:0:0:0:0:1", trusting(null).resolve(from("::1", "X-Forwarded-For", "203.0.113.1")));
    }

    @Test void parsesStandardForwardedHeader() {
        var resolver = trusting("Forwarded", "10.0.0.0/8");
        assertEquals("203.0.113.60", resolver.resolve(from("10.0.0.2", "Forwarded",
                "for=1.1.1.1, for=203.0.113.60;proto=https;by=10.0.0.2")));
        assertEquals("2001:db8:0:0:0:0:0:3", resolver.resolve(from("10.0.0.2", "Forwarded",
                "proto=https;For=\"[2001:db8::3]:4711\"")));
        assertEquals("10.0.0.3", resolver.resolve(from("10.0.0.2", "Forwarded",
                "for=203.0.113.1, for=unknown, for=10.0.0.3")), "unknown 是非法跳");
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "Forwarded", "for=_hidden")));
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "Forwarded", "proto=https")), "没有 for 参数");
    }

    @Test void singleValueHeadersRequireExactlyOneAddress() {
        var resolver = trusting("CF-Connecting-IP", "10.0.0.0/8");
        assertEquals("203.0.113.70", resolver.resolve(from("10.0.0.2", "CF-Connecting-IP", "203.0.113.70")));
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "CF-Connecting-IP", "203.0.113.70, 1.1.1.1")));
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "CF-Connecting-IP", "203.0.113.70", "1.1.1.1")));
        assertEquals("10.0.0.2", resolver.resolve(from("10.0.0.2", "CF-Connecting-IP", "garbage")));
    }

    @Test void onlyTheRightmostHopsAreConsidered() {
        var resolver = trusting(null, "10.0.0.0/8");
        var chain = new StringBuilder("203.0.113.1");
        for (int index = 0; index < TrustedProxyIpResolver.MAX_HOPS; index++) chain.append(", 10.0.1.").append(index);
        // 超出上限的最左侧部分被丢弃，返回保留下来的最左侧一跳
        assertEquals("10.0.1.0", resolver.resolve(from("10.0.0.2", "X-Forwarded-For", chain.toString())));
    }

    @Test void rateLimitKeysAggregateIpv6ByPrefix() {
        assertEquals("2001:db8:1:2:0:0:0:0/64", TrustedProxyIpResolver.limitKey("2001:db8:1:2:aaaa::1", 64));
        assertEquals("2001:db8:1:0:0:0:0:0/48", TrustedProxyIpResolver.limitKey("2001:db8:1:2::1", 48));
        assertEquals("2001:db8::1", TrustedProxyIpResolver.limitKey("2001:db8::1", 128));
        assertEquals("203.0.113.1", TrustedProxyIpResolver.limitKey("203.0.113.1", 64));
        assertEquals("unknown", TrustedProxyIpResolver.limitKey("unknown", 64));

        var properties = new SecurityLimitProperties();
        var identity = new ClientIdentityResolver(properties, request -> request.getRemoteAddr());
        var first = from("2001:db8:1:2::1", "X-Device-Id");
        var second = from("2001:db8:1:2:ffff::9", "X-Device-Id");
        assertEquals(identity.resolve(first, LimitBy.IP), identity.resolve(second, LimitBy.IP));
        assertEquals(identity.resolve(first, LimitBy.IP), identity.resolve(first, LimitBy.DEVICE), "设备号缺失时回退到同一个键");
        assertEquals("2001:db8:1:2::1", identity.resolveIp(first), "黑名单仍然拿到完整地址");
        properties.setIpv6PrefixLength(128);
        var exact = new ClientIdentityResolver(properties, request -> request.getRemoteAddr());
        assertNotEquals(exact.resolve(first, LimitBy.IP), exact.resolve(second, LimitBy.IP));
        assertThrows(IllegalArgumentException.class, () -> properties.setIpv6PrefixLength(16));
    }

    @Test void customResolverFailuresPropagateAndBlankResultsFallBackToRemoteAddress() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");
        var blank = new ClientIdentityResolver(new SecurityLimitProperties(), ignored -> " ");
        assertEquals("192.0.2.1", blank.resolveIp(request));
        var failure = new IllegalStateException("resolver failed");
        var failing = new ClientIdentityResolver(new SecurityLimitProperties(), ignored -> { throw failure; });
        assertSame(failure, assertThrows(IllegalStateException.class, () -> failing.resolveIp(request)));
    }
}
