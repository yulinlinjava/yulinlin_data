package com.yulinlin.data.cache.benchmark;

import org.openjdk.jmh.annotations.AuxCounters;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;

/**
 * 每次操作的平均耗时（读写混合）。未命中时自旋 missPenaltyMicros 模拟数据库查询；
 * missPenaltyMicros=0 时只剩缓存本身的开销。hits / misses 计数器给出这一轮的命中情况。
 *
 * <pre>
 * java -cp ... org.openjdk.jmh.Main RowCacheBenchmark
 * java -cp ... -Dredis.host=127.0.0.1 org.openjdk.jmh.Main RowCacheBenchmark -p provider=redis
 * </pre>
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 3, time = 2)
@Fork(1)
public class RowCacheBenchmark {

    @Param({"caffeine"})
    public String provider;

    @Param({"LEGACY", "ROWS"})
    public Workload.Impl impl;

    @Param({"ID_ONLY", "ID_AND_USERNAME"})
    public Workload.Mix mix;

    @Param({"1", "5", "20"})
    public int writePercent;

    @Param({"200"})
    public int missPenaltyMicros;

    private Workload workload;

    @State(Scope.Thread)
    @AuxCounters(AuxCounters.Type.EVENTS)
    public static class Counters {
        public long hits;
        public long misses;

        @Setup(Level.Iteration)
        public void reset() {
            hits = 0;
            misses = 0;
        }
    }

    @Setup(Level.Trial)
    public void setUp() {
        workload = new Workload(provider, impl, mix, writePercent, 10_000,
                TimeUnit.MICROSECONDS.toNanos(missPenaltyMicros), 42);
    }

    @TearDown(Level.Trial)
    public void tearDown() throws Exception {
        workload.close();
    }

    @Benchmark
    public int mixed(Counters counters) {
        int op = workload.step();
        if (op == Workload.OP_HIT) counters.hits++;
        else if (op == Workload.OP_MISS) counters.misses++;
        return op;
    }
}
