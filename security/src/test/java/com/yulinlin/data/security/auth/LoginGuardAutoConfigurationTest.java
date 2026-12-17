package com.yulinlin.data.security.auth;

import com.yulinlin.data.security.SecurityAuthAutoConfiguration;
import com.yulinlin.data.security.SecurityAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class LoginGuardAutoConfigurationTest {
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SecurityAuthAutoConfiguration.class, SecurityAutoConfiguration.class))
            .withBean(Authenticator.class, Authenticator::new);

    @AfterEach void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void fromIp(String remote, String forwardedFor) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(remote);
        if (forwardedFor != null) request.addHeader("X-Forwarded-For", forwardedFor);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static void login(LoginAuthenticatorRegistry registry, String password) {
        var request = new PasswordLogin("alice", password);
        registry.required(request).authenticate(request);
    }

    private static void failFiveTimes(LoginAuthenticatorRegistry registry) {
        for (int index = 0; index < 5; index++) {
            assertFalse(assertThrows(LoginException.class, () -> login(registry, "wrong")) instanceof LoginLockedException);
        }
    }

    @Test void enabledByDefaultAndKeyedByTheRequestClientIp() {
        runner.run(context -> {
            assertInstanceOf(LocalLoginAttemptGuard.class, context.getBean(LoginAttemptGuard.class));
            var registry = context.getBean(LoginAuthenticatorRegistry.class);
            fromIp("192.0.2.1", null);
            failFiveTimes(registry);
            assertThrows(LoginLockedException.class, () -> login(registry, "secret"));
            fromIp("192.0.2.2", null);
            login(registry, "secret");
        });
    }

    @Test void usesTheSameTrustedProxyResolutionAsRateLimiting() {
        runner.withPropertyValues("yulinlin.security.limit.trusted-proxies=10.0.0.0/8").run(context -> {
            var registry = context.getBean(LoginAuthenticatorRegistry.class);
            fromIp("10.0.0.5", "198.51.100.1");
            failFiveTimes(registry);
            assertThrows(LoginLockedException.class, () -> login(registry, "secret"));
            // 同一个代理后面的其他客户端不受影响
            fromIp("10.0.0.5", "198.51.100.2");
            login(registry, "secret");
        });
    }

    @Test void propertiesAreBound() {
        runner.withPropertyValues("yulinlin.security.login-guard.max-failures-per-account-ip=2",
                "yulinlin.security.login-guard.lock-duration=30s").run(context -> {
            var registry = context.getBean(LoginAuthenticatorRegistry.class);
            fromIp("192.0.2.1", null);
            assertThrows(LoginException.class, () -> login(registry, "wrong"));
            assertThrows(LoginException.class, () -> login(registry, "wrong"));
            var locked = assertThrows(LoginLockedException.class, () -> login(registry, "secret"));
            assertEquals(30, locked.getRetryAfterSeconds());
        });
    }

    @Test void canBeDisabled() {
        runner.withPropertyValues("yulinlin.security.login-guard.enabled=false").run(context -> {
            assertSame(LoginAttemptGuard.NONE, context.getBean(LoginAttemptGuard.class));
            var registry = context.getBean(LoginAuthenticatorRegistry.class);
            for (int index = 0; index < 50; index++) {
                assertThrows(LoginException.class, () -> login(registry, "wrong"));
            }
            login(registry, "secret");
        });
    }

    @Test void customGuardReplacesTheDefault() {
        var seen = new java.util.ArrayList<String>();
        LoginAttemptGuard custom = new LoginAttemptGuard() {
            @Override public void beforeAttempt(LoginAttempt attempt) { seen.add("before " + attempt); }
            @Override public void afterAttempt(LoginAttempt attempt, Outcome outcome) { seen.add(outcome.name()); }
        };
        runner.withBean(LoginAttemptGuard.class, () -> custom).run(context -> {
            assertThat(context).hasSingleBean(LoginAttemptGuard.class);
            var registry = context.getBean(LoginAuthenticatorRegistry.class);
            fromIp("192.0.2.1", null);
            assertThrows(LoginException.class, () -> login(registry, "wrong"));
            login(registry, "secret");
            assertEquals(java.util.List.of(
                    "before LoginAttempt[authType=password, principal=alice, clientIp=192.0.2.1]", "REJECTED",
                    "before LoginAttempt[authType=password, principal=alice, clientIp=192.0.2.1]", "SUCCEEDED"), seen);
        });
    }

    @Test void loginsOutsideAWebRequestHaveNoIp() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SecurityAuthAutoConfiguration.class))
                .withBean(Authenticator.class, Authenticator::new)
                .run(context -> {
                    var registry = context.getBean(LoginAuthenticatorRegistry.class);
                    failFiveTimes(registry);
                    assertThrows(LoginLockedException.class, () -> login(registry, "secret"));
                });
    }

    static class Authenticator implements LoginAuthenticator<PasswordLogin> {
        @Override public String name() { return "password"; }
        @Override public Class<PasswordLogin> requestType() { return PasswordLogin.class; }
        @Override public IUserDetails authenticate(PasswordLogin request) {
            if (!"secret".equals(request.password())) throw new LoginException("用户名或密码错误");
            return new IUserDetails() {
                @Override public String getUserId() { return request.username(); }
                @Override public String getUsername() { return request.username(); }
                @Override public Set<String> getRoles() { return Set.of(); }
                @Override public Set<String> getPermissions() { return Set.of(); }
                @Override public Object getAttribute(String name) { return null; }
            };
        }
    }
}
