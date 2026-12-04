package com.yulinlin.data.lang.context;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class ThreadContextsTest {

    @Test void valueScopeRestoresPreviousAndClearsWhenDone() {
        ThreadValue<String> value = ThreadContexts.value("test.value");
        assertFalse(value.active());
        try (var outer = value.open("a")) {
            try (var inner = value.open("b")) {
                assertEquals("b", value.get());
            }
            assertEquals("a", value.get());
            try (var cleared = value.open(null)) {
                assertNull(value.get());
                assertFalse(value.active());
            }
            assertEquals("a", value.get());
        }
        assertFalse(value.active());
    }

    @Test void flagScopeKeepsOuterSetting() {
        ThreadFlag flag = ThreadContexts.flag("test.flag");
        try (var outer = flag.open()) {
            try (var inner = flag.open()) { assertTrue(flag.isSet()); }
            assertTrue(flag.isSet());
        }
        assertFalse(flag.isSet());
        assertFalse(flag.active());
    }

    @Test void counterRemovesAtZero() {
        ThreadCounter counter = ThreadContexts.counter("test.counter");
        assertEquals(1, counter.increment());
        assertEquals(2, counter.increment());
        assertEquals(1, counter.decrement());
        assertEquals(0, counter.decrement());
        assertFalse(counter.active());
        assertEquals(0, counter.decrement());
        try (var scope = counter.enter()) { assertEquals(1, counter.get()); }
        assertFalse(counter.active());
    }

    @Test void keyedCountersRemoveEachKeyAndThenTheMap() {
        ThreadCounters<Class<?>> counters = ThreadContexts.counters("test.counters");
        counters.increment(String.class);
        counters.increment(Integer.class);
        counters.increment(String.class);
        assertEquals(2, counters.get(String.class));
        counters.decrement(String.class);
        counters.decrement(String.class);
        assertEquals(0, counters.get(String.class));
        assertTrue(counters.active());
        counters.decrement(Integer.class);
        assertFalse(counters.active());
    }

    @Test void stackIsLifoAndRemovedWhenEmpty() {
        ThreadStack<String> stack = ThreadContexts.stack("test.stack");
        assertNull(stack.peek());
        stack.push("a");
        stack.push("b");
        assertEquals("b", stack.peek());
        assertEquals("a", stack.bottom());
        assertEquals(2, stack.size());
        assertEquals("b", stack.pop());
        assertEquals("a", stack.pop());
        assertTrue(stack.isEmpty());
        assertFalse(stack.active());
        assertThrows(NoSuchElementException.class, stack::pop);
    }

    @Test void activeListsOnlyContextsHoldingValuesOnThisThread() throws Exception {
        ThreadValue<String> value = ThreadContexts.value("test.active");
        try (var scope = value.open("x")) {
            assertTrue(ThreadContexts.active().contains("test.active"));
            Thread other = new Thread(() -> assertFalse(ThreadContexts.active().contains("test.active")));
            other.start();
            other.join();
        }
        assertFalse(ThreadContexts.active().contains("test.active"));
        assertEquals(List.of(), ThreadContexts.active().stream().filter(n -> n.startsWith("test.")).toList());
    }
}
