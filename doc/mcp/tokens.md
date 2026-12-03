# MCP 令牌管理

[文档首页](../README.md) / [MCP](README.md)

外部 AI 客户端通过令牌调用 MCP。模块提供签发、修改、轮换、禁用、启用、撤销、删除，并支持工具范围、业务属性、IP 白名单和限流。认证方式可扩展，静态令牌只是默认实现。

## 令牌格式与存储

```
ylmcp_{keyId}_{secret}
       │       └─ 32 字节随机数（base64url，43 位），只保存 SHA-256
       └─ 12 位小写字母数字，明文保存，唯一索引
```

认证时先按 `keyId` 查找，再对 `secret` 计算 SHA-256，用常量时间比较。`keyId` 也用于界面展示，列表中显示为 `ylmcp_{keyId}_****`，令牌泄露时可以据此定位。明文只在签发和轮换的响应里出现一次。

默认表为 `yulinlin_mcp_token`，启动时由 ORM 自动建表，数据按 `application-id` 隔离。旧版保存在 `yulinlin_mcp_record` 中的凭证（`kind=credential`）不再读取，升级后需要重新签发。旧记录可以手动删除。

## 状态

| 状态 | 说明 | 可执行操作 |
| --- | --- | --- |
| `ACTIVE` | 正常可用 | 修改、轮换、禁用、撤销 |
| `DISABLED` | 暂停，认证返回 401 | 启用、修改、轮换、撤销 |
| `EXPIRED` | 计算状态：`ACTIVE` 且已过期，不入库 | 修改 `expiresAt` 即可续期，也可撤销、删除 |
| `REVOKED` | 已撤销，不可恢复 | 只能删除 |

只有 `REVOKED` 和 `EXPIRED` 的令牌可以物理删除。

## 配置

```yaml
yulinlin:
  mcp:
    token:
      max-ttl-days: 0            # 非管理员签发/续期的最长有效天数；0 不限（允许永久）
      max-per-owner: 50          # 每个账号未撤销令牌上限；0 不限
      cache-seconds: 10          # 令牌全量内存缓存的刷新间隔；0 关闭，最大 300
      max-rotate-grace-seconds: 604800  # 轮换宽限期上限，最大 30 天
```

令牌数量通常很少，模块会把整张令牌表加载到内存，认证时不查库，不存在的 `keyId` 也不会打到数据库。每隔 `cache-seconds` 秒重新加载一次，本实例的修改会让下一次认证立即重新加载。多实例部署时，其他实例最多延迟 `cache-seconds` 才能看到禁用或撤销。需要立即生效时可以设为 0，代价是每次请求都按 `keyId` 查库。

## 权限规则

| 角色 | 能做什么 |
| --- | --- |
| 已登录用户 | 查看、签发、修改、轮换、禁用、启用、撤销、删除**自己的**令牌 |
| `canManage` | 管理所有人的令牌；为其他账号签发；设置 `attributes`；不受 `max-ttl-days` 限制 |

- 令牌所属账号必须通过 `canUse`，签发才会成功。
- 范围只能收窄：签发和修改时，范围里写明的工具名必须存在，并且所属账号要有 `canInvoke` 权限。每次调用时还会再次校验账号当前权限。
- 访问不属于自己的令牌时返回 404，不暴露令牌是否存在。

## 范围（scope）

| 写法 | 含义 |
| --- | --- |
| `*` 或省略 | 继承所属账号的全部工具权限 |
| `echo` | 精确工具名，与 `GET /api/mcp/tools` 返回的 `name` 完全一致 |
| `file.*` | 工具名前缀通配 |
| `@readonly` | 所有 `readOnly=true` 的工具 |
| `resource:...`、`prompt:...` | 预留，当前不参与判断 |

最终权限为 **所属账号当前权限 ∩ 范围**。`*` 不能和其他项混用，范围不能为空。`tools/list` 和 `tools/call` 都会按范围过滤，后台命令在提交和启动进程前也会重新检查。

**保存和返回的值就是上表的规范写法**，传什么读回什么。输入时也可以写带前缀的 `tool:echo`、`tool:file.*`，保存时会去掉 `tool:` 前缀，重复项会被去重。前端可以直接拿 `scope` 和 `GET /api/mcp/tools` 的 `name` 比较，不需要做任何转换：

