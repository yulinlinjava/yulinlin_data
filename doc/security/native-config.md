# 原生配置与统一策略

[文档首页](../README.md) / [接口安全](README.md)

统一业务接口和少量跨实现策略，不重新包装第三方框架的全部配置。项目使用内置 `security-jwt`，或自定义 `ISecurityManager`。

## 本页导航

- [配置归属](#配置归属)
- [冲突与关闭行为](#冲突与关闭行为)
- [扩展点与验证边界](#扩展点与验证边界)

## 配置归属

| 内容 | 配置或扩展入口 |
| --- | --- |
| 是否提供统一会话管理、登录会话数量上限、查询分页 | `yulinlin.security.session.*` |
| 默认 Token 请求头与前缀 | `yulinlin.security.auth.token-header` / `token-prefix`；详见[适用范围](context.md#token-header) |
| 当前 JWT 的密钥、签发者、固定有效期 | `yulinlin.security.jwt.*`；完整替换协议使用 `JwtTokenCodec` |
| 自定义实现接入的外部框架（Sa-Token、Spring Security 等） | 使用该框架自己的配置，框架不代理 |

不增加通用 `csrf-enabled` 等配置去代理原生框架。原生配置保留各自语义，不保证不同框架的超时、会话排序或分布式能力相同。

## 冲突与关闭行为

| 情况 | 启动行为 |
| --- | --- |
| 注册多个 `ISecurityManager` | 报错，不能用 `@Primary` 混用 |
| JWT 显式 `session.enabled=true` | 报错；默认不参与统一管理 |

自定义有状态实现要完全交由原生框架管理数量，可配置：

```yaml
yulinlin:
  security:
    session:
      enabled: false
```

关闭后 `SecurityUtil.sessions()` 不提供管理入口，不接管数量上限，仍保留认证、会话原生过期和业务安全配置。

JWT 继续使用 [JWT 配置](jwt.md) 和 [JwtTokenCodec](token-codec.md)。自定义 Codec 时默认 Codec 退让，不强制提供它的签名密钥；不会额外创建有状态会话。

## 扩展点与验证边界

- `LoginSessionManager` 只替换查询、计数和踢人；不会替换实际认证存储或取消统一数量策略。
- 自定义 `ISecurityManager` 时内置 JWT 整体退让；业务负责完整认证生命周期。
- 启动检查只覆盖配置属性。不要在运行时或单次原生登录参数中重新覆盖已归属统一策略的字段；任意用户代码的行为不可能由启动检查穷尽证明。

业务调用 `LoginSessionManager.countSessions(userId)`、`kickoutSession(userId, sessionId, reason)`、`kickoutAll(userId, reason)` 不需要知道底层实现。对外 `sessionId` 是管理标识，不是登录凭证。管理接口的授权和审计由业务负责；能力差异和全局列表支持以 `capabilities()` 为准。

---

下一步：[统一会话管理](user.md#session-management)、[自定义安全实现](extension.md)。
