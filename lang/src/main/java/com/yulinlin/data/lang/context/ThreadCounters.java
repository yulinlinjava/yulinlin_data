package com.yulinlin.data.lang.context;

import java.util.HashMap;
import java.util.Map;

/** 按键分别计数的重入深度；某个键归零时移除该键，全部归零时 remove。 */
public final class ThreadCounters<K> extends ThreadContext {

    private final ThreadLocal<Map<K, Integer>> local = new ThreadLocal<>();

    ThreadCounters(String name) {
        super(name);
    }

    public int get(K key) {
        Map<K, Integer> map = local.get();
        Integer value = map == null ? null : map.get(key);
        return value == null ? 0 : value;
    }

    public int increment(K key) {
        Map<K, Integer> map = local.get();
        if (map == null) local.set(map = new HashMap<>());
        return map.merge(key, 1, Integer::sum);
    }

    public int decrement(K key) {
        Map<K, Integer> map = local.get();
        if (map == null) return 0;
        Integer value = map.get(key);
        int next = value == null ? 0 : value - 1;
        if (next <= 0) map.remove(key);
        else map.put(key, next);
        if (map.isEmpty()) local.remove();
        return Math.max(next, 0);
    }

    @Override
    public boolean active() {
        return local.get() != null;
    }

    @Override
    public void clear() {
        local.remove();
    }
}
