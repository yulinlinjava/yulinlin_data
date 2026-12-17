# MCP AI 运维：命令、脚本与进程

[文档首页](../README.md) / [MCP](README.md)

业务项目引入 `mcp-tools-ops`，打开开关并签发令牌后，外部 AI（Claude、Cursor 等）就能通过 MCP 在这台服务器上执行命令和 sh 脚本、跟进后台任务、查看和停止进程、查看服务器信息，帮你排查和运维。

**执行权限等同于应用进程的系统账号，不是沙箱。** 拿到能调用 `command_execute` 且覆盖 `host:<实例>:exec` 的令牌，就等于拿到了这台机器上这个账号的 shell。开启前请先看完[安全建议](#安全建议)。

## 能做什么

| 开关 | 工具 | 用途 |
| --- | --- | --- |
| `command.enabled` | `command_execute` | 用 shell 执行命令或多行脚本（如 `bash /opt/scripts/deploy.sh`），立即返回后台任务 |
| | `task_list`、`task_get`、`task_output`、`task_cancel` | 查看任务、读取输出、取消任务 |
| `process.enabled` | `process_list`、`process_stop` | 查看进程的 CPU、内存、启动参数；按身份停止进程 |
| `monitor.enabled` | `server_info` | 当前服务器 / 容器的系统、Java、CPU、内存、磁盘、网卡 |

打开 `process.enabled` 后还会提供内置[提示词模板](prompts.md#内置模板) `ops.diagnose_load`（排查服务器负载），需要 `prompt:ops.diagnose_load:get` 权限。

这些工具都通过 `tools/list` 发布了完整的输入输出 Schema 和逐字段说明，连接时的 [instructions](configuration.md#服务说明instructions) 里也会按令牌能用的工具自动加上使用要点，AI 不需要读本文档就能用。

## 接入

前提：已按[快速接入](integration.md)完成核心模块的接入（权限、放行 `/mcp`、管理接口可用）。

1. 引入依赖：

```xml
<dependency>
    <groupId>com.yulinlin</groupId>
    <artifactId>yulinlin-mcp-tools-ops</artifactId>
    <version>4.0</version>
</dependency>
```

2. 打开需要的开关。引入模块后仍需显式打开，默认全部关闭：

```yaml
yulinlin:
  mcp:
    enabled: true
    application-id: order-service
    instance-id: server-01            # 每台服务器必须不同：权限、审计和任务都按它区分机器
    tools:
      ops:
        command:
          enabled: true
          shell: /bin/bash
          default-timeout-seconds: 3600 # 0 不限时，最大 604800
          max-concurrent: 4             # 本机同时运行的命令数，1–256
          max-command-bytes: 65536      # 命令原文上限
          max-output-bytes: 8388608     # 每个任务最多保存 8 MiB 输出
          audit-command: true           # 审计记录命令原文（默认开）
          output-directory: mcp-data    # 输出文件目录
          retention: 30d                # 已结束任务及其输出的保留时间
          max-memory-tasks: 2000        # 没有 TaskStore 时内存里最多保留的任务数
        process:
          enabled: true
        monitor:
          enabled: true
```

3. 给运维账号授予权限（RBAC 权限码，见下面的[权限](#权限)），再签发一个运维专用令牌，建议同时设置 IP 白名单：

```json
POST /api/mcp/credentials
{"name": "运维助手", "scope": ["command_execute", "task_*", "process_*", "server_info", "host:server-01:*"], "allowedIps": ["10.0.0.0/8"]}
```

令牌范围写法见[令牌管理](tokens.md#范围scope)。`task_*` 是前缀通配，等价于 `task_list`、`task_get`、`task_output`、`task_cancel`；`host:server-01:*` 覆盖这台机器的全部运维动作。

4. 在 AI 客户端里配置这台服务器：地址 `https://<这台服务器>/mcp`，请求头 `Authorization: Bearer ylmcp_...`。

## 权限

调用运维工具除了工具本身的 `tool:<工具名>:invoke`，还需要按实例（`yulinlin.mcp.instance-id`）的权限。两类权限都必须**同时被令牌 scope 覆盖且账号拥有**（账号权限码加 `mcp:` 前缀）：

| 工具 | 追加的权限 | 账号权限码示例 |
| --- | --- | --- |
| `server_info` | `host:<实例>:read` | `mcp:host:server-01:read` |
| `process_list` | `host:<实例>:process-read`（可以看到完整启动参数） | `mcp:host:server-01:process-read` |
| `process_stop` | `host:<实例>:process-stop` | `mcp:host:server-01:process-stop` |
| `command_execute`、`task_cancel` | `host:<实例>:exec` | `mcp:host:server-01:exec` |
| `task_list`、`task_get`、`task_output` | 无 | — |

- 实例段支持 `*` 和 `|`，例如 `mcp:host:*:read` 允许查看所有机器的服务器信息，`mcp:host:web-01|web-02:exec` 只允许在两台机器上执行命令。
- `task_*` 默认只能看到、取消**当前令牌**创建的任务。查看或取消其他令牌创建的任务，需要账号有 `mcp:manage` 且令牌 scope 覆盖 `mcp:*:manage`（scope 为 `*` 时自动覆盖）。
- 权限在每次调用时由工具链同步校验；命令开始执行后，令牌被撤销或过期不会终止已经在运行的进程，需要时用 `task_cancel` 或 `process_stop`。

## 多台服务器

**每台服务器单独配置一个 MCP 连接，直连机器，不要走负载均衡。**

- 命令在接到请求的那台机器上执行。连负载均衡地址时，AI 每次调用可能落到不同机器，它不知道自己在操作哪台。
- 任务输出只保存在执行它的机器上，`task_output` / `task_cancel` 必须打到同一台，打到其他机器返回 `CONFLICT`。

在 AI 客户端里按机器命名，例如 `order-01`、`order-02`，各自指向机器的 IP 或内网域名。

令牌有两种管理方式：

| 方式 | 配置 | 特点 |
| --- | --- | --- |
| 各自独立（默认） | MCP 数据存在每台服务器自己的数据源里 | 开箱即用；但每台都要单独签发和撤销令牌 |
| 共享一个 MCP 小库（推荐，多台时） | 每台服务器另配一个数据源指向同一个小库，`yulinlin.mcp.store.group` 指向它，所有服务器用**同一个** `application-id`、**不同的** `instance-id` | 签发一次所有机器可用，撤销一次全部失效（其他实例最多延迟 `auth.token.cache-seconds`）；任务记录集中，`task_list` 能看到所有机器的任务并带 `instanceId`。业务库不受影响；这个小库不可用时各机器的 MCP 都不可用 |

```yaml
# 共享 MCP 小库：每台服务器的配置（业务数据源保持原样）
yulinlin:
  mcp:
    application-id: ops          # 所有服务器相同，共享令牌、开关和任务记录
    instance-id: order-01        # 每台不同
    store:
      group: mcp                 # MCP 数据写到名为 mcp 的数据源
# 再声明一个名为 mcp 的数据源，所有服务器指向同一个 MySQL / PostgreSQL 库，见数据源文档
```

共享令牌时，用权限码限定机器，例如只给某个账号 `mcp:host:order-01:exec`，它的令牌就只能在 order-01 上执行命令。数据源的声明方式见[多数据源与默认组](../datasources/routing.md)。

## 后台命令

```json
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"command_execute","arguments":{"command":"date; uptime","cwd":"/tmp","timeoutSeconds":30,"requestId":"inspect-001"}}}
```

- 默认执行器只支持 Linux，通过配置的 shell `-c` 执行，多行脚本、管道、`&&` 都可以用。工作目录必须是已存在的绝对路径，stdin 关闭，没有 PTY：交互式命令（`top`、`vim`、要求输入密码的 `sudo`）用不了，请用非交互写法，例如 `top -b -n 1`、`sudo -n`。
- 调用会立即返回任务，从 `data.id` 获取任务 ID，再用 `task_get` / `task_output` 跟进。HTTP 断开不会取消任务。不需要加 `&` 或 `nohup`；长期运行的服务应交给 systemd。
- 任务记录保存在 `TaskStore`（引入 `mcp-store-orm` 时为 `yulinlin_mcp_task` 表），先落库再启动进程。没有 `TaskStore` 时只保存在内存里（最多 `max-memory-tasks` 条），**应用重启后丢失**，工具说明里会写明这一点。
- `requestId` 需要 `IdempotencyStore`（`mcp-store-orm` 提供），在同一令牌内唯一：相同编号且参数相同会返回已有任务，参数不同返回 `CONFLICT`，多个实例并发提交也只会执行一次。没有 `IdempotencyStore` 时传 `requestId` 返回 `INVALID_ARGUMENT`。
- 超过 `max-concurrent` 时返回 `RATE_LIMITED`（带 `retryAfterMs`），这次的 `requestId` 会释放，可以用同一个编号重试。
- 状态：`queued`、`running`、`cancelling`、`succeeded`、`failed`、`cancelled`、`timed_out`、`unknown`。应用重启后，本实例原来活跃的任务会被标为 `unknown`，不会重跑，也不会按旧 PID 杀进程。
- 输出保存在 `output-directory/application-id/instance-id/output/<任务ID>.log`。超过上限后会继续读取并丢弃，同时标记 `truncated`。`offset` 是字节偏移，要无损拼接请使用 `base64`。超过 `retention` 的已结束任务及其输出会被定期清理。

| 工具 | `structuredContent.data` |
| --- | --- |
| `command_execute` / `task_get` / `task_cancel` | 任务对象：id、状态、时间、PID、退出码、实例、输出是否截断 |
| `task_list` | 有权访问的任务数组 |
| `task_output` | `text`、`base64`、`nextOffset`、`hasMore`、`truncated` |
| `process_list` | `items` 进程数组，以及 `page`、`totalPages`、`total`、`sampledAt`、`truncated` |
| `process_stop` | `pid`、`state`（requested / exited）、`force` |
| `server_info` | CPU、内存、磁盘数组、网卡数组。只反映当前 JVM 所在的服务器或容器，没有实时带宽 |

## 进程

- `process_stop` 必须原样传入 `process_list` 返回的 `stopIdentity` 作为 `identity`，并且 `confirm: true`。这样可以防止 PID 被复用后误杀其他进程。PID 1、当前进程及其祖先进程受保护。
- 取消任务会尝试终止可见的子进程；脱离进程树的服务需要单独处理。systemd / Docker 管理的服务会被自动拉起，应使用 `systemctl` / `docker` 命令停止。

## 审计

每次调用都会写入审计（默认 `LogAuditSink` 写到 logger `yulinlin.mcp.audit`），运维工具额外记录：

| 工具 | 记录的字段 |
| --- | --- |
| 全部运维工具 | `instance`（`instance-id`，区分是哪台机器） |
| `command_execute` | `command`（命令原文，最多 512 字符）、`cwd`、`timeoutSeconds`、`requestId` |
| `task_get` / `task_output` / `task_cancel` | `taskId` |
| `process_stop` | `pid`、`force` |

`command_execute` 是写工具，审计开始记录写入失败时命令不会执行。命令里不要写明文密码，改用环境变量、配置文件或凭证管理工具。确实不能让命令原文进入审计时，配置 `command.audit-command: false`，审计里只记录命令长度（`commandLength`）。

## 管理接口

`mcp-tools-ops` 不注册 REST 管理接口（旧版 `mcp-ops` 的 `/api/mcp/tasks` 已移除）。管理员查看、取消所有任务时，用带 `mcp:*:manage` 的令牌调用 `task_*` 工具；需要页面时，业务可以直接调用 `CommandTasks` Bean（`list`、`get`、`output`、`cancel`）自己暴露接口，并自行做登录和权限校验。

## 安全建议

- **用专门的系统账号运行应用**，不要用 root。需要提权的操作在 sudoers 里按命令白名单放开，并加 `NOPASSWD`，AI 用 `sudo -n` 调用。
- **令牌单独签发、范围最小**：运维令牌和业务令牌分开；只需要看日志、看状态时，不要给 `command_execute` 和 `host:*:exec`，只给 `server_info`、`process_list`、`task_*` 和对应的 `host:<实例>:read|process-read`。
- **按机器授权**：账号权限码写具体实例（`mcp:host:order-01:exec`），不要随手给 `mcp:host:*:exec`。
- **加 IP 白名单**（`allowedIps`），并设置过期时间，定期轮换。
- **只在需要的机器上打开开关**：引入了 `mcp-tools-ops` 但没打开 `command.enabled` 的机器不会注册命令工具。
- 让 AI 执行变更前先说明要做什么并等你确认；工具说明里已经要求变更类命令带 `requestId` 防止重复执行。

## 常见问题

**AI 说找不到 `command_execute`**：检查是否引入了 `mcp-tools-ops`、是否打开 `tools.ops.command.enabled`，令牌 scope 和账号权限是否包含 `tool:command_execute:invoke`。

**调用返回权限不足（`PERMISSION_DENIED` 或 HTTP 403）**：除了工具权限，还需要 `host:<实例>:exec` 等实例权限，令牌 scope 和账号权限码都要有，见[权限](#权限)。

**`task_get` 说任务不存在**：没有共享 `TaskStore` 时任务只能在执行它的机器上查看；没有 `TaskStore` 时重启后任务会丢失。也确认任务是当前令牌创建的，查看其他令牌的任务需要 `mcp:manage`。

**命令一直卡住**：多半是在等交互输入（如 `sudo` 要密码、`apt` 等确认）。改用非交互参数（`sudo -n`、`apt-get -y`），并设置 `timeoutSeconds`。
