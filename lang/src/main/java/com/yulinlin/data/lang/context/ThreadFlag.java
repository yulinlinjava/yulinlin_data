package com.yulinlin.data.lang.context;

/** 布尔标记：只有“已设置”和“未设置”两种状态，未设置时不占用 ThreadLocal。 */
public final class ThreadFlag extends ThreadContext {

    private final ThreadLocal<Boolean> local = new ThreadLocal<>();

    ThreadFlag(String name) {
        super(name);
    }

    public boolean isSet() {
        return Boolean.TRUE.equals(local.get());
    }

    public void set() {
        local.set(Boolean.TRUE);
    }

    @Override
    public boolean active() {
        return local.get() != null;
    }

    @Override
    public void clear() {
        local.remove();
    }

    /** 在作用域内设置标记，关闭时恢复进入前的状态。 */
    public Scope open() {
        boolean previous = isSet();
        set();
        return () -> { if (!previous) local.remove(); };
    }
}
