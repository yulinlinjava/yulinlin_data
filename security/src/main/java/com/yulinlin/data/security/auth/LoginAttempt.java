package com.yulinlin.data.security.auth;

/**
 * 一次需要防爆破保护的登录尝试，不包含密码等凭证。
 *
 * @param authType  服务端认证器的 name()，例如 password、sms
 * @param principal 被尝试的账号标识（{@link LoginRequest#principal()}），没有时为 null
 * @param clientIp  通过 IpResolver 解析出的完整客户端 IP；非 Web 调用时为 null
 */
public record LoginAttempt(String authType, String principal, String clientIp) {
}
