package com.yulinlin.data.security.auth;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import com.yulinlin.data.security.LoginGuardProperties;
import com.yulinlin.data.security.limit.TrustedProxyIpResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 单机内存的登录防爆破。分三个维度统计时间窗内的失败次数，任一维度达到上限就锁定该维度：
 * <ul>
 *     <li>账号 + IP：针对单个账号猜密码；</li>
 *     <li>IP：一个 IP 轮换账号撞库、枚举用户名（IPv6 按 /64 合并）；</li>
 *     <li>账号（默认关闭）：多个 IP 分布式猜同一个账号。</li>
 * </ul>
 * 正在进行中的尝试也计入额度，并发发送大量请求不能绕过上限。登录成功后清除该账号的失败计数，IP 维度不清除。
 * 计数只在当前实例内有效，多实例时实际额度是实例数倍。
 */
public final class LocalLoginAttemptGuard implements LoginAttemptGuard {
    private static final Logger log = LoggerFactory.getLogger(LocalLoginAttemptGuard.class);
    private static final int IPV6_PREFIX_LENGTH = 64;
    private static final int MAX_ACCOUNT_LENGTH = 128;
    static final Duration BUSY_RETRY_AFTER = Duration.ofSeconds(1);

    private final long windowNanos;
    private final long lockNanos;
    private final int perAccountIp;
    private final int perIp;
    private final int perAccount;
    private final Ticker ticker;
    private final Cache<String, Counter> counters;

    public LocalLoginAttemptGuard(LoginGuardProperties properties) {
        this(properties, Ticker.systemTicker());
    }

