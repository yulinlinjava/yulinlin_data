package com.yulinlin.data.security.auth;

/** 登录参数协议；按服务端注册的 LoginAuthenticator 分发，不接受客户端指定任意 Java 类型。 */
public interface LoginRequest {
    /** 登录元数据，不是认证凭证；省略时内置参数类使用 default。 */
    String deviceType();

    /**
     * 被尝试登录的账号标识（用户名、手机号等），只用于登录防爆破按账号计数，不是凭证。
     * 返回 null 时只按 IP 计数；自定义的短信、邮箱登录参数应返回手机号或邮箱。
     */
    default String principal() {
        return null;
    }
}