- `["*"]`：全部工具
- 每一项都能在工具目录里找到：可以用勾选框编辑
- 包含 `*` 结尾的前缀、`@readonly` 或 `resource:` / `prompt:`：属于高级写法，勾选框无法完整表达

## 业务属性（attributes）

`attributes` 是令牌上的键值对。框架只负责存储和透传，不解释其含义，由业务工具自行读取并限制数据范围：

```java
@McpTool(name = "file.list", description = "列出目录", readOnly = true)
public List<FileItem> list(ListRequest request, McpCallContext context) {
    String root = context.attribute("file.root");   // 例如 /项目A
    return files.list(root, request.path());
}
```

也可以在调用链深处通过 `McpCallContext.current()` 获取上下文。只有 `canManage` 可以设置或修改 `attributes`，防止普通用户给自己放宽数据范围。键名限 1–64 位字母、数字或 `_.:-`，值最多 1024 字符，最多 32 项。

## IP 白名单与限流

- `allowedIps`：单个 IP 或 CIDR，支持 IPv4 和 IPv6，最多 32 项。空列表表示不限制。IP 取自 `request.getRemoteAddr()`，部署在反向代理后面时需要配置 `server.forward-headers-strategy`。
- `rateLimit`：每分钟最多调用次数，0 表示不限，按单实例计数。超出时返回 429。

## 轮换

轮换会重新生成 `secret`，`keyId` 保持不变。`graceSeconds` 内旧令牌仍然可用，方便客户端平滑切换；传 0 表示旧令牌立即失效。撤销会让宽限期内的旧令牌一起失效。

## 管理接口

