package com.yulinlin.data.lang.context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 框架线程上下文的统一入口和登记处。
 * <p>
 * 新增线程状态时通过这里创建，而不是直接 new ThreadLocal：创建的上下文会被弱引用登记，
 * {@link #active()} 可以列出当前线程仍持有值的上下文，用于测试断言或在请求结束、
 * 线程池任务结束时检查是否有遗漏的清理。这里不提供“一键清空全部”，
 * 因为事务、身份等上下文必须由各自的作用域按顺序收尾。
 */
public final class ThreadContexts {

    private static final Set<ThreadContext> REGISTRY = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));

    private ThreadContexts() {
    }

    public static <T> ThreadValue<T> value(String name) {
        return register(new ThreadValue<>(name));
    }

    public static ThreadFlag flag(String name) {
        return register(new ThreadFlag(name));
    }

    public static ThreadCounter counter(String name) {
        return register(new ThreadCounter(name));
    }

    public static <K> ThreadCounters<K> counters(String name) {
        return register(new ThreadCounters<>(name));
    }

    public static <T> ThreadStack<T> stack(String name) {
        return register(new ThreadStack<>(name));
    }

    /** 当前线程仍持有值的上下文名称。 */
    public static List<String> active() {
        List<ThreadContext> snapshot;
        synchronized (REGISTRY) {
            snapshot = new ArrayList<>(REGISTRY);
        }
        List<String> names = new ArrayList<>();
        for (ThreadContext context : snapshot) {
            if (context.active()) names.add(context.name());
        }
        Collections.sort(names);
        return names;
    }

    private static <C extends ThreadContext> C register(C context) {
        REGISTRY.add(context);
        return context;
    }
}
