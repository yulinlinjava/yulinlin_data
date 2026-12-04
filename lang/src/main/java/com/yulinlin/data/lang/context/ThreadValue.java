package com.yulinlin.data.lang.context;

/** 单值线程上下文；设置 null 等同于清除。 */
public final class ThreadValue<T> extends ThreadContext {

    private final ThreadLocal<T> local = new ThreadLocal<>();

    ThreadValue(String name) {
        super(name);
    }

    public T get() {
        return local.get();
    }

    public void set(T value) {
        if (value == null) local.remove();
        else local.set(value);
    }

    @Override
    public boolean active() {
        return local.get() != null;
    }

    @Override
    public void clear() {
        local.remove();
    }

    /** 在作用域内使用 value（可为 null 表示清除），关闭时恢复进入前的值。 */
    public Scope open(T value) {
        T previous = local.get();
        set(value);
        return () -> set(previous);
    }
}
