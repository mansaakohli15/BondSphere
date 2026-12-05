package com.bondsphere.app;

import com.bondsphere.batch.BatchBondTask;
import com.bondsphere.batch.BatchPricingEngine;
import com.bondsphere.batch.BatchValuationSummary;
import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldPricer;
import com.bondsphere.pricing.YieldSolver;
import com.bondsphere.schedule.CashFlowGenerator;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/**
 * Quantitative throughput and latency benchmark suite for deterministic pricing and yield solving.
 * Reports measured environment metadata and p50/p95/p99 latencies without fabricated targets.
 */
public final class BenchmarkRunner {

    public record EnvironmentInfo(
            String javaVersion,
            String jvmName,
            String osName,
            String osArch,
            int availableProcessors,
            long maxHeapMb) {

        public static EnvironmentInfo current() {
            Runtime rt = Runtime.getRuntime();
            return new EnvironmentInfo(
                    System.getProperty("java.version"),
                    System.getProperty("java.vm.name"),
                    System.getProperty("os.name"),
                    System.getProperty("os.arch"),
                    rt.availableProcessors(),
                    rt.maxMemory() / (1024L * 1024L));
        }
    }

    public record BenchmarkResult(
            EnvironmentInfo environment,
            int sampleSize,
            int parallelThreads,
            double singleThreadThroughput,
            double parallelThroughput,
            double speedup,
            double priceP50Us,
            double priceP95Us,
            double priceP99Us,
            double solveThroughput,
            double solveP50Us,
            double solveP95Us,
            double solveP99Us) {
    }

    private BenchmarkRunner() {
    }

    public static BenchmarkResult run(int bondCount) {
        int count = Math.max(50, bondCount);
        BusinessCalendar calendar = SampleDataLoader.loadSyntheticCalendar();
        List<BatchBondTask> warmup = SampleDataLoader.syntheticPortfolio(Math.min(200, count));
        List<BatchBondTask> portfolio = SampleDataLoader.syntheticPortfolio(count);

        // Warmup JIT
        BatchPricingEngine.execute(warmup, calendar, 1, false, null);
        int threads = BatchPricingEngine.defaultThreadCount();
        BatchPricingEngine.execute(warmup, calendar, threads, false, null);

        // 1. Single-threaded batch
        BatchValuationSummary single = BatchPricingEngine.execute(portfolio, calendar, 1, false, null);

        // 2. Bounded parallel batch
        BatchValuationSummary parallel =
                BatchPricingEngine.execute(portfolio, calendar, threads, false, null);

        // 3. Per-bond pricing latency distribution (pre-built positions)
        List<SettlementPosition> positions = portfolio.stream()
                .map(t -> SettlementCalculator.position(
                        CashFlowGenerator.generate(t.terms(), calendar), t.settlementDate()))
                .toList();

        long[] priceLatencies = new long[count];
        for (int i = 0; i < count; i++) {
            BatchBondTask task = portfolio.get(i);
            SettlementPosition pos = positions.get(i);
            long t0 = System.nanoTime();
            YieldPricer.price(pos, task.yieldInput(), task.notional());
            priceLatencies[i] = System.nanoTime() - t0;
        }

        // 4. Yield solver latency distribution on bounded sample (up to 400 bonds)
        int solveCount = Math.min(400, count);
        long[] solveLatencies = new long[solveCount];
        long solveStart = System.nanoTime();
        for (int i = 0; i < solveCount; i++) {
            BatchBondTask task = portfolio.get(i);
            SettlementPosition pos = positions.get(i);
            BondValuation v = YieldPricer.price(pos, task.yieldInput());
            BigDecimal clean = v.pricePer100().cleanPer100();
            long t0 = System.nanoTime();
            YieldSolver.solve(pos, clean, task.yieldInput().compounding(),
                    task.yieldInput().convention());
            solveLatencies[i] = System.nanoTime() - t0;
        }
        long solveTotal = Math.max(1L, System.nanoTime() - solveStart);

        Arrays.sort(priceLatencies);
        Arrays.sort(solveLatencies);

        double speedup = parallel.throughputBondsPerSec() / single.throughputBondsPerSec();
        return new BenchmarkResult(
                EnvironmentInfo.current(),
                count,
                threads,
                single.throughputBondsPerSec(),
                parallel.throughputBondsPerSec(),
                speedup,
                percentileUs(priceLatencies, 0.50),
                percentileUs(priceLatencies, 0.95),
                percentileUs(priceLatencies, 0.99),
                (solveCount * 1_000_000_000.0) / solveTotal,
                percentileUs(solveLatencies, 0.50),
                percentileUs(solveLatencies, 0.95),
                percentileUs(solveLatencies, 0.99));
    }

    private static double percentileUs(long[] sortedNanos, double q) {
        int idx = Math.min(sortedNanos.length - 1,
                Math.max(0, (int) Math.ceil(q * sortedNanos.length) - 1));
        return sortedNanos[idx] / 1_000.0;
    }
}
