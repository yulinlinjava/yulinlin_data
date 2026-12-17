package com.yulinlin.data.mcp.auth;

import com.yulinlin.data.mcp.api.cluster.InvalidationBus;
import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.security.*;
import com.yulinlin.data.mcp.api.store.SettingStore;
import com.yulinlin.data.mcp.api.transport.McpRequest;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 请求级认证：全局开关 → 认证器链 → 加载账号快照 → 校验 {@code mcp:*:use}。
 * 开关与账号快照按 cacheMillis 缓存（0 表示不缓存），本实例修改立即生效，其他实例经失效广播或过期生效。
 */
public class McpAuthentication implements SubjectResolver, AutoCloseable {
    private record Cached<T>(T value, long expiresAt) { }

    private final List<McpAuthenticator> authenticators;
    private final AccountResolver accounts;
    private final McpAuthorizer authorizer;
    private final SettingStore settings;
    private final InvalidationBus bus;
    private final long cacheMillis;
    private final Clock clock;
    private final Map<String, Cached<Optional<Account>>> accountCache = new ConcurrentHashMap<>();
    private final List<AutoCloseable> subscriptions = new ArrayList<>();
    private volatile Cached<Boolean> enabled;

    public McpAuthentication(List<McpAuthenticator> authenticators, AccountResolver accounts, McpAuthorizer authorizer,
                             SettingStore settings, InvalidationBus bus, long cacheMillis, Clock clock) {
        this.authenticators = List.copyOf(authenticators);
        this.accounts = Objects.requireNonNull(accounts);
        this.authorizer = Objects.requireNonNull(authorizer);
        this.settings = Objects.requireNonNull(settings);
        this.bus = Objects.requireNonNull(bus);
        this.cacheMillis = Math.max(0, cacheMillis);
        this.clock = clock == null ? Clock.systemUTC() : clock;
        var types = new HashSet<String>();
        for (var a : this.authenticators)
            if (!types.add(a.type())) throw new IllegalArgumentException("重复的 MCP 认证器类型: " + a.type());
        subscriptions.add(bus.subscribe(InvalidationBus.SETTING, key -> enabled = null));
        subscriptions.add(bus.subscribe(InvalidationBus.ACCOUNT, this::invalidateAccount));
    }

    /** 全局开关；从未设置时为关闭（需管理员显式开启）。 */
    public boolean enabled() {
        var cached = enabled;
        long now = clock.millis();
        if (cached != null && cached.expiresAt() > now) return cached.value();
        boolean value = "true".equals(settings.get(SettingStore.ENABLED));
        if (cacheMillis > 0) enabled = new Cached<>(value, now + cacheMillis);
        return value;
    }

    public void enable(boolean value) {
        settings.put(SettingStore.ENABLED, String.valueOf(value));
        enabled = null;
        bus.publish(InvalidationBus.SETTING, SettingStore.ENABLED);
    }

    @Override
    public Subject authenticate(McpRequest request) {
        if (!enabled()) throw McpException.forbidden("MCP 已暂停");
        for (var authenticator : authenticators) {
            var credential = authenticator.authenticate(request);
            if (credential == null) continue;
            if (!authenticator.type().equals(credential.type()))
                throw new IllegalStateException("认证器返回的 type 与 type() 不一致: " + authenticator.type());
            return new Subject(credential, requireAccount(credential.accountId()));
        }
        throw McpException.unauthorized();
    }

    /** 后台任务、延迟执行前重新确认凭证和账号（不使用缓存）。 */
    public Subject refresh(Credential credential) {
        if (!enabled()) throw McpException.unauthorized();
        var authenticator = authenticators.stream().filter(a -> a.type().equals(credential.type())).findFirst()
                .orElseThrow(McpException::unauthorized);
        var current = authenticator.refresh(credential);
        if (current == null) throw McpException.unauthorized();
        invalidateAccount(current.accountId());
        return new Subject(current, requireAccount(current.accountId()));
    }

    /** 账号权限变化后调用，例如角色调整；其他实例经 {@link InvalidationBus#ACCOUNT} 广播。 */
    public void invalidateAccount(String accountId) {
        if (accountId != null) accountCache.remove(accountId);
    }

    private Account requireAccount(String accountId) {
        var account = account(accountId);
        if (account == null || !authorizer.check(account, Permission.MCP_USE)) throw McpException.unauthorized();
        return account;
    }

    private Account account(String accountId) {
        if (cacheMillis == 0) return accounts.load(accountId);
        long now = clock.millis();
        var cached = accountCache.get(accountId);
        if (cached != null && cached.expiresAt() > now) return cached.value().orElse(null);
        var account = accounts.load(accountId);
        if (accountCache.size() > 10_000) accountCache.clear();
        accountCache.put(accountId, new Cached<>(Optional.ofNullable(account), now + cacheMillis));
        return account;
    }

    @Override
    public void close() {
        for (var subscription : subscriptions) {
            try { subscription.close(); } catch (Exception ignored) { }
        }
    }
}
