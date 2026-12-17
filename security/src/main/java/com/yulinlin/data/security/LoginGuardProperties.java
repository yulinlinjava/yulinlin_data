package com.yulinlin.data.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Objects;

/** 登录防爆破：统计时间窗内的失败次数，达到上限后锁定一段时间。上限设为 0 表示不启用该维度。 */
@ConfigurationProperties("yulinlin.security.login-guard")
public class LoginGuardProperties {
    /** 是否启用默认的单机内存防爆破。 */
    private boolean enabled = true;

    /** 统计失败次数的时间窗，从该维度第一次失败开始计算。 */
    private Duration window = Duration.ofMinutes(15);

    /** 达到上限后的锁定时长；锁定期间正确的密码也会被拒绝。 */
    private Duration lockDuration = Duration.ofMinutes(15);

    /** 同一账号 + 同一 IP 的失败上限：挡住针对单个账号的猜密码。 */
    private int maxFailuresPerAccountIp = 5;

    /** 同一 IP 的失败上限（不区分账号）：挡住一个 IP 轮换账号撞库或枚举用户名。 */
    private int maxFailuresPerIp = 20;

    /**
     * 同一账号的失败上限（不区分 IP）：挡住多 IP 分布式猜同一个账号。
     * 默认 0（不启用），因为任何人都能借此把别人的账号锁住；需要时请结合验证码使用。
     */
    private int maxFailuresPerAccount = 0;

    /** 本机最多保留的计数器数量。 */
    private long maximumSize = 100_000;

    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Duration getWindow() { return window; }

    public void setWindow(Duration window) { this.window = positive(window, "window"); }

    public Duration getLockDuration() { return lockDuration; }

    public void setLockDuration(Duration lockDuration) { this.lockDuration = positive(lockDuration, "lock-duration"); }

    public int getMaxFailuresPerAccountIp() { return maxFailuresPerAccountIp; }

    public void setMaxFailuresPerAccountIp(int value) { this.maxFailuresPerAccountIp = notNegative(value, "max-failures-per-account-ip"); }

    public int getMaxFailuresPerIp() { return maxFailuresPerIp; }

    public void setMaxFailuresPerIp(int value) { this.maxFailuresPerIp = notNegative(value, "max-failures-per-ip"); }

    public int getMaxFailuresPerAccount() { return maxFailuresPerAccount; }

    public void setMaxFailuresPerAccount(int value) { this.maxFailuresPerAccount = notNegative(value, "max-failures-per-account"); }

    public long getMaximumSize() { return maximumSize; }

    public void setMaximumSize(long maximumSize) {
        if (maximumSize < 1) throw new IllegalArgumentException("yulinlin.security.login-guard.maximum-size 必须大于 0");
        this.maximumSize = maximumSize;
    }

    private static Duration positive(Duration value, String name) {
        Objects.requireNonNull(value, "yulinlin.security.login-guard." + name + " 不能为空");
        if (value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException("yulinlin.security.login-guard." + name + " 必须大于 0");
        }
        return value;
    }

    private static int notNegative(int value, String name) {
        if (value < 0) throw new IllegalArgumentException("yulinlin.security.login-guard." + name + " 不能小于 0");
        return value;
    }
}
