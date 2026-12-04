package com.yulinlin.data.lang.context;

/**
 * 线程上下文的统一基类。所有框架内部的线程状态都通过 {@link ThreadContexts} 创建并登记，
 * 便于集中查看当前线程还持有哪些上下文（{@link ThreadContexts#active()}），排查线程池复用时的残留。
 * <p>
 * 约定：值为空（null、计数为 0、栈为空）时一律 remove 底层 ThreadLocal，不在线程上留下空对象；
 * 不跨线程继承，异步任务需要的状态由调用方显式传递。
 */
public abstract class ThreadContext {

    private final String name;

    protected ThreadContext(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("线程上下文必须有名称");
        this.name = name;
    }

    public final String name() {
        return name;
    }

    /** 当前线程是否持有本上下文的值。 */
    public abstract boolean active();

    /** 清除当前线程上的值。仅用于确定无人再使用时的兜底清理，正常路径应按作用域成对恢复。 */
    public abstract void clear();

    @Override
    public String toString() {
        return name;
    }

    /** 作用域：关闭时恢复进入前的值，不抛受检异常，可用于 try-with-resources。 */
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
