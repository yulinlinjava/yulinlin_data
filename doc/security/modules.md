# 安全模块选型

[文档首页](../README.md) / [接口安全](README.md)

按业务需要选择模块，登录和鉴权统一使用框架公开 API。

## 本页导航

- [引入模块](#引入模块)
- [JWT 与有状态登录](#jwt-与有状态登录)

## 引入模块

框架只内置一种登录实现 `security-jwt`，它已经包含公共 `security` 的能力。有状态会话或其他认证体系通过自定义 `ISecurityManager` 接入。

统一业务接口不等于屏蔽原生框架能力。配置归属、冲突规则及可复制的 YAML/Bean 案例见[原生配置与统一策略](native-config.md)。

注册多个 `ISecurityManager`，启动直接失败，不能用 `@Primary` 绕过。会话管理器 `LoginSessionManager` 也只允许一个。

| 业务需要 | 引入的制品 | 接入要求 |
| --- | --- | --- |
| 仅加密、限流或权限注解 | `security` | 不要求实现登录；未登录用户不能访问受保护方法 |
| 无状态 Token 登录 | `security-jwt` | 配置签名密钥，提供 UserStore 和所需 LoginAuthenticator |
| 有状态登录或完全自定义实现（含 Sa-Token、Spring Security、OAuth2 / SSO） | `security` | 提供 ISecurityManager，按需提供 LoginInterceptor，见[自定义安全实现](extension.md) |

仅使用公共能力时：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-security</artifactId>
    <version>4.0</version>
</dependency>
```

需要登录时，将 artifactId 换成对应模块即可。公共安全能力不要求引入 ORM 或数据库驱动。

公开使用规则：

- 登录统一调用 `SecurityUtil.login(LoginRequest)`，也可注入 `ISecurityManager`。
- 密码、密钥、自定义认证分别提供 `LoginAuthenticator<T>` Bean；`UserStore` 按用户 ID 加载用户。
- 可信业务按 ID 登录使用 `UserIdLogin`，不能直接接受客户端任意用户 ID。
- [登录防爆破](login-guard.md)默认开启，失败过多临时锁定并抛出 `LoginLockedException`；自定义登录参数重写 `principal()` 才能按账号计数。
- 限流、黑名单和登录防爆破共用 `IpResolver`；部署在 Nginx 或网关之后必须配置 `yulinlin.security.limit.trusted-proxies`，见[自定义 IP 获取](rate-limit.md#client-ip)。
- 自定义 `LoginInterceptor` Bean 会自动替换默认拦截器，不需要额外启用开关或重复注册。
- 没有自定义 CryptoCodec 且不配置设备密钥时，不处理接口加解密；登录、权限和限流仍可单独使用。自定义实现不要求 AES 密钥，详见[加密扩展](crypto-codec.md)。
- 存在 Codec 时无注解接口也参与全局加解密；ApiCrypto(false) 仅使该接口兼容请求、返回明文。要完全跳过，配置 exclude-paths，见[规则表](crypto.md#接口注解)。

## JWT 与有状态登录

| 能力 | security-jwt（内置） | 自定义有状态实现 |
| --- | --- | --- |
| 登录状态 | 无状态，不保存登录记录 | 由实现保存登录记录 |
| 登录调用 | `login(PasswordLogin / ApiKeyLogin / UserIdLogin / 自定义参数)` | 相同 |
| 注销 | 清理当前身份，客户端删除 Token；旧 Token 本身不会因此失效 | 可以使当前凭证立即失效 |
| 应用重启 | 密钥和校验配置不变、用户有效且 Token 未过期时仍可用 | 取决于实现的存储 |
| 停用或删除用户 | UserStore 拒绝加载后阻止后续访问 | 相同 |
| 修改密码或业务密钥 | 不自动撤销已签发 Token | 由实现决定 |
| 会话查询、踢人、数量限制 | 不支持 | 提供 `LoginSessionManager` |
| 多实例部署 | 各实例使用一致的签名配置和用户数据 | 各实例需要共享登录状态 |

只需要简单 Token 登录选 JWT。需要注销即失效、踢人、会话查询及数量限制时，实现 `ISecurityManager` 和 `LoginSessionManager`，见[自定义安全实现](extension.md#自定义有状态登录)和[会话管理](user.md#session-management)。

JWT 用户重新启用后，其尚未过期的旧 Token 可能继续使用。删除用户后不要复用旧 userId。

---

下一步：[用户模型与登录接口](user.md)。
