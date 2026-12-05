package com.bondsphere.batch;

import com.bondsphere.audit.AuditRecord;
import com.bondsphere.audit.AuditStore;
import com.bondsphere.audit.InputHasher;
import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import com.bondsphere.validation.InvariantReport;
import com.bondsphere.validation.ValuationInvariantVerifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Deterministic parallel batch pricing engine backed by a bounded worker pool. Output ordering
 * always matches input submission order regardless of thread scheduling.
 */
public final class BatchPricingEngine {

    private static final int MAX_THREADS = 64;

    private BatchPricingEngine() {
    }

    public static int defaultThreadCount() {
        return Math.min(Math.max(1, Runtime.getRuntime().availableProcessors()), MAX_THREADS);
    }

    public static BatchValuationSummary execute(
            List<BatchBondTask> tasks,
            BusinessCalendar calendar,
            int threadCount,
            boolean verifyInvariants,
            AuditStore auditStore) {
        Objects.requireNonNull(tasks, "tasks");
        Objects.requireNonNull(calendar, "calendar");
        if (threadCount < 1 || threadCount > MAX_THREADS) {
            throw new IllegalArgumentException(
                    "threadCount must be between 1 and " + MAX_THREADS + ": " + threadCount);
        }

        long started = System.nanoTime();
        List<BatchItemResult> results = new ArrayList<>(tasks.size());
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        try {
            List<Future<BatchItemResult>> futures = new ArrayList<>(tasks.size());
            for (int i = 0; i < tasks.size(); i++) {
                final int index = i;
                final BatchBondTask task = tasks.get(i);
                futures.add(pool.submit(() -> runOne(
                        index, task, calendar, verifyInvariants, auditStore)));
            }
            for (Future<BatchItemResult> future : futures) {
                try {
                    results.add(future.get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Batch execution interrupted", e);
                } catch (ExecutionException e) {
                    throw new IllegalStateException("Unexpected batch worker failure", e.getCause());
                }
            }
        } finally {
            pool.shutdown();
            try {
                if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                    pool.shutdownNow();
                }
            } catch (InterruptedException e) {
                pool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        long elapsed = Math.max(1L, System.nanoTime() - started);

        int succeeded = 0;
        int failed = 0;
        BigDecimal totalDirty = BigDecimal.ZERO;
        BigDecimal totalDv01 = BigDecimal.ZERO;
        for (BatchItemResult item : results) {
            if (item.succeeded()) {
                succeeded++;
                totalDirty = totalDirty.add(item.valuation().orElseThrow().dirtyAmount());
                totalDv01 = totalDv01.add(item.risk().orElseThrow().dv01Amount());
            } else {
                failed++;
            }
        }
        double throughput = (tasks.size() * 1_000_000_000.0) / elapsed;
        return new BatchValuationSummary(tasks.size(), succeeded, failed, threadCount, elapsed,
                throughput, totalDirty, totalDv01, results);
    }

    private static BatchItemResult runOne(int index, BatchBondTask task, BusinessCalendar calendar,
            boolean verifyInvariants, AuditStore auditStore) {
        try {
            CashFlowSchedule schedule = CashFlowGenerator.generate(task.terms(), calendar);
            SettlementPosition position =
                    SettlementCalculator.position(schedule, task.settlementDate());
            RiskReport risk =
                    RiskCalculator.analyze(position, task.yieldInput(), task.notional());
            BondValuation valuation = risk.valuation();
            InvariantReport report = verifyInvariants
                    ? ValuationInvariantVerifier.verify(valuation)
                    : null;
            if (report != null && !report.passed()) {
                return new BatchItemResult(index, task.taskId(), task.terms().bondId(),
                        Optional.empty(), Optional.empty(), Optional.of(report),
                        Optional.empty(), Optional.of("Invariant failure: " + report.violations()));
            }
            String auditId = null;
            if (auditStore != null) {
                auditId = UUID.randomUUID().toString();
                String replaySpec = InputHasher.canonicalYieldSpec(task.terms(), calendar.id(),
                        task.settlementDate(), task.yieldInput(), task.notional());
                AuditRecord rec = new AuditRecord(
                        auditId,
                        Instant.now(),
                        "BATCH_YIELD",
                        task.terms().bondId(),
                        InputHasher.sha256(replaySpec),
                        InputHasher.hashYieldOutput(valuation),
                        valuation.pricePer100().cleanPer100(),
                        valuation.pricePer100().dirtyPer100(),
                        valuation.pricePer100().accruedPer100(),
                        task.yieldInput().annualYield(),
                        risk.modifiedDuration(),
                        risk.dv01Per100(),
                        report == null || report.passed(),
                        String.format("batch[%d] %s clean=%s", index, task.terms().bondId(),
                                valuation.pricePer100().cleanPer100()),
                        replaySpec);
                auditStore.save(rec);
            }
            return new BatchItemResult(index, task.taskId(), task.terms().bondId(),
                    Optional.of(valuation), Optional.of(risk),
                    Optional.ofNullable(report), Optional.ofNullable(auditId), Optional.empty());
        } catch (RuntimeException e) {
            return new BatchItemResult(index, task.taskId(), task.terms().bondId(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.of(e.getClass().getSimpleName() + ": " + e.getMessage()));
        }
    }
}
