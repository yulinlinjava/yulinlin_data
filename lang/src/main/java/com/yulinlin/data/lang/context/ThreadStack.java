package com.yulinlin.data.lang.context;

import java.util.LinkedList;
import java.util.NoSuchElementException;

/** 后进先出的作用域栈；弹空时 remove。允许压入 null。 */
public final class ThreadStack<T> extends ThreadContext {

    private final ThreadLocal<LinkedList<T>> local = new ThreadLocal<>();

    ThreadStack(String name) {
        super(name);
    }

    public void push(T value) {
        LinkedList<T> stack = local.get();
        if (stack == null) local.set(stack = new LinkedList<>());
        stack.addFirst(value);
    }

    /** 弹出栈顶；栈为空时抛出 {@link NoSuchElementException}。 */
    public T pop() {
        LinkedList<T> stack = local.get();
        if (stack == null) throw new NoSuchElementException(name() + " 为空，push/pop 未配对");
        T value = stack.removeFirst();
        if (stack.isEmpty()) local.remove();
        return value;
    }

    /** 栈顶元素；栈为空时返回 null。 */
    public T peek() {
        LinkedList<T> stack = local.get();
        return stack == null ? null : stack.peekFirst();
    }

    /** 栈底（最先压入）的元素；栈为空时返回 null。 */
    public T bottom() {
        LinkedList<T> stack = local.get();
        return stack == null ? null : stack.peekLast();
    }

    public boolean isEmpty() {
        return local.get() == null;
    }

    public int size() {
        LinkedList<T> stack = local.get();
        return stack == null ? 0 : stack.size();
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
