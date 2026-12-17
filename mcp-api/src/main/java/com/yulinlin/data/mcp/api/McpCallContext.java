package com.yulinlin.data.mcp.api;

import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * 一次工具调用的上下文。{@code @McpTool} 方法可以直接声明本类型参数，或在调用链中用 {@link #current()} 读取；
 * 用 {@link #attribute} 读取凭证上的业务属性做数据范围限制。只在工具调用的线程内可见，不会被子线程继承。
 */
public final class McpCallContext {
    private static final ScopedValue<McpCallContext> CURRENT = ScopedValue.newInstance();

    private final String applicationId;
    private final String instanceId;
    private final String requestId;
    private final Subject subject;
    private final String tool;
    private final boolean readOnly;

    public McpCallContext(String applicationId, String instanceId, String requestId, Subject subject, String tool, boolean readOnly) {
        this.applicationId = applicationId;
        this.instanceId = instanceId;
        this.requestId = requestId;
        this.subject = Objects.requireNonNull(subject, "subject");
        this.tool = tool;
        this.readOnly = readOnly;
    }

    public String applicationId() { return applicationId; }
    public String instanceId() { return instanceId; }
    public String requestId() { return requestId; }
    public Subject subject() { return subject; }
    public Account account() { return subject.account(); }
    public String credentialId() { return subject.credential().id(); }
    public String accountId() { return subject.account().id(); }
    public Map<String, String> attributes() { return subject.credential().attributes(); }
    public String attribute(String key) { return subject.credential().attributes().get(key); }
    /** 当前工具名；不在工具调用中（例如 resources/read）时为 null。 */
    public String tool() { return tool; }
    public boolean readOnly() { return readOnly; }

    /** 当前线程正在执行的调用；不在调用中时为 null。 */
    public static McpCallContext current() { return CURRENT.isBound() ? CURRENT.get() : null; }

    /** 在给定上下文中执行；结束后自动解除绑定，即使抛出异常。 */
    public static <T> T callWith(McpCallContext context, Callable<T> action) throws Exception {
        Objects.requireNonNull(context, "context");
        return ScopedValue.where(CURRENT, context).call(action::call);
    }
}
