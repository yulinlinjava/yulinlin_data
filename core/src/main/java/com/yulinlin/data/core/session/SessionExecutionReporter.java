package com.yulinlin.data.core.session;

import com.yulinlin.data.core.parse.ParseResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletionException;

/**
 * {@link AbstractSession} 的执行结果上报：先交给 Session 自己的日志格式，再通知执行监听器。
 * 观察方的异常只记录，不影响数据源执行结果。
 */
final class SessionExecutionReporter {

    /** 沿用 AbstractSession 的日志名，已有的日志级别配置保持有效。 */
    private static final Logger EXECUTION_LOG = LoggerFactory.getLogger(AbstractSession.class);

    private final AbstractSession owner;

    private volatile List<SessionExecutionListener> listeners = List.of();

    SessionExecutionReporter(AbstractSession owner) {
        this.owner = owner;
    }

    /** 工厂初始化时传入可选监听器；空列表表示不启用监听。 */
    void setListeners(List<? extends SessionExecutionListener> listeners) {
        this.listeners = listeners == null ? List.of() : List.copyOf(listeners);
    }

    void batch(List<ParseResult> results, long started, int affected, Throwable error) {
        completed(results, started, error == null ? affected : null, error, true);
    }

    void completed(List<ParseResult> results, long started, Integer affected, Throwable error, boolean batch) {
        SessionExecution execution = new SessionExecution(owner, results,
                System.nanoTime() - started, affected, error, batch);
        try {
            owner.printExecution(execution);
        } catch (RuntimeException failure) {
            reportObserverFailure("日志打印", failure);
        }
        for (SessionExecutionListener listener : listeners) {
            try {
                listener.afterExecution(execution);
            } catch (RuntimeException failure) {
                reportObserverFailure("执行监听器 " + listener.getClass().getName(), failure);
            }
        }
    }

    static Throwable unwrapCompletion(Throwable error) {
        if (error instanceof CompletionException completion && completion.getCause() != null) {
            return completion.getCause();
        }
        return error;
    }

    private static void reportObserverFailure(String observer, RuntimeException failure) {
        try {
            EXECUTION_LOG.warn("{}失败，已与数据源执行隔离", observer, failure);
        } catch (RuntimeException ignored) {
            // 日志后端异常也不能覆盖原始执行结果。
        }
    }
}
