package com.bondsphere.app;

import com.bondsphere.analytics.DemandImpact;
import com.bondsphere.analytics.DemandImpactAnalyzer;
import com.bondsphere.api.BondSphereWebApplication;
import com.bondsphere.audit.AuditRecord;
import com.bondsphere.audit.AuditReplayService;
import com.bondsphere.audit.InMemoryAuditStore;
import com.bondsphere.batch.BatchBondTask;
import com.bondsphere.batch.BatchPricingEngine;
import com.bondsphere.batch.BatchValuationSummary;
import com.bondsphere.calendar.HolidayCalendar;
import com.bondsphere.demand.DemandModelBook;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveSnapshot;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.SpreadSolution;
import com.bondsphere.pricing.SpreadSolver;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import com.bondsphere.pricing.YieldSolution;
import com.bondsphere.pricing.YieldSolver;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.scenario.CurveRisk;
import com.bondsphere.scenario.CurveScenarios;
import com.bondsphere.scenario.KeyRateRisk;
import com.bondsphere.scenario.ParallelShift;
import com.bondsphere.scenario.ScenarioResult;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import com.bondsphere.validation.ValuationInvariantVerifier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Command-line interface and one-command evaluation runner for BondSphere. */
public final class BondSphereCli {

    private BondSphereCli() {
    }

    public static void run(String[] args) {
        String command = (args == null || args.length == 0) ? "eval" : args[0].toLowerCase();
        Map<String, String> flags = parseFlags(args);
        switch (command) {
            case "eval" -> runEvaluation(flags);
            case "serve" -> BondSphereWebApplication.launch(
                    args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : new String[0]);
            case "price" -> runPrice(flags);
            case "solve-yield" -> runSolveYield(flags);
            case "batch" -> runBatch(flags);
            case "benchmark" -> runBenchmark(flags);
            case "help", "--help", "-h" -> printHelp();
            default -> {
                System.err.println("Unknown command: " + command);
                printHelp();
                System.exit(1);
            }
        }
    }

    private static void runEvaluation(Map<String, String> flags) {
        int batchCount = Integer.parseInt(flags.getOrDefault("count", "1000"));
        HolidayCalendar calendar = SampleDataLoader.loadSyntheticCalendar();
        CurveSnapshot snapshot = SampleDataLoader.loadSyntheticCurveSnapshot();
        DemandModelBook demandBook = SampleDataLoader.loadSyntheticDemandBook();

        System.out.println("====================================================================");
        System.out.println("BondSphere Institutional Bond Pricing & Analytics Evaluation");
        System.out.println("Dataset Notice: All bundled calendars, curves & demand data are SYNTHETIC.");
        System.out.println("====================================================================");

        // 1. Single-bond valuation, risk, yield solve & invariants
        BondTerms demoBond = new BondTerms(
                "DEMO-A",
                new BigDecimal("1000"),
                new BigDecimal("1000"),
                new BigDecimal("0.085"),
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2030, 1, 1),
                CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.MODIFIED_FOLLOWING);
        LocalDate settlement = LocalDate.of(2026, 12, 4);
        CashFlowSchedule schedule = CashFlowGenerator.generate(demoBond, calendar);
        SettlementPosition position = SettlementCalculator.position(schedule, settlement);
        YieldInput yieldInput = YieldInput.of("0.0825", CompoundingFrequency.SEMIANNUAL);
        BondValuation valuation = YieldPricer.price(position, yieldInput, new BigDecimal("1000000"));
        RiskReport risk = RiskCalculator.analyze(position, yieldInput, new BigDecimal("1000000"));
        YieldSolution solved = YieldSolver.solve(position, valuation.pricePer100().cleanPer100(),
                CompoundingFrequency.SEMIANNUAL, YieldConvention.PERIODIC_COUPON_PERIOD);
        var invReport = ValuationInvariantVerifier.verify(valuation);
        invReport.assertAllPassed();

