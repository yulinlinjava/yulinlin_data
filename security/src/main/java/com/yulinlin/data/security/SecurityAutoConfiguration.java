package com.yulinlin.data.security;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.security.crypto.DeviceCryptoManager;
import com.yulinlin.data.security.crypto.CryptoCodec;
import com.yulinlin.data.security.crypto.CryptoConfiguredCondition;
import com.yulinlin.data.security.limit.ApiLimitInterceptor;
import com.yulinlin.data.security.limit.ApiLimitWebMvcConfigurer;
import com.yulinlin.data.security.limit.IpBlacklist;
import com.yulinlin.data.security.limit.IpResolver;
import com.yulinlin.data.security.limit.TrustedProxyIpResolver;
import com.yulinlin.data.security.web.CryptoRequestBodyAdvice;
import com.yulinlin.data.security.web.CryptoResponseBodyAdvice;
import com.yulinlin.data.security.web.CryptoPathExclusions;
import com.yulinlin.data.security.web.DeviceTypeResolver;
import com.yulinlin.data.security.web.HeaderDeviceTypeResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdvice;

@AutoConfiguration(after = {JacksonAutoConfiguration.class, WebMvcAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(RequestBodyAdvice.class)
@EnableConfigurationProperties({SecurityCryptoProperties.class, SecurityLimitProperties.class})
public class SecurityAutoConfiguration {
    private static final Logger log = LoggerFactory.getLogger(SecurityAutoConfiguration.class);

    /**
     * Default client IP resolution: the TCP peer address, and forwarding headers only when that peer
     * is listed in {@code yulinlin.security.limit.trusted-proxies}.
     */
    @Bean
    @ConditionalOnMissingBean(IpResolver.class)
    public IpResolver ipResolver(SecurityLimitProperties properties, Environment environment) {
        TrustedProxyIpResolver resolver = new TrustedProxyIpResolver(properties);
        String strategy = environment.getProperty("server.forward-headers-strategy", "").trim();
        if (resolver.hasTrustedProxies()
                && ("native".equalsIgnoreCase(strategy) || "framework".equalsIgnoreCase(strategy))) {
            log.warn("server.forward-headers-strategy={} 已经把 request.getRemoteAddr() 改写成客户端 IP，"
                    + "yulinlin.security.limit.trusted-proxies 将不再匹配到代理；请二选一："
                    + "保留容器的转发头处理并清空 trusted-proxies，或者设为 none 由本模块解析", strategy);
        }
        return resolver;
    }

    @Bean
    @ConditionalOnMissingBean(CryptoCodec.class)
    @Conditional(CryptoConfiguredCondition.class)
    public DeviceCryptoManager deviceCryptoManager(SecurityCryptoProperties properties) {
        return new DeviceCryptoManager(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(CryptoCodec.class)
    public DeviceTypeResolver deviceTypeResolver(SecurityCryptoProperties properties) {
        return new HeaderDeviceTypeResolver(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(CryptoCodec.class)
    public CryptoPathExclusions cryptoPathExclusions(SecurityCryptoProperties properties) {
        return new CryptoPathExclusions(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(CryptoCodec.class)
    @ConditionalOnProperty(prefix = "yulinlin.security.crypto", name = "advice-enabled",
            havingValue = "true", matchIfMissing = true)
    public CryptoRequestBodyAdvice cryptoRequestBodyAdvice(
            CryptoCodec cryptoCodec,
            DeviceTypeResolver deviceTypeResolver,
            SecurityCryptoProperties properties,
            CryptoPathExclusions pathExclusions) {
        return new CryptoRequestBodyAdvice(cryptoCodec, deviceTypeResolver, properties, pathExclusions);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(CryptoCodec.class)
    @ConditionalOnProperty(prefix = "yulinlin.security.crypto", name = "advice-enabled",
            havingValue = "true", matchIfMissing = true)
    public CryptoResponseBodyAdvice cryptoResponseBodyAdvice(
            CryptoCodec cryptoCodec,
            DeviceTypeResolver deviceTypeResolver,
            ObjectMapper objectMapper,
            SecurityCryptoProperties properties,
            CryptoPathExclusions pathExclusions) {
        return new CryptoResponseBodyAdvice(
                cryptoCodec, deviceTypeResolver, objectMapper, properties, pathExclusions);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.security.limit", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public IpBlacklist ipBlacklist() {
        return ip -> false;
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.security.limit", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public ApiLimitInterceptor apiLimitInterceptor(
            SecurityLimitProperties properties, IpBlacklist ipBlacklist, IpResolver ipResolver) {
        return new ApiLimitInterceptor(properties, ipBlacklist, ipResolver);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "yulinlin.security.limit", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public ApiLimitWebMvcConfigurer apiLimitWebMvcConfigurer(ApiLimitInterceptor interceptor) {
        return new ApiLimitWebMvcConfigurer(interceptor);
    }
}
