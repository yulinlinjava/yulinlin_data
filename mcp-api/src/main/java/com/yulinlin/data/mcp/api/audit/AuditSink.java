package com.yulinlin.data.mcp.api.audit;

import com.yulinlin.data.mcp.api.McpSpi;

/**
 * 审计写入。默认实现写日志（logger {@code yulinlin.mcp.audit}，一行一个 JSON），可替换为写库、写消息队列等。
 * <ul>
 *   <li>写工具：执行前 {@link #begin} 同步调用，抛异常则拒绝执行；结束后调用 {@link #finish}（begun=true）。</li>
 *   <li>只读工具：只在结束后调用一次 {@link #finish}（begun=false）。</li>
 * </ul>
 */
@McpSpi
public interface AuditSink {
    /** 记录 STARTED；抛异常表示无法记录，工具不会执行。 */
    void begin(AuditRecord started);

    /** 提交最终状态，不得长时间阻塞（耗时的写入应自行异步）。异常只记日志，不影响工具结果。begun 表示之前是否已 begin。 */
    void finish(AuditRecord finished, boolean begun);
}
