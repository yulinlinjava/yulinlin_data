package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.SecurityAuthAutoConfiguration;
import com.yulinlin.data.security.SecurityAuthProperties;
import com.yulinlin.data.security.SecurityLimitProperties;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.auth.LoginAuthenticatorRegistry;
import com.yulinlin.data.security.auth.UserStore;
import com.yulinlin.data.security.limit.IpResolver;
import com.yulinlin.data.security.limit.TrustedProxyIpResolver;
import com.yulinlin.data.security.session.SessionManagementProperties;
import com.yulinlin.data.security.web.LoginInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Locale;

/** 提供业务 ISecurityManager 时整体退让，不再强制要求 JWT 密钥或 UserStore。 */
@AutoConfiguration(before = SecurityAuthAutoConfiguration.class,
        afterName = "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration")
@EnableConfigurationProperties({JwtProperties.class, SessionManagementProperties.class})
@ConditionalOnMissingBean(value = ISecurityManager.class, ignoredType = {
        "com.yulinlin.data.security.jwt.JwtSecurityManager"
})
public class JwtAutoConfiguration {
    private static final Logger log = LoggerFactory.getLogger(JwtAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(JwtTokenCodec.class)
    public DefaultJwtTokenCodec jwtTokenCodec(JwtProperties properties) {
        return new DefaultJwtTokenCodec(properties);
    }

    @Bean
    public JwtSecurityManager jwtSecurityManager(UserStore users, JwtTokenCodec tokens, JwtProperties properties,
                                                 LoginAuthenticatorRegistry authenticators,
                                                 SessionManagementProperties sessions,
                                                 ObjectProvider<CountryResolver> countries,
                                                 ObjectProvider<IpResolver> ipResolvers,
                                                 ObjectProvider<RefreshTokenStore> refreshTokens,
                                                 ObjectProvider<SecurityLimitProperties> limits) {
        if (sessions.isExplicitlyEnabled()) throw new IllegalStateException("security-jwt 为无状态实现，不支持 yulinlin.security.session.enabled=true");
        properties.validate();
        CountryResolver country = countries.getIfUnique();
        String countryHeader = properties.getBinding().getCountryHeader();
        if (country == null && countryHeader != null && !countryHeader.isBlank()) {
            TrustedProxyIpResolver proxies = new TrustedProxyIpResolver(limits.getIfAvailable(SecurityLimitProperties::new));
            if (!proxies.hasTrustedProxies()) {
                throw new IllegalStateException("配置了 yulinlin.security.jwt.binding.country-header，"
                        + "但 yulinlin.security.limit.trusted-proxies 为空：国家码请求头只在直连方是可信代理时才读取");
            }
            country = new HeaderCountryResolver(countryHeader, proxies::isTrustedProxy);
        }
        RefreshTokenStore store = null;
        if (properties.getRefresh().isEnabled()) {
            store = refreshTokens.getIfUnique();
            if (store == null) {
                if ("redis".equals(properties.getRefresh().getStore().strip().toLowerCase(Locale.ROOT))) {
                    throw new IllegalStateException("yulinlin.security.jwt.refresh.store=redis，但没有可用的 StringRedisTemplate，请引入 spring-boot-starter-data-redis");
                }
                store = new InMemoryRefreshTokenStore();
                log.info("JWT refresh token 使用单机内存存储，重启后需要重新登录；多实例部署请引入 Redis 或注册 RefreshTokenStore");
            }
        }
        return new JwtSecurityManager(users, tokens, properties, authenticators,
                new JwtSecurityManager.Extensions(country, ipResolvers.getIfAvailable(), store));
    }

    /** refresh 开启且有 StringRedisTemplate 时，默认（store=auto/redis）使用 Redis 存储。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnProperty(prefix = "yulinlin.security.jwt.refresh", name = "enabled", havingValue = "true")
    static class RedisRefreshStoreConfiguration {
        @Bean
        @ConditionalOnMissingBean(RefreshTokenStore.class)
        @ConditionalOnBean(StringRedisTemplate.class)
        @ConditionalOnProperty(prefix = "yulinlin.security.jwt.refresh", name = "store", havingValue = "auto", matchIfMissing = true)
        RedisRefreshTokenStore autoRedisRefreshTokenStore(StringRedisTemplate redis, JwtProperties properties) {
            return new RedisRefreshTokenStore(redis, properties.getRefresh().getRedisKeyPrefix());
        }

        @Bean
        @ConditionalOnMissingBean(RefreshTokenStore.class)
        @ConditionalOnBean(StringRedisTemplate.class)
        @ConditionalOnProperty(prefix = "yulinlin.security.jwt.refresh", name = "store", havingValue = "redis")
        RedisRefreshTokenStore redisRefreshTokenStore(StringRedisTemplate redis, JwtProperties properties) {
            return new RedisRefreshTokenStore(redis, properties.getRefresh().getRedisKeyPrefix());
        }
    }

    /** Cookie 模式需要能识别 Token 来源的拦截器；业务自定义拦截器须继承 JwtLoginInterceptor。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "yulinlin.security.jwt.cookie", name = "enabled", havingValue = "true")
    @EnableConfigurationProperties(SecurityAuthProperties.class)
    static class CookieConfiguration {
        @Bean
        @ConditionalOnMissingBean(LoginInterceptor.class)
        JwtLoginInterceptor jwtLoginInterceptor(ObjectProvider<ISecurityManager> managers, SecurityAuthProperties auth,
                                                JwtProperties properties) {
            return new JwtLoginInterceptor(managers::getObject, auth, properties);
        }

        @Bean
        SmartInitializingSingleton jwtCookieInterceptorCheck(ObjectProvider<LoginInterceptor> interceptors) {
            return () -> interceptors.orderedStream().forEach(interceptor -> {
                if (!(interceptor instanceof JwtLoginInterceptor)) {
                    throw new IllegalStateException("已开启 yulinlin.security.jwt.cookie.enabled，自定义 LoginInterceptor "
                            + interceptor.getClass().getName() + " 必须继承 JwtLoginInterceptor，否则无法识别 Cookie 中的 Token");
                }
            });
        }
    }
}
