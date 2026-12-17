package com.yulinlin.data.security.auth;

/**
 * 登录防爆破扩展点：统一登录入口在调用认证器前后回调，适用于所有 LoginAuthenticator，
 * 服务端可信的 {@link UserIdLogin} 除外。默认实现是单机内存计数的 {@link LocalLoginAttemptGuard}；
 * 多实例需要严格共享计数时，可提供基于 Redis 等存储的同类型 Bean 替换。
 */
public interface LoginAttemptGuard {
    /** 不做任何限制。 */
    LoginAttemptGuard NONE = new LoginAttemptGuard() {
        @Override public void beforeAttempt(LoginAttempt attempt) { }
        @Override public void afterAttempt(LoginAttempt attempt, Outcome outcome) { }
    };

    /**
     * 调用认证器之前执行。已锁定或并发尝试过多时抛出 {@link LoginLockedException}，此时不会调用认证器，
     * 也不会再回调 {@link #afterAttempt}；正常返回后，框架保证对同一次尝试恰好回调一次 afterAttempt。
     */
    void beforeAttempt(LoginAttempt attempt);

    /** 报告认证结果。 */
    void afterAttempt(LoginAttempt attempt, Outcome outcome);

    enum Outcome {
        /** 凭证正确，返回了有效用户。 */
        SUCCEEDED,
        /** 认证器拒绝（抛出 LoginException 或返回 null），计入失败次数。 */
        REJECTED,
        /** 数据库、网络等基础设施异常，不计入失败次数。 */
        ERROR
    }
}