        System.out.printf("[1] Bond Valuation (%s | settle=%s | yield=8.25%% SEMI)%n",
                demoBond.bondId(), settlement);
        System.out.printf("    Clean/100=%s  Accrued/100=%s  Dirty/100=%s%n",
                valuation.pricePer100().cleanPer100(),
                valuation.pricePer100().accruedPer100(),
                valuation.pricePer100().dirtyPer100());
        System.out.printf("    MacDur=%s  ModDur=%s  Convexity=%s  DV01/100=%s%n",
                risk.macaulayDuration().setScale(6, RoundingMode.HALF_EVEN),
                risk.modifiedDuration().setScale(6, RoundingMode.HALF_EVEN),
                risk.convexity().setScale(6, RoundingMode.HALF_EVEN),
                risk.dv01Per100().setScale(6, RoundingMode.HALF_EVEN));
        System.out.printf("    YieldSolver round-trip=%s (%d iters, %d bisections) | Invariants=%s (%d checks)%n",
                solved.annualYield(), solved.iterations(), solved.bisectionSteps(),
                invReport.passed() ? "PASS" : "FAIL", invReport.checksExecuted());

        // 2. Curve pricing, Z-spread solve, KRD & demand elasticity impact
        CurveValuation curveVal = CurvePricer.price(
                position, snapshot.curve(), Spread.ofBasisPoints("75"));
        SpreadSolution zSpread = SpreadSolver.solve(
                position, snapshot.curve(), curveVal.pricePer100().cleanPer100());
        CurveRisk curveRisk = CurveRisk.of(curveVal);
        KeyRateRisk krd = KeyRateRisk.of(curveVal);
        ValuationInvariantVerifier.verify(curveVal).assertAllPassed();
        ValuationInvariantVerifier.verifyCurveRiskAdditivity(curveRisk, krd).assertAllPassed();

        ScenarioResult shockPlus50 = CurveScenarios.apply(
                curveVal, new ParallelShift(new BigDecimal("50")));
        DemandImpact demandImpact = new DemandImpactAnalyzer(demandBook).of(curveVal, shockPlus50);

        System.out.printf("%n[2] Zero-Curve Valuation (%s | +75bp Z-spread | Synthetic Curve)%n",
                snapshot.snapshotId());
        System.out.printf("    Clean/100=%s  Z-Spread Solve=%s bps (%d iters)%n",
                curveVal.pricePer100().cleanPer100(),
                zSpread.spread().rate().movePointRight(4).setScale(4, RoundingMode.HALF_EVEN),
                zSpread.iterations());
        System.out.printf("    EffDur=%s  Sum(KRD)=%s (%d buckets)  CurveDV01/100=%s%n",
                curveRisk.effectiveDuration().setScale(6, RoundingMode.HALF_EVEN),
                krd.totalEffectiveDuration().setScale(6, RoundingMode.HALF_EVEN),
                krd.points().size(),
                curveRisk.dv01Per100().setScale(6, RoundingMode.HALF_EVEN));
        System.out.printf("    Scenario (+50bp): dClean/100=%s | Demand Elasticity beta=%.4f -> dQty=%.2f%%%n",
                shockPlus50.changePer100().setScale(6, RoundingMode.HALF_EVEN),
                demandImpact.model().elasticity().value(),
                (demandImpact.comparison().quantityRatio() - 1.0) * 100.0);

        // 3. Deterministic parallel batch & SHA-256 audit replay
        InMemoryAuditStore auditStore = new InMemoryAuditStore();
        AuditReplayService replayService = new AuditReplayService(auditStore);
        AuditRecord record = replayService.recordYieldValuation(
                demoBond, calendar, settlement, yieldInput, new BigDecimal("1000000"));
        var replay = replayService.verifyReplay(
                record, demoBond, calendar, settlement, yieldInput, new BigDecimal("1000000"));
        if (!replay.verified()) {
            throw new IllegalStateException("Audit replay verification failed");
        }

        int threads = BatchPricingEngine.defaultThreadCount();
        List<BatchBondTask> portfolio = SampleDataLoader.syntheticPortfolio(batchCount);
        BatchValuationSummary summary = BatchPricingEngine.execute(
                portfolio, calendar, threads, true, auditStore);

