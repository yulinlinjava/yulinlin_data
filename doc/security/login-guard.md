# 登录防爆破

[文档首页](../README.md) / [接口安全](README.md)

统一登录入口自动统计失败次数，达到上限后暂时锁定，挡住猜密码、撞库和验证码爆破。默认开启，无需改动业务认证器。

## 本页导航

- [默认规则](#默认规则)
- [配置](#配置)
- [锁定后的响应](#锁定后的响应)
- [自定义登录方式](#自定义登录方式)
- [多实例与自定义存储](#多实例与自定义存储)

## 默认规则

所有通过 `SecurityUtil.login(...)` 或 `ISecurityManager.login(...)` 的登录都会经过检查，包括 `PasswordLogin`、`ApiKeyLogin` 和自定义 `LoginRequest`。服务端可信的 `UserIdLogin` 不受限制。

在时间窗（默认 15 分钟）内分三个维度统计失败次数，任一维度达到上限就锁定该维度 15 分钟：

| 维度 | 默认上限 | 挡住什么 |
| --- | --- | --- |
| 账号 + IP | 5 次 | 针对单个账号猜密码 |
| IP | 20 次 | 一个 IP 轮换账号撞库、枚举用户名；IPv6 按 /64 合并 |
| 账号（不区分 IP） | 0，不启用 | 多个 IP 分布式猜同一个账号 |

- **什么算失败**：认证器抛出 `LoginException` 或返回 `null`。数据库、网络等其他异常不计入，避免故障时误锁用户。用户名不存在和密码错误一样计数，不会泄露账号是否存在。
- **锁定期间**：直接拒绝，不调用认证器，正确的密码也无法登录。
- **登录成功**：清除该账号的失败次数；IP 维度不清除，攻击者不能用自己的账号重置计数。
- **账号名**：去掉首尾空白并忽略大小写，换个大小写不能绕过。
- **并发请求**：正在进行的尝试也占用额度，同时发出大量请求不能突破上限，超出部分提示“登录尝试过于频繁，请稍后再试”。
- **客户端 IP**：与限流、黑名单使用同一个 `IpResolver`，部署在 Nginx 或网关之后时需要先配置 `trusted-proxies`，见[自定义 IP 获取](rate-limit.md#自定义-ip-获取)；否则所有请求都来自代理 IP，IP 维度会很快把所有人锁住。不在 Web 请求线程内的登录没有 IP，只按账号计数。

“账号”维度默认关闭，因为任何人只要知道用户名，就能故意输错把对方锁住。确实需要时建议同时在业务里加验证码，例如失败几次后要求图形验证码。

锁定发生时输出一条 WARN 日志，包含账号和 IP，方便排查和接入告警。

## 配置

```yaml
yulinlin:
  security:
    login-guard:
      enabled: true                    # false 关闭
      window: 15m                      # 统计时间窗，从该维度第一次失败开始计算
      lock-duration: 15m               # 锁定时长
      max-failures-per-account-ip: 5   # 0 表示不启用该维度
      max-failures-per-ip: 20
      max-failures-per-account: 0
      maximum-size: 100000             # 本机最多保留的计数器数量
```

公司出口、学校等大量用户共用一个 IP 时，可以适当调大 `max-failures-per-ip`。

## 锁定后的响应

锁定时抛出 `LoginLockedException`，它继承 `LoginException`，原有的登录异常处理仍然有效。建议单独处理，返回 429 和 `Retry-After`：

```java
@ExceptionHandler(LoginLockedException.class)
public ResponseEntity<R<Void>> loginLocked(LoginLockedException error) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, Long.toString(error.getRetryAfterSeconds()))
            .body(R.fail(429, error.getMessage()));
}
```

`getMessage()` 形如“登录失败次数过多，请 15 分钟后再试”，`getRetryAfter()` 返回剩余时间。Admin 案例的 `RbacExceptionHandler` 已按此处理。

## 自定义登录方式

框架通过 `LoginRequest.principal()` 知道被尝试的账号。`PasswordLogin` 返回用户名；自定义参数默认返回 `null`，只按 IP 计数。短信、邮箱验证码登录应返回手机号或邮箱，验证码只有 4～6 位，最需要按账号限制：

```java
public record SmsLogin(String phone, String code, String deviceType) implements LoginRequest {
    public SmsLogin { if (deviceType == null) deviceType = "default"; }
    @Override public String principal() { return phone; }
    @Override public String toString() { return "SmsLogin[凭证已隐藏]"; }
}
```

不同认证方式的账号分开计数，密码登录失败不会锁住同一用户的短信登录。`principal()` 只用于计数，不能返回密码、验证码等凭证。

## 多实例与自定义存储

默认实现 `LocalLoginAttemptGuard` 只在当前实例内存中计数，多实例部署时实际额度是实例数倍，重启后清零。需要严格共享计数时，提供一个 `LoginAttemptGuard` Bean 替换默认实现，例如基于 Redis：

```java
@Component
public class RedisLoginAttemptGuard implements LoginAttemptGuard {
    @Override
    public void beforeAttempt(LoginAttempt attempt) {
        // attempt.authType()、principal()、clientIp()；已锁定时抛 new LoginLockedException(剩余时间)
    }

    @Override
    public void afterAttempt(LoginAttempt attempt, Outcome outcome) {
        // SUCCEEDED 清除账号计数；REJECTED 累加失败次数；ERROR 不计数
    }
}
```

`beforeAttempt` 正常返回后，框架保证对同一次尝试恰好调用一次 `afterAttempt`；抛出异常时不会调用认证器，也不会再回调。`LoginAttempt` 不包含密码等凭证，`clientIp()` 是完整 IP。

---

下一步：返回[接口安全主题目录](README.md)按需选择相关专题。