默认前缀为 `/api/mcp`，使用网页登录身份，返回 `R` 包装。写请求必须带 `X-MCP-Action: mcp-management`，并通过 Origin 和 HTTPS 校验。令牌相关响应都设置了 `Cache-Control: no-store`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/mcp` | `enabled`、`manager`、`canUse` |
| PUT | `/api/mcp` | `{"enabled":true}` 启用或暂停，要求 `canManage` |
| GET | `/api/mcp/tools` | 当前账号有权限的工具（`name`、`description`、`readOnly`），供选择范围 |
| GET | `/api/mcp/credentials?owner=&status=&keyword=&page=1&size=20` | 分页列表，返回 `{items, total, page, size}`。`status` 取 `ACTIVE`、`DISABLED`、`EXPIRED`、`REVOKED`；`keyword` 模糊匹配名称或精确匹配 keyId；非管理员只能查自己的 |
| GET | `/api/mcp/credentials/{id}` | 详情 |
| POST | `/api/mcp/credentials` | 签发，返回 `{credential, token}`，`token` 只出现这一次 |
| PATCH | `/api/mcp/credentials/{id}` | 修改 `name`、`remark`、`expiresAt`、`scope`、`attributes`、`allowedIps`、`rateLimit`；字段为 null 或不传表示不改。`ownerId` 签发后不能改 |
| POST | `/api/mcp/credentials/{id}/rotate` | `{"graceSeconds":3600}`，返回新 `token` |
| POST | `/api/mcp/credentials/{id}/disable` | 禁用 |
| POST | `/api/mcp/credentials/{id}/enable` | 启用 |
| POST | `/api/mcp/credentials/{id}/revoke` | 撤销，不可恢复 |
| DELETE | `/api/mcp/credentials/{id}` | 物理删除，只限已撤销或已过期 |
| GET | `/api/mcp/credentials/{id}/usage` | 该令牌最近 50 条工具调用（扫描最近 1000 条审计） |
| GET | `/api/mcp/audit?type=manage&page=1` | 管理审计；`type=call`（默认）为工具调用审计，要求 `canManage` |

签发：

```json
POST /api/mcp/credentials
{
  "name": "数据分析",
  "remark": "给 BI 助手用",
  "ownerId": null,
  "expiresAt": 1798732800000,
  "scope": ["@readonly", "order_query"],
  "attributes": {"tenant": "t_001"},
  "allowedIps": ["10.0.0.0/8"],
  "rateLimit": 120
}
```

`ownerId` 为空表示自己，只有管理员可以填写其他账号。`expiresAt` 为 null 或 0 表示永久，正数为毫秒时间戳，必须晚于当前时间。

修改：

```json
PATCH /api/mcp/credentials/{id}
{"expiresAt": 0, "allowedIps": []}
```

`expiresAt: 0` 改为永久，`allowedIps: []` 取消 IP 限制，`remark: ""` 清空备注。至少要提供一个字段。内容没有变化的修改不会产生事件和审计。

### 响应与错误格式

所有管理接口都返回框架的 `R` 包装，业务数据在 `data` 里：

```json
{"code": 200, "ok": true, "msg": null, "data": { ... }, "crypt": false, "timestamp": 1764036000000}
```

**管理接口的异常由业务的全局异常处理负责**，框架不注册全局拦截器，报错格式和业务其他接口保持一致。框架只抛两类异常：

- `com.yulinlin.mcp.McpException`：带 `status()`（401、403、404、409、429），`getMessage()` 是可以展示给用户的原因；
- `IllegalArgumentException`：参数不合法，对应 400。

在业务已有的 `@RestControllerAdvice` 里加两个处理方法即可。同一个类里 Spring 会优先匹配更具体的异常类型，所以不会被兜底的 `Exception` 处理（例如“系统繁忙”）盖掉：

```java
import com.yulinlin.mcp.McpException;
import com.yulinlin.starter.domain.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(McpException.class)
    public ResponseEntity<R<?>> mcp(McpException e) {
        return ResponseEntity.status(e.status()).body(R.fail(e.status(), e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<R<?>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(R.fail(400, e.getMessage()));
    }

    // ……业务原有的兜底处理
}
```

如果业务的兜底处理写在另一个 `@RestControllerAdvice` 类里，并且设置了更高的 `@Order`，需要把上面两个方法放进同一个类，或者给它更高的优先级，否则仍会被兜底处理拦截。

按上面映射后，HTTP 状态码和 `code` 一致，`msg` 是可以直接展示给用户的原因：

| HTTP | 什么时候 |
| --- | --- |
| 400 | 参数不合法：工具名不存在、scope 写法错误、过期时间早于现在、超过 `max-ttl-days`、名称或备注过长、没有要修改的字段等 |
| 401 | 没有网页登录 |
| 403 | 没有权限：所属账号没有 `canUse`，或 scope 里有它没有 `canInvoke` 权限的工具；为他人签发、设置 `attributes`、启停 MCP、看审计需要 `canManage`；缺少 `X-MCP-Action` 请求头或 Origin 校验失败 |
| 404 | 令牌不存在，或者不属于当前账号（不区分这两种情况） |
| 409 | 并发修改冲突（重新读取后再改）；修改已撤销的令牌；删除还没撤销或过期的令牌 |
| 429 | 该账号未撤销的令牌数量已达 `max-per-owner` 上限 |

```json
{"code": 400, "ok": false, "msg": "未知工具: order_delete", "data": null}
```

### 签发结果

`POST /api/mcp/credentials` 和 `POST .../rotate` 返回 `{credential, token}`。`token` 是令牌明文，**只出现这一次**，前端要提示用户立即复制，关掉就再也看不到了：

```json
{"code": 200, "ok": true, "data": {
  "credential": {"id": "9f2c...", "keyId": "k3x9ab12cd34", "display": "ylmcp_k3x9ab12cd34_****", "name": "数据分析", "status": "ACTIVE", "...": "..."},
  "token": "ylmcp_k3x9ab12cd34_Q2xhdWRlIGlzIGF3ZXNvbWUgYW5kIHNlY3VyZQ"
}}
```

返回的令牌信息（`McpTokenView`）不包含任何 hash：

```json
{
  "id": "...", "keyId": "k3x9...", "display": "ylmcp_k3x9..._****",
  "name": "数据分析", "remark": "", "ownerId": "u1", "issuerId": "admin",
  "status": "ACTIVE", "expiresAt": 0, "scope": ["@readonly"],
  "attributes": {}, "allowedIps": [], "rateLimit": 0,
  "createdAt": 0, "updatedAt": 0, "rotatedAt": 0, "previousExpiresAt": 0,
  "lastUsedAt": 0, "lastUsedIp": ""
}
```

### 前端对接示例

管理接口用的是**网页登录身份**（和业务其他接口一样的登录 Token 或 Cookie），不是 MCP 令牌。写请求额外带 `X-MCP-Action: mcp-management`，并且从同源页面发出（跨域页面要把来源加进 `yulinlin.mcp.allowed-origins`）。

```js
// loginHeaders：业务现有的登录凭证，例如 {Authorization: 'Bearer <网页登录 token>'}
const api = (path, method = 'GET', body) => fetch('/api/mcp' + path, {
  method,
  headers: {
    ...loginHeaders,
    'Content-Type': 'application/json',
    ...(method === 'GET' ? {} : {'X-MCP-Action': 'mcp-management'}),
  },
  body: body ? JSON.stringify(body) : undefined,
}).then(r => r.json()).then(r => { if (!r.ok) throw new Error(r.msg); return r.data; });

// 1. 页面初始化：是否启用、当前账号是不是管理员、能不能用 MCP
const state = await api('');                         // {enabled, manager, canUse}

// 2. 签发弹窗：列出可授权的工具，供勾选 scope
const tools = await api('/tools');                   // [{name, description, readOnly}]

// 3. 签发，只展示一次明文
const issued = await api('/credentials', 'POST', {
  name: '运维助手', scope: ['command_execute', 'task_*', 'server_info'],
  expiresAt: Date.now() + 90 * 86400_000, allowedIps: ['10.0.0.0/8'],
});
showOnce(issued.token);

// 4. 列表、禁用、撤销
const page = await api('/credentials?page=1&size=20'); // {items, total, page, size}
await api(`/credentials/${issued.credential.id}/disable`, 'POST');
await api(`/credentials/${issued.credential.id}/revoke`, 'POST');
```

勾选框编辑 scope 的规则见上文[范围](#范围scope)：`scope` 为 `["*"]` 表示全部；每一项都能在 `/tools` 里找到时可以用勾选框编辑；含前缀通配、`@readonly` 等写法时按高级写法展示。

不想自己写页面时，也可以用 curl 或 Postman 按上面的接口直接签发，拿到 `token` 配到 AI 客户端里即可。

## 事件与管理审计

每次签发、修改、轮换、禁用、启用、撤销、删除都会发布 Spring 事件 `McpTokenEvent`，内容包括动作、操作后的令牌、操作人、IP、变化字段（`{字段: {from, to}}`）和时间。事件里不包含 token 或 hash。

默认的 `McpTokenAuditListener` 会把事件写入管理审计，可以通过 `/api/mcp/audit?type=manage` 查看，保留周期与调用审计相同。业务也可以自己监听这个事件，用来发通知、同步到其他系统等：

```java
@EventListener
public void onToken(McpTokenEvent event) {
    if (event.action() == McpTokenEvent.Action.ISSUE) notify(event.token().ownerId(), event.token().name());
}
```

事件处理失败只记录日志，不会回滚已完成的操作。

## Java 调用

```java
@Autowired McpTokenService tokens;

var actor = new McpTokenService.Actor(SecurityUtil.requireUser(), request.getRemoteAddr());
var issued = tokens.issue(actor, new McpTokenService.IssueRequest(
        "nightly-job", null, null, null, List.of("@readonly"), null, null, null));
String token = issued.token();          // 只返回这一次
tokens.rotate(actor, issued.credential().id(), 3600);
tokens.revoke(actor, issued.credential().id());
```

`Actor` 必须来自服务端认证，不能直接使用客户端提交的用户 ID。

## 扩展

- 换存储：实现 `McpTokenStore`，见[令牌存储](extension.md#令牌存储mcptokenstore)。
- 增加 OAuth、SSO、网关签名等认证方式：实现 `McpAuthenticator`，见[认证方式](extension.md#认证方式mcpauthenticator)。
- 签发、撤销时发通知或同步：监听 `McpTokenEvent`，见[监听令牌事件](extension.md#监听令牌事件)。