        System.out.printf("%n[3] Bounded Parallel Batch & Audit Replay%n");
        System.out.printf("    Portfolio=%d bonds  Threads=%d  Succeeded=%d  Failed=%d%n",
                summary.totalCount(), summary.threadCount(),
                summary.succeededCount(), summary.failedCount());
        System.out.printf("    Elapsed=%.2f ms  Throughput=%.1f bonds/sec  TotalDirty=%s%n",
                summary.elapsedNanos() / 1_000_000.0,
                summary.throughputBondsPerSec(),
                summary.totalDirtyNotional().setScale(2, RoundingMode.HALF_EVEN));
        System.out.printf("    AuditRecords=%d  SampleInputHash=%s...  ReplayVerified=%s%n",
                auditStore.count(),
                record.inputHash().substring(0, 16),
                replay.verified() ? "PASS" : "FAIL");
        System.out.println("====================================================================");
    }

    private static void runPrice(Map<String, String> flags) {
        BondTerms terms = termsFromFlags(flags);
        LocalDate settlement = LocalDate.parse(flags.getOrDefault("settle", "2026-12-04"));
        CompoundingFrequency comp = CompoundingFrequency.valueOf(
                flags.getOrDefault("comp", "SEMIANNUAL"));
        YieldConvention conv = YieldConvention.valueOf(
                flags.getOrDefault("conv", "PERIODIC_COUPON_PERIOD"));
        YieldInput yield = YieldInput.of(flags.getOrDefault("yield", "0.085"), comp, conv);
        BigDecimal notional = new BigDecimal(flags.getOrDefault("notional", "1000"));

        var calendar = calendarFromFlags(flags);
        var pos = SettlementCalculator.position(
                CashFlowGenerator.generate(terms, calendar), settlement);
        var val = YieldPricer.price(pos, yield, notional);
        var risk = RiskCalculator.analyze(pos, yield, notional);
        ValuationInvariantVerifier.verify(val).assertAllPassed();

        System.out.printf("Bond=%s  Clean/100=%s  Accrued/100=%s  Dirty/100=%s  ModDur=%s  DV01/100=%s%n",
                terms.bondId(),
                val.pricePer100().cleanPer100(),
                val.pricePer100().accruedPer100(),
                val.pricePer100().dirtyPer100(),
                risk.modifiedDuration().setScale(6, RoundingMode.HALF_EVEN),
                risk.dv01Per100().setScale(6, RoundingMode.HALF_EVEN));
    }

    private static void runSolveYield(Map<String, String> flags) {
        BondTerms terms = termsFromFlags(flags);
        LocalDate settlement = LocalDate.parse(flags.getOrDefault("settle", "2026-12-04"));
        CompoundingFrequency comp = CompoundingFrequency.valueOf(
                flags.getOrDefault("comp", "SEMIANNUAL"));
        YieldConvention conv = YieldConvention.valueOf(
                flags.getOrDefault("conv", "PERIODIC_COUPON_PERIOD"));
        BigDecimal clean = new BigDecimal(flags.getOrDefault("clean", "99.50"));

        var calendar = calendarFromFlags(flags);
        var pos = SettlementCalculator.position(
                CashFlowGenerator.generate(terms, calendar), settlement);
        YieldSolution sol = YieldSolver.solve(pos, clean, comp, conv);
        System.out.printf("Bond=%s  TargetClean=%s  SolvedYield=%s  Iterations=%d  Bisections=%d%n",
                terms.bondId(), clean, sol.annualYield(), sol.iterations(), sol.bisectionSteps());
    }

    private static void runBatch(Map<String, String> flags) {
        int count = Integer.parseInt(flags.getOrDefault("count", "1000"));
        int threads = Integer.parseInt(flags.getOrDefault(
                "threads", String.valueOf(BatchPricingEngine.defaultThreadCount())));
        var calendar = SampleDataLoader.loadSyntheticCalendar();
        var portfolio = SampleDataLoader.syntheticPortfolio(count);
        var audit = new InMemoryAuditStore();
        BatchValuationSummary summary =
                BatchPricingEngine.execute(portfolio, calendar, threads, true, audit);
        System.out.printf("Batch complete: count=%d threads=%d ok=%d err=%d elapsed=%.2fms throughput=%.1f bonds/s%n",
                summary.totalCount(), summary.threadCount(), summary.succeededCount(),
                summary.failedCount(), summary.elapsedNanos() / 1_000_000.0,
                summary.throughputBondsPerSec());
    }

    private static void runBenchmark(Map<String, String> flags) {
        int count = Integer.parseInt(flags.getOrDefault("count", "2000"));
        BenchmarkRunner.BenchmarkResult r = BenchmarkRunner.run(count);
        System.out.println("BondSphere Benchmark Report (" + Instant.now() + ")");
        System.out.printf("Environment: JDK %s (%s), %s %s, %d CPUs, %d MB max heap%n",
                r.environment().javaVersion(), r.environment().jvmName(),
                r.environment().osName(), r.environment().osArch(),
                r.environment().availableProcessors(), r.environment().maxHeapMb());
        System.out.printf("Sample Size: %d synthetic bonds | Bounded Pool: %d threads%n",
                r.sampleSize(), r.parallelThreads());
        System.out.printf("Pricing (1 thread):  %.1f bonds/sec%n", r.singleThreadThroughput());
        System.out.printf("Pricing (%d threads): %.1f bonds/sec (%.2fx speedup)%n",
                r.parallelThreads(), r.parallelThroughput(), r.speedup());
        System.out.printf("Price Latency (us):  p50=%.1f  p95=%.1f  p99=%.1f%n",
                r.priceP50Us(), r.priceP95Us(), r.priceP99Us());
        System.out.printf("Yield Solve:         %.1f solves/sec | p50=%.1f us  p95=%.1f us  p99=%.1f us%n",
                r.solveThroughput(), r.solveP50Us(), r.solveP95Us(), r.solveP99Us());
    }

    private static com.bondsphere.calendar.BusinessCalendar calendarFromFlags(
            Map<String, String> flags) {
        String cal = flags.getOrDefault("calendar", "SYNTHETIC");
        if ("WEEKEND".equalsIgnoreCase(cal)) {
            return new com.bondsphere.calendar.WeekendCalendar();
        }
        return SampleDataLoader.loadSyntheticCalendar();
    }

    private static BondTerms termsFromFlags(Map<String, String> flags) {
        return new BondTerms(
                flags.getOrDefault("id", "CLI-BOND"),
                new BigDecimal(flags.getOrDefault("face", "1000")),
                new BigDecimal(flags.getOrDefault("redemption", flags.getOrDefault("face", "1000"))),
                new BigDecimal(flags.getOrDefault("coupon", "0.085")),
                LocalDate.parse(flags.getOrDefault("issue", "2026-01-01")),
                LocalDate.parse(flags.getOrDefault("maturity", "2030-01-01")),
                CouponFrequency.valueOf(flags.getOrDefault("freq", "SEMIANNUAL")),
                DayCountConvention.valueOf(flags.getOrDefault("dc", "ACT_ACT_ICMA")),
                BusinessDayConvention.valueOf(flags.getOrDefault("bdc", "MODIFIED_FOLLOWING")));
    }

    private static Map<String, String> parseFlags(String[] args) {
        Map<String, String> map = new HashMap<>();
        if (args == null) {
            return map;
        }
        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--")) {
                int eq = arg.indexOf('=');
                if (eq > 2) {
                    map.put(arg.substring(2, eq), arg.substring(eq + 1));
                } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                    map.put(arg.substring(2), args[++i]);
                }
            }
        }
        return map;
    }

    private static void printHelp() {
        System.out.println("""
                BondSphere CLI
                Usage:
                  eval [--count 1000]          Run end-to-end sample evaluation (default)
                  serve                        Start REST API, H2 database, and Web Dashboard
                  price [--coupon 0.085 ...]   Price a bond and compute risk metrics
                  solve-yield [--clean 99.5]   Solve yield to maturity from clean price
                  batch [--count 1000]         Run bounded parallel batch valuation
                  benchmark [--count 2000]     Measure throughput and p50/p95/p99 latencies
                """);
    }
}