    LocalLoginAttemptGuard(LoginGuardProperties properties, Ticker ticker) {
        Objects.requireNonNull(properties, "properties 不能为空");
        this.windowNanos = properties.getWindow().toNanos();
        this.lockNanos = properties.getLockDuration().toNanos();
        this.perAccountIp = properties.getMaxFailuresPerAccountIp();
        this.perIp = properties.getMaxFailuresPerIp();
        this.perAccount = properties.getMaxFailuresPerAccount();
        this.ticker = Objects.requireNonNull(ticker, "ticker 不能为空");
        this.counters = Caffeine.newBuilder()
                .maximumSize(properties.getMaximumSize())
                .ticker(ticker)
                .expireAfter(new Expiry<String, Counter>() {
                    @Override
                    public long expireAfterCreate(String key, Counter value, long currentTime) {
                        return lifetime(value, currentTime);
                    }

                    @Override
                    public long expireAfterUpdate(String key, Counter value, long currentTime, long currentDuration) {
                        return lifetime(value, currentTime);
                    }

                    @Override
                    public long expireAfterRead(String key, Counter value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .build();
    }

    @Override
    public void beforeAttempt(LoginAttempt attempt) {
        long now = ticker.read();
        List<Slot> slots = slots(attempt);
        List<Slot> reserved = new ArrayList<>(slots.size());
        for (Slot slot : slots) {
            long[] rejected = {0};
            counters.asMap().compute(slot.key(), (key, current) -> {
                Counter counter = fresh(current, now);
                if (counter.lockedUntil() - now > 0) {
                    rejected[0] = counter.lockedUntil() - now;
                    return counter;
                }
                if (counter.failures() + counter.pending() >= slot.limit()) {
                    // 剩余额度已经被正在进行的尝试占满
                    rejected[0] = -1;
                    return counter;
                }
                return counter.withPending(counter.pending() + 1);
            });
            if (rejected[0] != 0) {
                release(reserved);
                if (rejected[0] > 0) throw new LoginLockedException(Duration.ofNanos(rejected[0]));
                throw new LoginLockedException("登录尝试过于频繁，请稍后再试", BUSY_RETRY_AFTER);
            }
            reserved.add(slot);
        }
    }

    @Override
    public void afterAttempt(LoginAttempt attempt, Outcome outcome) {
        Objects.requireNonNull(outcome, "outcome 不能为空");
        long now = ticker.read();
        for (Slot slot : slots(attempt)) {
            counters.asMap().compute(slot.key(), (key, current) -> switch (outcome) {
                case ERROR -> current == null ? null : current.withPending(Math.max(0, current.pending() - 1));
                case SUCCEEDED -> succeeded(slot, current, now);
                case REJECTED -> rejected(slot, current, now);
            });
        }
    }

    private Counter succeeded(Slot slot, Counter current, long now) {
        if (current == null) return null;
        int pending = Math.max(0, current.pending() - 1);
        // 锁定中（只会发生在锁定前已经开始的并发尝试）保持锁定；否则清空该账号的失败次数
        if (!slot.resetOnSuccess() || current.lockedUntil() - now > 0) return current.withPending(pending);
        return pending == 0 ? null : new Counter(0, pending, now, now + windowNanos, now);
    }

    private Counter rejected(Slot slot, Counter current, long now) {
        int pending = current == null ? 0 : Math.max(0, current.pending() - 1);
        Counter counter = fresh(current, now).withPending(pending);
        // 锁定期间回来的并发失败不再累加，避免解锁后立即再次锁定
        if (counter.lockedUntil() - now > 0) return counter;
        int failures = counter.failures() + 1;
        if (failures < slot.limit()) {
            return new Counter(failures, pending, counter.windowStart(), counter.windowEnd(), counter.lockedUntil());
        }
        log.warn("登录失败次数过多，已锁定{} {} 分钟", slot.description(), Math.max(1, Duration.ofNanos(lockNanos).toMinutes()));
        return new Counter(0, pending, now, now, now + lockNanos);
    }

    private void release(List<Slot> reserved) {
        for (Slot slot : reserved) {
            counters.asMap().computeIfPresent(slot.key(),
                    (key, current) -> current.withPending(Math.max(0, current.pending() - 1)));
        }
    }

    /** 时间窗和锁定都已过期时开始新的时间窗，保留进行中的尝试数。 */
    private Counter fresh(Counter current, long now) {
        if (current != null && (now - current.windowEnd() < 0 || now - current.lockedUntil() < 0)) return current;
        int pending = current == null ? 0 : current.pending();
        return new Counter(0, pending, now, now + windowNanos, now);
    }

    private long lifetime(Counter counter, long now) {
        long remaining = Math.max(counter.windowEnd() - now, counter.lockedUntil() - now);
        if (counter.pending() > 0) remaining = Math.max(remaining, windowNanos);
        return Math.max(1, remaining);
    }

    private List<Slot> slots(LoginAttempt attempt) {
        if (attempt == null) return List.of();
        String type = attempt.authType() == null ? "-" : attempt.authType();
        String account = normalizeAccount(attempt.principal());
        String ip = normalizeIp(attempt.clientIp());
        List<Slot> slots = new ArrayList<>(3);
        if (perAccountIp > 0 && account != null) {
            slots.add(new Slot("a|" + type + "|" + account + "|" + (ip == null ? "-" : ip), perAccountIp, true,
                    "账号 " + account + "（IP " + (ip == null ? "未知" : ip) + "）"));
        }
        if (perIp > 0 && ip != null) {
            slots.add(new Slot("i|" + ip, perIp, false, "IP " + ip));
        }
        if (perAccount > 0 && account != null) {
            slots.add(new Slot("u|" + type + "|" + account, perAccount, true, "账号 " + account + "（所有 IP）"));
        }
        return slots;
    }

    /** 忽略首尾空白和大小写，避免换个大小写就绕过账号维度；过长的值用摘要代替。 */
    static String normalizeAccount(String principal) {
        if (principal == null) return null;
        String value = principal.strip().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return null;
        if (value.length() <= MAX_ACCOUNT_LENGTH) return value;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String normalizeIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) return null;
        return TrustedProxyIpResolver.limitKey(clientIp.strip(), IPV6_PREFIX_LENGTH);
    }

    private record Slot(String key, int limit, boolean resetOnSuccess, String description) { }

    /** lockedUntil 晚于当前时间表示锁定中。 */
    private record Counter(int failures, int pending, long windowStart, long windowEnd, long lockedUntil) {
        Counter withPending(int value) {
            return new Counter(failures, value, windowStart, windowEnd, lockedUntil);
        }
    }
}
