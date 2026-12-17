package com.yulinlin.data.security.auth;

import com.yulinlin.data.security.LoginGuardProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptGuardTest {
    private static final String PASSWORD = "correct";

    private final AtomicLong clock = new AtomicLong(1_000_000_000L);
    private final AtomicReference<String> ip = new AtomicReference<>("203.0.113.1");
    private final AtomicInteger authenticatorCalls = new AtomicInteger();

    private LoginAuthenticatorRegistry registry(Consumer<LoginGuardProperties> customize) {
        var properties = new LoginGuardProperties();
        customize.accept(properties);
        var guard = new LocalLoginAttemptGuard(properties, clock::get);
        return registry(guard, new PasswordAuthenticator());
    }

    private LoginAuthenticatorRegistry registry(LoginAttemptGuard guard, LoginAuthenticator<?>... authenticators) {
        UserStore users = id -> "missing".equals(id) ? null : new User(id);
        return new LoginAuthenticatorRegistry(List.of(authenticators), users, guard, ip::get);
    }

    private IUserDetails login(LoginAuthenticatorRegistry registry, String username, String password) {
        var request = new PasswordLogin(username, password);
        return registry.required(request).authenticate(request);
    }

    private void fail(LoginAuthenticatorRegistry registry, String username, int times) {
        for (int index = 0; index < times; index++) {
            var error = assertThrows(LoginException.class, () -> login(registry, username, "wrong"));
            assertFalse(error instanceof LoginLockedException, "第 " + (index + 1) + " 次失败不应已锁定");
        }
    }

    private void advance(Duration duration) {
        clock.addAndGet(duration.toNanos());
    }

    @Test void locksAccountOnOneIpAfterMaxFailuresEvenForTheCorrectPassword() {
        var registry = registry(properties -> { });
        fail(registry, "alice", 5);
        int calls = authenticatorCalls.get();
        var locked = assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
        assertEquals(calls, authenticatorCalls.get(), "锁定期间不调用认证器");
        assertEquals(Duration.ofMinutes(15), locked.getRetryAfter());
        assertEquals(900, locked.getRetryAfterSeconds());
        assertEquals("登录失败次数过多，请 15 分钟后再试", locked.getMessage());

        // 其他 IP、其他账号不受影响
        ip.set("203.0.113.2");
        assertEquals("alice", login(registry, "alice", PASSWORD).getUserId());
        ip.set("203.0.113.1");
        assertEquals("bob", login(registry, "bob", PASSWORD).getUserId());

        advance(Duration.ofMinutes(15).minusSeconds(1));
        assertEquals(1, assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD))
                .getRetryAfterSeconds());
        advance(Duration.ofSeconds(1));
        assertEquals("alice", login(registry, "alice", PASSWORD).getUserId());
    }

    @Test void usernameCaseAndSurroundingSpacesDoNotBypassTheCounter() {
        var registry = registry(properties -> { });
        fail(registry, "Alice", 2);
        fail(registry, " ALICE ", 2);
        fail(registry, "alice", 1);
        assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
    }

    @Test void successClearsTheAccountCounter() {
        var registry = registry(properties -> { });
        fail(registry, "alice", 4);
        login(registry, "alice", PASSWORD);
        fail(registry, "alice", 4);
        login(registry, "alice", PASSWORD);
    }

    @Test void failuresOutsideTheWindowAreForgotten() {
        var registry = registry(properties -> properties.setWindow(Duration.ofMinutes(10)));
        fail(registry, "alice", 4);
        advance(Duration.ofMinutes(10));
        fail(registry, "alice", 4);
        login(registry, "alice", PASSWORD);
    }

    @Test void oneIpTryingManyAccountsIsLockedAcrossAccounts() {
        var registry = registry(properties -> { });
        for (int index = 0; index < 20; index++) fail(registry, "user" + index, 1);
        assertThrows(LoginLockedException.class, () -> login(registry, "someone-new", PASSWORD));
        // 成功登录不会清除 IP 维度
        ip.set("203.0.113.9");
        login(registry, "alice", PASSWORD);
        ip.set("203.0.113.1");
        assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
    }

    @Test void ipv6ClientsAreCountedPerSlash64() {
        var registry = registry(properties -> properties.setMaxFailuresPerIp(3));
        ip.set("2001:db8:1:2::1");
        fail(registry, "a", 1);
        ip.set("2001:db8:1:2::2");
        fail(registry, "b", 1);
        ip.set("2001:db8:1:2:ffff::3");
        fail(registry, "c", 1);
        ip.set("2001:db8:1:2::99");
        assertThrows(LoginLockedException.class, () -> login(registry, "d", PASSWORD));
        ip.set("2001:db8:1:3::1");
        login(registry, "d", PASSWORD);
    }

    @Test void accountWideLimitIsOffByDefaultAndCountsAcrossIpsWhenEnabled() {
        var defaults = registry(properties -> { });
        for (int index = 0; index < 10; index++) {
            ip.set("198.51.100." + index);
            fail(defaults, "alice", 4);
        }
        login(defaults, "alice", PASSWORD);

        var strict = registry(properties -> properties.setMaxFailuresPerAccount(6));
        for (int index = 0; index < 3; index++) {
            ip.set("192.0.2." + index);
            fail(strict, "alice", 2);
        }
        ip.set("192.0.2.200");
        assertThrows(LoginLockedException.class, () -> login(strict, "alice", PASSWORD));
    }

    @Test void zeroDisablesADimension() {
        var registry = registry(properties -> {
            properties.setMaxFailuresPerAccountIp(0);
            properties.setMaxFailuresPerIp(0);
        });
        fail(registry, "alice", 50);
        login(registry, "alice", PASSWORD);
    }

    @Test void infrastructureErrorsAreNotCountedAsFailures() {
        var properties = new LoginGuardProperties();
        var guard = new LocalLoginAttemptGuard(properties, clock::get);
        LoginAuthenticator<PasswordLogin> broken = new PasswordAuthenticator() {
            @Override public IUserDetails authenticate(PasswordLogin request) {
                throw new IllegalStateException("database down");
            }
        };
        var registry = registry(guard, broken);
        for (int index = 0; index < 10; index++) {
            assertThrows(IllegalStateException.class, () -> login(registry, "alice", PASSWORD));
        }
    }

    @Test void nullUserCountsAsFailure() {
        var guard = new LocalLoginAttemptGuard(new LoginGuardProperties(), clock::get);
        LoginAuthenticator<PasswordLogin> rejecting = new PasswordAuthenticator() {
            @Override public IUserDetails authenticate(PasswordLogin request) { return null; }
        };
        var registry = registry(guard, rejecting);
        for (int index = 0; index < 5; index++) {
            assertFalse(assertThrows(LoginException.class, () -> login(registry, "alice", PASSWORD))
                    instanceof LoginLockedException);
        }
        assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
    }

    @Test void concurrentAttemptsCannotExceedTheRemainingBudget() throws Exception {
        var properties = new LoginGuardProperties();
        var guard = new LocalLoginAttemptGuard(properties, clock::get);
        var entered = new CountDownLatch(5);
        var release = new CountDownLatch(1);
        LoginAuthenticator<PasswordLogin> slow = new PasswordAuthenticator() {
            @Override public IUserDetails authenticate(PasswordLogin request) {
                entered.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                throw new LoginException("用户名或密码错误");
            }
        };
        var registry = registry(guard, slow);
        ExecutorService pool = Executors.newFixedThreadPool(5);
        try {
            List<Future<?>> running = new java.util.ArrayList<>();
            for (int index = 0; index < 5; index++) {
                running.add(pool.submit(() -> assertThrows(LoginException.class, () -> login(registry, "alice", "x"))));
            }
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            var busy = assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
            assertEquals("登录尝试过于频繁，请稍后再试", busy.getMessage());
            assertEquals(1, busy.getRetryAfterSeconds());
            release.countDown();
            for (Future<?> future : running) future.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        var locked = assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
        assertEquals(Duration.ofMinutes(15), locked.getRetryAfter());
    }

    @Test void rejectedReservationIsReleasedOnOtherDimensions() {
        // IP 维度被占满时，已经为账号 + IP 维度预留的额度要退回
        var registry = registry(properties -> {
            properties.setMaxFailuresPerIp(2);
            properties.setMaxFailuresPerAccountIp(1);
            properties.setLockDuration(Duration.ofMinutes(1));
        });
        fail(registry, "a", 1);
        fail(registry, "b", 1);
        assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
        advance(Duration.ofMinutes(1));
        // 如果账号 + IP 的预留没有退回，这里会被当成“并发尝试过多”拒绝
        login(registry, "alice", PASSWORD);
    }

    @Test void trustedUserIdLoginIsNeverLimited() {
        var guard = new LocalLoginAttemptGuard(new LoginGuardProperties(), clock::get);
        var registry = registry(guard);
        for (int index = 0; index < 30; index++) {
            var request = new UserIdLogin("missing");
            assertThrows(LoginException.class, () -> registry.required(request).authenticate(request));
        }
        var request = new UserIdLogin("alice");
        assertEquals("alice", registry.required(request).authenticate(request).getUserId());
    }

    @Test void requestsWithoutPrincipalOnlyCountByIp() {
        var guard = new LocalLoginAttemptGuard(new LoginGuardProperties(), clock::get);
        LoginAuthenticator<ApiKeyLogin> keys = new LoginAuthenticator<>() {
            @Override public String name() { return "api-key"; }
            @Override public Class<ApiKeyLogin> requestType() { return ApiKeyLogin.class; }
            @Override public IUserDetails authenticate(ApiKeyLogin request) {
                if (!"good-key".equals(request.apiKey())) throw new LoginException("密钥无效或已失效");
                return new User("service");
            }
        };
        var registry = registry(guard, keys);
        for (int index = 0; index < 20; index++) {
            var request = new ApiKeyLogin("guess-" + index);
            assertThrows(LoginException.class, () -> registry.required(request).authenticate(request));
        }
        var good = new ApiKeyLogin("good-key");
        assertThrows(LoginLockedException.class, () -> registry.required(good).authenticate(good));
        ip.set("203.0.113.77");
        assertEquals("service", registry.required(good).authenticate(good).getUserId());
    }

    @Test void nonWebLoginsStillCountPerAccount() {
        ip.set(null);
        var registry = registry(properties -> { });
        fail(registry, "alice", 5);
        assertThrows(LoginLockedException.class, () -> login(registry, "alice", PASSWORD));
    }

    @Test void longPrincipalsAreHashed() {
        String longName = "x".repeat(10_000);
        String key = LocalLoginAttemptGuard.normalizeAccount(longName);
        assertTrue(key.startsWith("sha256:"));
        assertEquals(key, LocalLoginAttemptGuard.normalizeAccount(longName.toUpperCase()));
        assertNull(LocalLoginAttemptGuard.normalizeAccount("   "));
    }

    @Test void lockMessagesRoundUp() {
        assertEquals("登录失败次数过多，请 1 秒后再试", new LoginLockedException(Duration.ofMillis(1)).getMessage());
        assertEquals("登录失败次数过多，请 2 分钟后再试", new LoginLockedException(Duration.ofSeconds(61)).getMessage());
        assertEquals(61, new LoginLockedException(Duration.ofMillis(60_001)).getRetryAfterSeconds());
    }

    @Test void propertiesRejectInvalidValues() {
        var properties = new LoginGuardProperties();
        assertThrows(IllegalArgumentException.class, () -> properties.setWindow(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> properties.setLockDuration(Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> properties.setMaxFailuresPerIp(-1));
        assertThrows(IllegalArgumentException.class, () -> properties.setMaximumSize(0));
    }

    class PasswordAuthenticator implements LoginAuthenticator<PasswordLogin> {
        @Override public String name() { return "password"; }
        @Override public Class<PasswordLogin> requestType() { return PasswordLogin.class; }
        @Override public IUserDetails authenticate(PasswordLogin request) {
            authenticatorCalls.incrementAndGet();
            if (!PASSWORD.equals(request.password())) throw new LoginException("用户名或密码错误");
            return new User(request.username().strip().toLowerCase());
        }
    }

    record User(String getUserId) implements IUserDetails {
        @Override public String getUsername() { return getUserId; }
        @Override public Set<String> getRoles() { return Set.of(); }
        @Override public Set<String> getPermissions() { return Set.of(); }
        @Override public Object getAttribute(String name) { return null; }
    }
}
