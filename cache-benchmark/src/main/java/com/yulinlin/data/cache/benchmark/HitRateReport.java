package com.yulinlin.data.cache.benchmark;

import java.util.List;

/**
 * 固定随机种子下的命中率对比：先预热，再统计。比 JMH 计数器更稳定，适合直接对比两种实现。
 * 参数：provider（caffeine 或 redis，默认 caffeine）、统计的操作数（默认 200000）。
 */
public final class HitRateReport {

    public static void main(String[] args) throws Exception {
        String provider = args.length > 0 ? args[0] : "caffeine";
        int operations = args.length > 1 ? Integer.parseInt(args[1]) : 200_000;
        System.out.printf("provider=%s users=10000 zipf=1.0 operations=%d%n", provider, operations);
        System.out.printf("%-16s %6s %10s %10s %10s%n", "mix", "write%", "legacy", "rows", "db loads -");
        for (Workload.Mix mix : Workload.Mix.values()) {
            for (int writePercent : List.of(1, 5, 20)) {
                double[] rate = new double[2];
                long[] loads = new long[2];
                for (Workload.Impl impl : Workload.Impl.values()) {
                    try (Workload workload = new Workload(provider, impl, mix, writePercent, 10_000, 0L, 42)) {
                        for (int i = 0; i < operations / 4; i++) workload.step();
                        workload.resetCounters();
                        for (int i = 0; i < operations; i++) workload.step();
                        rate[impl.ordinal()] = workload.hitRate();
                        loads[impl.ordinal()] = workload.misses;
                    }
                }
                System.out.printf("%-16s %5d%% %9.1f%% %9.1f%% %9.0f%%%n", mix, writePercent,
                        rate[0] * 100, rate[1] * 100, 100.0 * (loads[0] - loads[1]) / Math.max(1, loads[0]));
            }
        }
    }
}
