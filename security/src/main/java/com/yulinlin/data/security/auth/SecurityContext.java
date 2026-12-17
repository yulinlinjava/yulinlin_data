package com.yulinlin.data.security.auth;

import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadFlag;
import com.yulinlin.data.lang.context.ThreadValue;

import java.util.Objects;

/** 当前线程身份；不跨线程继承。非 HTTP 调用方必须在 finally 中 clear。 */
public final class SecurityContext {
    private static final ThreadValue<LoginSession> CURRENT = ThreadContexts.value("SecurityContext.current");
    private static final ThreadFlag RESOLVING = ThreadContexts.flag("SecurityContext.resolving");
    private static final ThreadValue<LoginSession> TRUSTED_SCOPE = ThreadContexts.value("SecurityContext.trustedScope");

    private SecurityContext() { }

    /** 仅供可信服务端认证代码设置，不能用客户端提交的用户对象构造身份。 */
    public static void set(LoginSession session) {
        clear();
        Objects.requireNonNull(session, "session");
        if (session.expired()) throw new LoginException("登录已失效，请重新登录");
        CURRENT.set(session);
    }

    public static LoginSession getSession() {
        LoginSession trusted = TRUSTED_SCOPE.get();
        if (trusted != null) return trusted.expired() ? null : trusted;
        LoginSession session = CURRENT.get();
        SecurityContextResolver resolver = SecurityUtil.contextResolver();
        if (resolver != null) {
            if (RESOLVING.isSet()) {
                throw new IllegalStateException("用户加载/身份桥接中不能再次读取 SecurityContext，请使用传入的用户 ID");
            }
            // 校验失败或外部存储异常时，旧身份必须立即失效。
            CURRENT.clear();
            RESOLVING.set();
            try {
                session = resolver.resolveContext(session);
            } catch (LoginException error) {
                // 外部凭证仍可能出现在请求中；再次读取时认证拒绝应保持匿名，不能恢复旧快照。
                // 是否允许匿名由入口权限策略决定，requireUser 仍会拒绝匿名访问。
                CURRENT.clear();
                return null;
            } catch (RuntimeException | Error error) {
                CURRENT.clear();
                throw error;
            } finally {
                RESOLVING.clear();
            }
            if (session != null && !session.expired() && resolver.cacheContext()) CURRENT.set(session);
            else CURRENT.clear();
        }
        if (session != null && session.expired()) {
            clear();
            return null;
        }
        return session;
    }

    public static IUserDetails getUser() {
        LoginSession session = getSession();
        return session == null ? null : session.user();
    }

    public static IUserDetails requireUser() {
        IUserDetails user = getUser();
        if (user == null) throw new LoginException("请先登录或重新登录");
        return user;
    }

    public static String getToken() {
        LoginSession session = getSession();
        return session == null ? null : session.token();
    }

    public static String getUserId() {
        IUserDetails user = getUser();
        return user == null ? null : user.getUserId();
    }

    public static String getAuthType() {
        LoginSession session = getSession();
        return session == null ? null : session.authType();
    }

    public static boolean isLogin() { return getUser() != null; }
    /** 只清理本线程快照，不注销外部会话；再次读取可由外部可信身份重新恢复。 */
    public static void clear() { CURRENT.clear(); }

    /**
     * Trusted server-side delegation only: the caller must authenticate and authorize the user first.
     * Does not create a login/device session or inherit identity across threads. Nested scopes restore
     * the previous identity even when business code throws; external context resolvers are bypassed
     * only for the duration of this call.
     */
    public static <T> T callAs(LoginSession session, java.util.concurrent.Callable<T> action) throws Exception {
        Objects.requireNonNull(session, "session");
        if (session.expired()) throw new LoginException("登录已失效");
        LoginSession previous = TRUSTED_SCOPE.get(), snapshot = CURRENT.get();
        TRUSTED_SCOPE.set(session);
        try { return action.call(); }
        finally {
            TRUSTED_SCOPE.set(previous);
            CURRENT.set(snapshot);
        }
    }
}
