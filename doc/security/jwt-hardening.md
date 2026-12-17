# JWT 防盗用：环境绑定、Cookie 与 refresh 轮换

[文档首页](../README.md) / [接口安全](README.md)

让 Token 被偷后难以冒用：绑定国家和业务指定的请求头（默认语言、时区），浏览器改用 HttpOnly Cookie，短 access token 配合 refresh 轮换。三项默认全部关闭，可按 deviceType 分端开启。

前置阅读：[无状态 JWT 登录](jwt.md)、[登录上下文](context.md)。客户端 IP 与可信代理见[限流与 IP 黑名单](rate-limit.md)。

## 本页导航

- [三项能力与默认值](#三项能力与默认值)
- [完整配置示例](#完整配置示例)
- [环境绑定](#环境绑定)
- [Cookie 与 CSRF](#cookie-与-csrf)
- [refresh 轮换](#refresh-轮换)
- [刷新与注销接口](#刷新与注销接口)
- [客户端对接](#客户端对接)
- [校验失败时收到什么](#校验失败时收到什么)
- [升级与兼容](#升级与兼容)

## 三项能力与默认值

| 能力 | 解决什么问题 | 开关 | 默认 |
| --- | --- | --- | --- |
| 环境绑定 | Token 被拿到别的国家，或绑定的请求头（默认语言、时区，可自定义）不同的设备上使用时失效 | `binding.enabled`，可按端覆盖 | 关闭 |
| Cookie | 浏览器的 Token 放进 HttpOnly Cookie，脚本（含 XSS）读不到；写请求校验 CSRF | `cookie.enabled` + `cookie.device-types` | 关闭 |
| refresh 轮换 | access token 只活 15 分钟；refresh token 每用一次换一枚新的，旧的被再次使用时作废该设备全部 Token；注销即失效 | `refresh.enabled` | 关闭 |

三项相互独立，可以只开其中一项。全部关闭时与原来的纯无状态 JWT 完全一致，不需要改任何代码或配置。

## 完整配置示例

以“安卓 App 用请求头、浏览器（H5 与 PC）用 Cookie”为例，登录时分别传 `deviceType` 为 `android` 和 `web`：

```yaml
yulinlin:
  security:
    limit:
      trusted-proxies: 10.0.0.0/8      # 经过 Nginx/网关时必须配置，否则拿不到真实客户端 IP
    jwt:
      secret: ${YULINLIN_JWT_SECRET}
      refresh:
        enabled: true
        access-ttl: 15m                # access token 有效期
        ttl: 30d                       # 一次登录最长 30 天，从登录时算起，轮换不会延长
        idle-timeout: 7d               # 超过 7 天没刷新即失效
        store: auto                    # auto：有 StringRedisTemplate 用 Redis，否则内存；也可写 memory / redis
        header: X-Refresh-Token        # 请求头端（安卓）刷新时传 refresh token 的请求头
      binding:
        enabled: true                  # 全局开启，任一项变化即失效
        country: true                  # 国家由服务端按 IP 判断
        # country-header: CF-IPCountry # 可选：读取可信代理写入的国家码
        headers:                       # 绑定哪些请求头由业务决定；不写时默认为下面两项
          - name: Accept-Language
            match: language            # exact（默认，原值比较）/ language / time-zone
          - name: X-Time-Zone
            match: time-zone
        devices:                       # 按 deviceType 覆盖；未写的项继承上面的值
          android:
            headers:                   # 写了 headers 就整体替换全局列表
              - name: Accept-Language
                match: language
              - name: X-Time-Zone
                match: time-zone
              - name: X-App-Channel    # 例如安卓额外绑定渠道号
          web:
            enabled: true
      cookie:
        enabled: true
        device-types: [web]            # 只有这些端用 Cookie，其余端仍用请求头
        access-name: YL_AT
        refresh-name: YL_RT
        csrf-name: YL_CSRF             # 前端可读，写请求把它的值放进 csrf-header
        csrf-header: X-CSRF-Token
        path: /
        refresh-path: /                # 建议改成刷新接口路径，如 /auth/refresh
        secure: true
        same-site: Lax                 # Strict / Lax / None（None 必须 secure）
        # domain: example.com
```

所有项修改后重启生效。启动时会检查配置：例如开启国家绑定却没有国家识别方式、Cookie 模式没写 `device-types`、`same-site=None` 却没有 `secure`，都会直接启动失败并提示原因。

## 环境绑定

签发时记录国家和 `headers` 中列出的请求头，之后每个请求重新读取并比对，**任何一项变化**都判为失效。签发时没取到的值记为“没有”，之后变成“有”也算变化。

- **国家**：服务端按客户端 IP 判断，客户端不用上报，规范成 ISO 3166-1 两位大写（如 `CN`）。`country: false` 关闭。
- **请求头**：绑定哪些头完全由业务配置，最多 16 个，名称不区分大小写。每个头选一种比较方式：

| match | 比较方式 | 适合 |
| --- | --- | --- |
| `exact`（默认） | 去掉首尾空白后原值比较；Token 里只保存哈希，不保存原值 | App 渠道、设备型号、客户端版本等自定义头 |
| `language` | 按 `Accept-Language` 规则取权重最高的一项，规范成 `zh-CN` 这样的标签 | `Accept-Language` |
| `time-zone` | 按 IANA 时区规范化（如 `Asia/Shanghai`，`UTC` 与 `Z` 视为相同），非法值视为“没有” | 客户端上报的时区头 |

不写 `headers` 时默认绑定 `Accept-Language`（language）和 `X-Time-Zone`（time-zone）。写 `headers: []` 表示只绑定国家。`devices.<端>.headers` 写了就整体替换全局列表，不写则继承。同名头出现多次时按顺序拼接后比较；单个头超过 1024 字符视为“没有”。

绑定的头要选客户端每次都会带、而且同一设备上不会变的值。像客户端版本号这种升级就会变的头，绑定后用户每次升级都要重新登录。

客户端 IP 使用与限流、黑名单相同的 `IpResolver`，遵守 `trusted-proxies`。

**国家识别必须由业务接入**，框架不内置 IP 库。二选一：

```java
@Bean
CountryResolver countryResolver(GeoIpService geo) {
    // 返回两位国家码，识别不了返回 null；查询服务故障应抛异常，不要返回 null
    return (clientIp, request) -> geo.countryCode(clientIp);
}
```

`GeoIpService` 为示意的业务类，可以用 MaxMind GeoLite2、ip2region 或自有服务实现。如果入口在 Cloudflare、CloudFront 等会写国家码请求头的代理后面，也可以不写代码，配置 `binding.country-header: CF-IPCountry`；该请求头只在 TCP 直连方属于 `trusted-proxies` 时读取，`trusted-proxies` 为空时启动失败。

只想绑定请求头时，把 `country` 设为 `false`。没有当前 Web 请求（例如在定时任务里校验 Token）时无法比对，按失效处理。

## Cookie 与 CSRF

`device-types` 中的端登录后，Token 不再出现在响应体（`LoginResult.token` 与 `refreshToken` 为 `null`），而是通过 `Set-Cookie` 下发：

- access Cookie、refresh Cookie：`HttpOnly`、`Secure`、`SameSite` 按配置，脚本读不到。
- CSRF Cookie：非 HttpOnly，前端读取后在**写请求**（GET、HEAD、OPTIONS、TRACE 以外的方法）的 `X-CSRF-Token` 请求头里带上。CSRF 值的哈希签在 Token 里，与本次登录绑定，伪造或拿别的登录的值都会被拒绝。

请求时拦截器先读 `Authorization` 请求头，没有再读 access Cookie。Token 的来源必须与它所属的端一致：Cookie 端的 Token 放进请求头、请求头端的 Token 放进 Cookie，都会被拒绝。

开启 Cookie 后框架会自动使用 `JwtLoginInterceptor`。如果业务自定义了 `LoginInterceptor`，必须继承 `JwtLoginInterceptor`，否则启动失败。Cookie 端登录必须在 Web 请求里进行（需要写响应头）。

前端与后端跨域部署时，需要 CORS 允许凭证（`allowCredentials`）并放行 `X-CSRF-Token` 和绑定用到的自定义请求头（如 `X-Time-Zone`），前端请求设置 `credentials: 'include'`；跨站部署还需要 `same-site: None`。

## refresh 轮换

- 登录时同时签发 access token（默认 15 分钟）和 refresh token。请求头端从 `LoginResult.refreshToken` 取得 refresh token；Cookie 端放在 refresh Cookie 里。
- refresh token 每用一次就作废，换发一组新的 access + refresh token。
- 已经用过的 refresh token 再次出现，说明它被复制过：框架作废**该设备这次登录**的全部 Token（包括还没过期的 access token），其他设备不受影响。
- 一次登录最长 `ttl`（默认 30 天，从登录算起）；超过 `idle-timeout`（默认 7 天）没刷新也会失效。
- 开启后每个请求会检查所属登录是否已被撤销，`logout()` 也会立即撤销该设备的全部 Token。

**存储**：refresh token 只在服务端保存哈希。默认 `store: auto`，项目里有 `StringRedisTemplate`（引入 `spring-boot-starter-data-redis`）时使用 Redis，否则使用单机内存。内存存储在重启后全部失效，只适合单实例。多实例部署必须使用 Redis，或注册自己的 `RefreshTokenStore` Bean（自定义 Bean 优先）。Redis 键前缀通过 `refresh.redis-key-prefix` 配置，默认 `yulinlin:jwt:refresh:`。

同一个 refresh token 被两个请求同时使用时，只有一个能成功，另一个按“重复使用”处理并作废该设备的登录。客户端必须保证同一时间只发起一次刷新（见下方示例）。

## 刷新与注销接口

框架不自动注册接口，业务在 Controller 里调用 `JwtSecurityManager`：

```java
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final JwtSecurityManager jwt;

    public AuthController(JwtSecurityManager jwt) {
        this.jwt = jwt;
    }

    /** Cookie 端读 refresh Cookie（需带 X-CSRF-Token）；请求头端读 X-Refresh-Token 请求头。 */
    @ApiPublic
    @PostMapping("/refresh")
    public LoginResult refresh() {
        return jwt.renew();
    }

    @ApiPublic
    @PostMapping("/logout")
    public void logout() {
        jwt.logout();
    }
}
```

安卓也可以把 refresh token 放在请求体里，然后调用 `jwt.renew(refreshToken)`。刷新时同样校验环境绑定；环境变化的刷新请求会作废该设备的登录。

## 客户端对接

**浏览器（H5 与 PC）**：access 与 refresh Token 由浏览器自动携带，脚本只需处理时区、CSRF 和刷新。

```javascript
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
const readCookie = name => document.cookie.split('; ').find(c => c.startsWith(name + '='))?.slice(name.length + 1);
let refreshing = null;

async function api(url, options = {}) {
  const send = () => fetch(url, {
    ...options,
    credentials: 'include',
    headers: { ...options.headers, 'X-Time-Zone': timeZone, 'X-CSRF-Token': readCookie('YL_CSRF') ?? '' },
  });
  let response = await send();
  if (response.status === 401) {
    // 同一时间只刷新一次，避免同一个 refresh token 被并发使用而导致整个登录被作废
    refreshing ??= fetch('/auth/refresh', {
      method: 'POST', credentials: 'include',
      headers: { 'X-Time-Zone': timeZone, 'X-CSRF-Token': readCookie('YL_CSRF') ?? '' },
    }).finally(() => { refreshing = null; });
    if ((await refreshing).ok) response = await send();
    else location.href = '/login';
  }
  return response;
}
```

浏览器会自动发送 `Accept-Language`；登录请求同样要带 `X-Time-Zone`。绑定了其他自定义头时，在同一处一并加上。

**安卓**：Token 仍放在 `Authorization` 请求头，同时上报绑定的请求头（OkHttp 默认不带 `Accept-Language`）。

```java
OkHttpClient client = new OkHttpClient.Builder()
        .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                .header("Accept-Language", Locale.getDefault().toLanguageTag())
                .header("X-Time-Zone", TimeZone.getDefault().getID())
                .header("Authorization", "Bearer " + tokenStore.accessToken())
                .build()))
        // 401 时用 refresh token 换新 Token；方法加锁，保证同时只刷新一次
        .authenticator((route, response) -> tokenStore.refreshOnce(response))
        .build();
```

`tokenStore` 为示意的 App 内部类，负责把 Token 保存在 EncryptedSharedPreferences 等安全存储里，并在刷新时以 `X-Refresh-Token` 请求头调用刷新接口。登录和刷新请求同样要带全部绑定的请求头。

**清空数据或重装**：浏览器清空 Cookie、App 清除数据或重装后，本地 Token 随之消失，用户重新登录即可，服务端不需要处理。旧 Token 如果之前被复制，仍受环境绑定和 refresh 轮换的约束。

严格模式下，用户出国、切换 VPN 节点、修改系统语言或时区（或其他绑定头的值变化），都需要重新登录。

## 校验失败时收到什么

绑定或轮换校验失败时抛出 `TokenRejectedException`（继承 `LoginException`），处理方式与 Token 过期相同：受保护接口返回 401，公开接口按匿名放行。刷新接口里 `renew()` 抛出的异常如果没有被业务的全局异常处理器接管，MVC 直接返回 401；接管 `LoginException` 的项目请同样返回 401。需要区分提示时读取 `reason()`：

| reason | 含义 |
| --- | --- |
| `ENVIRONMENT_CHANGED` | 国家或绑定的请求头变化；`detail()` 为 `country` 或变化的请求头名称 |
| `CSRF_INVALID` | Cookie 端的写请求缺少或带错 CSRF 值 |
| `TOKEN_SOURCE_MISMATCH` | Token 的传递方式与该端配置不符 |
| `SESSION_REVOKED` | 所属登录已注销或被撤销，或 Token 签发于开启 refresh 之前 |
| `REFRESH_INVALID` | refresh token 不存在或格式错误 |
| `REFRESH_EXPIRED` | 超过最长有效期或闲置时间 |
| `REFRESH_REUSED` | 已用过的 refresh token 再次出现，该设备的全部 Token 已作废 |

异常消息和日志不包含 Token、CSRF 值或具体的环境值。

## 升级与兼容

- 三项全部默认关闭，升级后行为不变。
- 某个端开启环境绑定后，该端之前签发的 Token 全部失效；开启 refresh 后，之前签发的 access token 全部失效。用户需要重新登录一次。
- `LoginResult` 新增 `refreshToken`、`refreshExpiresAt` 两个字段，未开启 refresh 时为 `null`；原有四参数构造方法保留。
- 自定义 `JwtTokenCodec` 时，开启任一项都需要支持绑定声明，见[自定义 Token 生成与解析](token-codec.md)；否则登录时报错。
- 环境、CSRF 哈希和登录标识以明文签在 JWT 里，只防篡改、不加密，不要依赖它们保密。

---

下一步：返回[接口安全主题目录](README.md)按需选择相关专题。
