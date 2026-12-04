package com.yulinlin.data.lang.context;

/** 重入深度计数；归零时 remove。 */
public final class ThreadCounter extends ThreadContext {

    private final ThreadLocal<Integer> local = new ThreadLocal<>();

    ThreadCounter(String name) {
        super(name);
    }

    public int get() {
        Integer value = local.get();
        return value == null ? 0 : value;
    }

    /** 加一并返回新值。 */
    public int increment() {
        int value = get() + 1;
        local.set(value);
        return value;
    }

    /** 减一并返回新值；已为 0 时保持为 0。 */
    public int decrement() {
        int value = get();
        if (value <= 1) {
            local.remove();
            return 0;
        }
        local.set(value - 1);
        return value - 1;
    }

    @Override
    public boolean active() {
        return local.get() != null;
    }

    @Override
    public void clear() {
        local.remove();
    }

    /** 进入一层，关闭时退出一层。 */
    public Scope enter() {
        increment();
        return this::decrement;
    }
}
