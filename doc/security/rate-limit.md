# 限流与 IP 黑名单

[文档首页](../README.md) / [接口安全](README.md)

注解限流、业务黑名单和 Nginx 可信真实 IP。

## 本页导航

- [接口限流](#接口限流)
- [IP 黑名单](#ip-黑名单)
- [自定义 IP 获取](#自定义-ip-获取)
- [Nginx 真实 IP](#nginx-真实-ip)

## 接口限流

`@ApiLimit` 可以放在 Controller 类或方法上，方法配置覆盖类配置。默认同一客户端对同一接口每分钟最多调用 60 次，并按 IP 隔离：

```java
import com.yulinlin.security.annotation.ApiLimit;
import com.yulinlin.security.limit.LimitBy;

@RestController
public class VideoController {

    // 等价于 count=60、interval="1m"、by=LimitBy.IP
    @ApiLimit
    @PostMapping("/video/list")
    public R<?> list(@RequestBody VideoListPo request) {
        return R.ok(videoService.list(request));
    }

    // 设备 ID 缺失或非法时自动回退到真实 IP
    @ApiLimit(count = 20, interval = "10s", by = LimitBy.DEVICE)
    @PostMapping("/video/like")
    public R<?> like(@RequestBody VideoLikePo request) {
        return R.ok(videoService.like(request));
    }
}
```

只写 `@ApiLimit(count = 20)` 等价于 `count=20, interval="1m", by=LimitBy.IP`：同一 IP 对同一接口在本机一个 60 秒固定窗口内最多放行 20 次，第 21 次拒绝。窗口从该客户端的首次请求开始计时，满 interval 后下一次请求开启新窗口。

interval 支持 `500ms`、`10s`、`1m`、`1h` 等带单位的时长。没有 `@ApiLimit` 的接口不参与限流；`OPTIONS` 请求跳过限流计数，但仍先检查 IP 黑名单。

超限时拦截器抛出 `com.yulinlin.security.limit.ApiLimitException`，不写响应体、不提交响应，Controller 不会执行。异常继承 ResponseStatusException，默认 HTTP 429，携带 Retry-After 响应头。业务方可通过 @ExceptionHandler 自己决定提示文案、返回结构和状态码。异常提供 getCount()、getInterval()、getBy() 和 getRetryAfterSeconds()；重试时间为距离本窗口结束的秒数，向上取整且至少为 1。

引入 starter 且没有自定义处理器时，StarterExceptionHandler 保留 Retry-After 并返回默认 JSON：

```json
{
  "data": null,
  "code": 429,
  "crypt": false,
  "ok": false,
  "msg": "请求过于频繁，请稍后再试",
  "timestamp": 1792070400000
}
```

业务自定义示例（优先于 starter 的默认处理器）：

```java
import com.yulinlin.security.annotation.ApiCrypto;
import com.yulinlin.security.limit.ApiLimitException;
import com.yulinlin.security.limit.IpBlockedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class BusinessExceptionHandler {
    @ApiCrypto(false) // 使用全局加密时，明确让这份错误提示保持明文
    @ExceptionHandler(ApiLimitException.class)
    public ResponseEntity<Map<String, Object>> limited(ApiLimitException error) {
        return ResponseEntity.status(429)
                .headers(error.getHeaders())
                .body(Map.of(
                        "code", "VIDEO_REQUEST_TOO_FAST",
                        "message", "操作太频繁，请稍后再试",
                        "retryAfterSeconds", error.getRetryAfterSeconds()));
    }

    @ApiCrypto(false)
    @ExceptionHandler(IpBlockedException.class)
    public ResponseEntity<Map<String, Object>> blocked(IpBlockedException error) {
        // error.getIp() 可用于业务审计，不必返回给客户端。
        return ResponseEntity.status(403)
                .body(Map.of("code", "IP_BLOCKED", "message", "访问受限，请联系客服"));
    }
}
```

自定义处理器通过 headers(error.getHeaders()) 保留重试提示，也可按业务协议自行设置；不依赖 starter 时，同样可以使用上述处理器。不提供自定义处理器时由 Spring MVC 默认处理 HTTP 429，响应体采用应用自己的默认错误配置。

各接口按 IP 或设备 ID 独立计数，不活跃记录随 interval 到期淘汰。maximum-size 限制本机保留的计数器数量；达到容量上限而被提前淘汰的客户端再次访问时会重新计数。多实例各自计数，不提供全局统一额度。

### IP 黑名单

IP 黑名单由业务实现 `IpBlacklist` 接口，自行选择数据存储。接口接收 `IpResolver` 解析的完整客户端地址（默认只在连接来自可信代理时才采用转发头，见下文）：

```java
import com.yulinlin.security.limit.IpBlacklist;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SecurityConfiguration {

    @Bean
    public IpBlacklist ipBlacklist(IpBlacklistService service) {
        return service::isBlocked;
    }
}
```

一个简单的本地实现：

```java
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class IpBlacklistService {
    private final Set<String> blockedIps = ConcurrentHashMap.newKeySet();

    public boolean isBlocked(String ip) {
        return blockedIps.contains(ip);
    }

    public void block(String ip) {
        blockedIps.add(ip);
    }

    public void unblock(String ip) {
        blockedIps.remove(ip);
    }
}
```

没有业务 Bean 时，框架注册默认空实现并放行所有 IP。命中黑名单时拦截器抛出 `com.yulinlin.security.limit.IpBlockedException`，不写响应体、不设置状态码、不提交响应，也不进入 Controller 或消耗限流额度。异常继承 `ResponseStatusException`，默认 HTTP `403`，通过 `getIp()` 提供本次被拒绝的地址。黑名单检查对所有 Controller 生效，不要求存在 `@ApiLimit`，并且先于 `OPTIONS` 放行判断。

业务方使用上面的 `@ExceptionHandler(IpBlockedException.class)` 自定义状态码、返回结构及提示文案；是否明文响应也由业务处理器及加密配置决定。未自定义时由已有的 starter 异常处理器或 Spring MVC 默认异常处理机制处理 `403`，拦截器不再强制返回固定 JSON。原来依赖固定错误结构的业务应补充异常处理器。

`isBlocked` 会在每次业务请求进入 Controller 前执行，应使用快速查询，避免同步慢 SQL。可使用业务缓存，或将数据库黑名单定时加载到本地。拉黑、解除、过期时间、CIDR 规则和管理接口都属于业务实现；框架传入 `IpResolver` 解析的地址。实现抛出的异常不会被静默当作放行，避免安全检查在故障时无声失效。

### 自定义 IP 获取

`com.yulinlin.security.limit.IpResolver` 是可替换的函数接口，方法为 `String resolve(HttpServletRequest request)`。安全模块默认注册 `TrustedProxyIpResolver`；业务方声明同类型 Bean 后默认实现自动退让。`@ApiLimit` 和 `IpBlacklist` 共用该接口，同一请求内复用解析结果；设备标识缺失或无效时也使用此结果。

默认实现的规则：

1. 先取 TCP 连接地址 `request.getRemoteAddr()`。连接地址不在 `trusted-proxies` 中时直接使用它，**不读取任何转发头**。`trusted-proxies` 默认为空，所以不配置时客户端无法通过请求头伪造 IP。
2. 连接地址是可信代理时读取 `ip-header`（默认 `X-Forwarded-For`），**从右往左**逐跳检查：跳过可信代理，第一个不可信的地址就是客户端；全部可信时取最左侧一项。遇到 `unknown`、主机名等非法值立即停止，使用它右侧最近确认的一跳，因此客户端自己写在最左侧的伪造值不会被采用。
3. 每一跳可以带端口（`203.0.113.1:51234`、`[2001:db8::1]:443`），会去掉端口并规范化。同名头出现多行时按顺序拼接，只检查最右侧 32 跳。
4. `ip-header` 设为 `Forwarded` 时按 RFC 7239 解析每段的 `for=` 参数（支持引号和方括号 IPv6），`for=unknown`、`for=_hidden` 视为非法跳。
5. 设为其他名称（例如 `X-Real-IP`、`CF-Connecting-IP`）时按单值头处理：只有恰好一个合法 IP 才采用，缺失、多值或非法时回退连接地址。
6. 不再读取 `Proxy-Client-IP`、`WL-Proxy-Client-IP`、`HTTP_*` 等历史请求头。

收到带转发头的请求、但连接地址是本机或内网地址且不在 `trusted-proxies` 中时，每分钟最多输出一次 WARN，提示把代理地址加入配置。

限流计数时 IPv6 地址按 `ipv6-prefix-length`（默认 64）聚合，例如 `2001:db8:1:2::1` 和 `2001:db8:1:2:ffff::9` 共用 `2001:db8:1:2:0:0:0:0/64` 的额度，因为一个宽带或手机用户通常拥有整个 /64，可以随意更换地址。IPv4 不受影响；`IpBlacklist` 和业务代码拿到的仍是完整地址。设为 `128` 可关闭聚合。

> **升级提示**：旧版本默认使用 `HeaderIpResolver`（信任 `X-Forwarded-For` 第一项及一组历史请求头），任何客户端都能伪造 IP 绕过限流和黑名单。新版本默认只信任连接地址。部署在 Nginx 或网关之后的项目必须把代理的地址或网段加入 `trusted-proxies`，否则所有请求都会按代理 IP 计数。此前依赖 `X-Real-IP` 的项目，请设置 `ip-header: X-Real-IP`，或改用下文的 `X-Forwarded-For` 配置。

例如直接按连接地址限流：

```java
import com.yulinlin.security.limit.IpResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ClientIpConfiguration {
    @Bean
    public IpResolver ipResolver() {
        return request -> request == null ? null : request.getRemoteAddr();
    }
}
```

业务代码也可注入该 Bean 调用 `resolve(request)`。实现需要线程安全，避免每次调用执行慢 SQL。无请求时默认实现返回 `null`；限流中自定义实现返回空值会回退连接地址，抛出的异常直接向上传递。关闭 `limit.enabled` 只关闭限流及黑名单接入，仍可注入 IP 解析器。`starter` 中静态的 `RequestUtil.getIp()` 不会自动调用此 Bean；需要真实 IP 的代码应注入 `IpResolver`。

旧的 `HeaderIpResolver` 仍然保留，但只在显式声明为 Bean 时使用。只有当所有请求都经过会**覆盖**（而不是追加）上述全部请求头的网关、且应用端口无法被直接访问时才适合使用：

```java
@Bean
public IpResolver ipResolver() {
    return new com.yulinlin.security.limit.HeaderIpResolver();
}
```

### Nginx 真实 IP

后端由 Nginx 代理时推荐：

```nginx
location /api/ {
    if ($request_method = OPTIONS) {
        return 204;
    }

    rewrite ^/api/(.*)$ /$1 break;
    proxy_pass http://127.0.0.1:9091;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
}
```

```yaml
yulinlin:
  security:
    limit:
      # Nginx 与 Java 在同一台机器；不同机器时填写 Nginx 的内网地址或网段，例如 10.0.0.0/8
      trusted-proxies: 127.0.0.1, ::1
```

默认实现从右往左解析，所以 `$proxy_add_x_forwarded_for`（在客户端原有值后追加真实连接地址）和 `$remote_addr`（直接覆盖）都可以使用；推荐前者，链路更完整。Java 服务端口仍应只允许 Nginx 访问。

多层代理时，把每一层的地址都加入 `trusted-proxies`。例如 `客户端 → CDN → SLB → Nginx → Java`：Nginx 的地址必须可信，CDN 和 SLB 的回源网段也要加入，否则解析结果会停在 CDN 节点的 IP。也可以在 Nginx 用 `real_ip` 模块先恢复真实客户端 IP，再用 `$remote_addr` 覆盖转发头。CDN 只提供单值头时，可设置 `ip-header: CF-Connecting-IP` 之类的名称，同时只信任 CDN 回源网段。

Spring Cloud Gateway 等 Java 网关转发时同理：网关默认在 `X-Forwarded-For` 末尾追加连接地址，把网关所在的地址或网段加入 `trusted-proxies` 即可。不要同时开启 `server.forward-headers-strategy: native` 或 `framework`：容器会先改写 `getRemoteAddr()`，与本模块重复解析。两者同时配置时启动日志会输出 WARN；二选一即可，使用本模块时设为 `none`。

`LimitBy.DEVICE` 读取 `Device-Id`，接受最长 128 个字符的字母、数字、点、下划线、冒号和短横线。设备 ID 由客户端提供，能够被修改或轮换，因此视频列表、详情和防采集接口应优先按 IP；设备维度适合点赞、收藏等正常设备行为的额度隔离，不能替代登录鉴权。

限流配置默认值：

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true` | 是否处理 `@ApiLimit` |
| `maximum-size` | `50000` | 本机同时保留的计数器上限，不是单接口请求次数 |
| `ip-header` | `X-Forwarded-For` | 可信代理传递客户端 IP 的请求头；`X-Forwarded-For`、`Forwarded` 按链解析，其他名称按单值解析 |
| `device-id-header` | `Device-Id` | `LimitBy.DEVICE` 使用的请求头 |
| `trusted-proxies` | 空 | 可信代理的 IPv4、IPv6 地址或 CIDR；为空时不读取任何转发头 |
| `ipv6-prefix-length` | `64` | 限流时 IPv6 按此前缀聚合，取值 32～128，`128` 表示不聚合 |

---

下一步：返回[接口安全主题目录](README.md)按需选择相关专题。
