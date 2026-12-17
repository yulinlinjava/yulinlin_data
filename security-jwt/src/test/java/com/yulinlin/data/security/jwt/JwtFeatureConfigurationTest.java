package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.SecurityAuthAutoConfiguration;
import com.yulinlin.data.security.SecurityLoginAutoConfiguration;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.auth.UserStore;
import com.yulinlin.data.security.web.LoginContextInterceptor;
import com.yulinlin.data.security.web.LoginInterceptor;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtFeatureConfigurationTest {
    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);
    private static final UserStore USERS = id -> new IUserDetails() {
        @Override public String getUserId() { return id; }
        @Override public String getUsername() { return id; }
        @Override public Set<String> getRoles() { return Set.of(); }
        @Override public Set<String> getPermissions() { return Set.of(); }
        @Override public Object getAttribute(String name) { return null; }
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JwtAutoConfiguration.class, SecurityAuthAutoConfiguration.class))
            .withBean(UserStore.class, () -> USERS)
            .withPropertyValues("yulinlin.security.jwt.secret=" + SECRET);

    @Test void defaultConfigurationNeedsNothingNew() {
        runner.run(context -> assertThat(context).hasNotFailed().hasSingleBean(JwtSecurityManager.class)
                .doesNotHaveBean(RefreshTokenStore.class));
    }

    @Test void countryBindingWithoutResolverFailsAtStartup() {
        runner.withPropertyValues("yulinlin.security.jwt.binding.devices.android.enabled=true")
                .run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("CountryResolver"));
    }

    @Test void countryResolverBeanSatisfiesCountryBinding() {
        runner.withPropertyValues("yulinlin.security.jwt.binding.enabled=true")
                .withBean(CountryResolver.class, () -> (ip, request) -> "CN")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test void headersBindFromYaml() {
        runner.withPropertyValues("yulinlin.security.jwt.binding.country=false",
                        "yulinlin.security.jwt.binding.devices.android.headers[0].name=X-Device-Model",
                        "yulinlin.security.jwt.binding.devices.android.headers[1].name=X-Time-Zone",
                        "yulinlin.security.jwt.binding.devices.android.headers[1].match=time-zone",
                        "yulinlin.security.jwt.binding.devices.web.headers[0].name=Accept-Language",
                        "yulinlin.security.jwt.binding.devices.web.headers[0].match=language")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    JwtProperties properties = context.getBean(JwtProperties.class);
                    assertThat(properties.bindingRule("android").headers()).extracting(JwtProperties.HeaderBinding::getName)
                            .containsExactly("X-Device-Model", "X-Time-Zone");
                    assertThat(properties.bindingRule("android").headers().get(0).getMatch()).isEqualTo(JwtProperties.Match.EXACT);
                    assertThat(properties.bindingRule("android").headers().get(1).getMatch()).isEqualTo(JwtProperties.Match.TIME_ZONE);
                    assertThat(properties.bindingRule("web").headers()).extracting(JwtProperties.HeaderBinding::getMatch)
                            .containsExactly(JwtProperties.Match.LANGUAGE);
                    assertThat(properties.bindingRule("ios").enabled()).isFalse();
                });
    }

    @Test void countryHeaderRequiresTrustedProxies() {
        runner.withPropertyValues("yulinlin.security.jwt.binding.enabled=true",
                        "yulinlin.security.jwt.binding.country-header=CF-IPCountry")
                .run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("trusted-proxies"));
    }

    @Test void refreshUsesMemoryStoreWithoutRedis() {
        runner.withPropertyValues("yulinlin.security.jwt.refresh.enabled=true")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(RefreshTokenStore.class)
                        .hasSingleBean(JwtSecurityManager.class));
    }

    @Test void refreshPicksRedisWhenAvailable() {
        runner.withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class))
                .withPropertyValues("yulinlin.security.jwt.refresh.enabled=true")
                .run(context -> assertThat(context).hasNotFailed().hasSingleBean(RedisRefreshTokenStore.class));
        runner.withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class))
                .withPropertyValues("yulinlin.security.jwt.refresh.enabled=true", "yulinlin.security.jwt.refresh.store=memory")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(RefreshTokenStore.class));
    }

    @Test void redisStoreRequiresRedis() {
        runner.withPropertyValues("yulinlin.security.jwt.refresh.enabled=true", "yulinlin.security.jwt.refresh.store=redis")
                .run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("StringRedisTemplate"));
    }

    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JwtAutoConfiguration.class, SecurityAuthAutoConfiguration.class,
                    SecurityLoginAutoConfiguration.class))
            .withBean(UserStore.class, () -> USERS)
            .withPropertyValues("yulinlin.security.jwt.secret=" + SECRET);

    @Test void cookieModeRegistersJwtInterceptor() {
        web.withPropertyValues("yulinlin.security.jwt.cookie.enabled=true", "yulinlin.security.jwt.cookie.device-types=web")
                .run(context -> assertThat(context).hasNotFailed().getBean(LoginInterceptor.class)
                        .isInstanceOf(JwtLoginInterceptor.class));
        web.run(context -> assertThat(context.getBean(LoginInterceptor.class)).isNotInstanceOf(JwtLoginInterceptor.class));
    }

    @Test void cookieModeRejectsPlainCustomInterceptor() {
        web.withPropertyValues("yulinlin.security.jwt.cookie.enabled=true", "yulinlin.security.jwt.cookie.device-types=web")
                .withBean(LoginInterceptor.class, () -> new LoginContextInterceptor(() -> (ISecurityManager) null,
                        new com.yulinlin.data.security.SecurityAuthProperties()))
                .run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("JwtLoginInterceptor"));
    }

    @Test void redisStoreAgainstRealRedis() {
        Assumptions.assumeTrue(redisAvailable(), "本机没有 Redis，跳过");
        runner.withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class)).run(context -> {
            RedisRefreshTokenStore store = new RedisRefreshTokenStore(context.getBean(StringRedisTemplate.class),
                    "test:" + UUID.randomUUID() + ":");
            Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            RefreshTokenRecord record = new RefreshTokenRecord("id1", "fam1", "hash", "u1", "android", "user-id",
                    Map.of("env.language", "zh-CN", "env.timeZone", "", "csrf", "a&b=c"), now.plusSeconds(3600), now, false);
            store.save(record, Duration.ofMinutes(1));
            assertThat(store.find("id1")).isEqualTo(record);
            assertThat(store.consume("id1")).isTrue();
            assertThat(store.consume("id1")).isFalse();
            assertThat(store.find("id1").consumed()).isTrue();
            assertThat(store.find("missing")).isNull();
            assertThat(store.consume("missing")).isFalse();
            assertThat(store.isFamilyRevoked("fam1")).isFalse();
            store.revokeFamily("fam1", Duration.ofMinutes(1));
            assertThat(store.isFamilyRevoked("fam1")).isTrue();
        });
    }

    private static boolean redisAvailable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 6379), 300);
            return true;
        } catch (Exception unavailable) {
            return false;
        }
    }
}
