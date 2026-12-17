package com.yulinlin.data.security.auth;

import java.time.Duration;
import java.util.Objects;

/** 登录失败次数过多被暂时锁定；锁定期间即使凭证正确也会被拒绝。Web 层可据此返回 429 和 Retry-After。 */
public class LoginLockedException extends LoginException {
    private final Duration retryAfter;

    public LoginLockedException(Duration retryAfter) {
        this(describe(retryAfter), retryAfter);
    }

    public LoginLockedException(String message, Duration retryAfter) {
        super(message);
        Objects.requireNonNull(retryAfter, "retryAfter 不能为空");
        this.retryAfter = retryAfter.isNegative() ? Duration.ZERO : retryAfter;
    }

    /** 距离解锁的剩余时间。 */
    public Duration getRetryAfter() {
        return retryAfter;
    }

    /** 向上取整的剩余秒数，至少为 1，可直接用于 Retry-After 响应头。 */
    public long getRetryAfterSeconds() {
        long seconds = retryAfter.toSeconds() + (retryAfter.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }

    private static String describe(Duration retryAfter) {
        long seconds = retryAfter == null ? 1 : Math.max(1, retryAfter.toSeconds() + (retryAfter.toNanosPart() > 0 ? 1 : 0));
        if (seconds < 60) return "登录失败次数过多，请 " + seconds + " 秒后再试";
        return "登录失败次数过多，请 " + ((seconds + 59) / 60) + " 分钟后再试";
    }
}
