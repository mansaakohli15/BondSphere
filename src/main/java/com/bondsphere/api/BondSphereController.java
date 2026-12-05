package com.bondsphere.api;

import com.bondsphere.analytics.DemandImpact;
import com.bondsphere.analytics.DemandImpactAnalyzer;
import com.bondsphere.api.ApiDtos.BatchItemSummary;
import com.bondsphere.api.ApiDtos.BatchPriceRequest;
import com.bondsphere.api.ApiDtos.BatchPriceResponse;
import com.bondsphere.api.ApiDtos.BondPriceRequest;
import com.bondsphere.api.ApiDtos.BondPriceResponse;
import com.bondsphere.api.ApiDtos.CurvePriceRequest;
import com.bondsphere.api.ApiDtos.CurvePriceResponse;
import com.bondsphere.api.ApiDtos.DemandCompareRequest;
import com.bondsphere.api.ApiDtos.FlowRow;
import com.bondsphere.api.ApiDtos.KeyRateRow;
import com.bondsphere.api.ApiDtos.ReplayResultResponse;
import com.bondsphere.api.ApiDtos.ShockRow;
import com.bondsphere.api.ApiDtos.SolveYieldRequest;
import com.bondsphere.api.ApiDtos.SolveYieldResponse;
import com.bondsphere.app.BenchmarkRunner;
import com.bondsphere.app.SampleDataLoader;
import com.bondsphere.audit.AuditRecord;
import com.bondsphere.audit.AuditReplayService;
import com.bondsphere.audit.AuditStore;
import com.bondsphere.batch.BatchBondTask;
import com.bondsphere.batch.BatchPricingEngine;
import com.bondsphere.batch.BatchValuationSummary;
import com.bondsphere.calendar.HolidayCalendar;
import com.bondsphere.demand.DemandComparison;
import com.bondsphere.demand.DemandModel;
import com.bondsphere.demand.DemandModelBook;
import com.bondsphere.demand.DemandSeries;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.TermSheetParser;
import com.bondsphere.marketdata.CurveSnapshot;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.SpreadSolver;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldSolution;
import com.bondsphere.pricing.YieldSolver;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.risk.ShockResult;
import com.bondsphere.risk.YieldShocks;
import com.bondsphere.scenario.CurveRisk;
import com.bondsphere.scenario.CurveScenarios;
import com.bondsphere.scenario.CurveTwist;
import com.bondsphere.scenario.KeyRateRisk;
import com.bondsphere.scenario.ParallelShift;
import com.bondsphere.scenario.ScenarioResult;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import com.bondsphere.validation.InvariantReport;
import com.bondsphere.validation.ValuationInvariantVerifier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST API controller delegating all calculations to the pure Java engine. */
@RestController
@RequestMapping("/api/v1")
public class BondSphereController {

    private static final List<BigDecimal> DEFAULT_SHOCKS = List.of(
            new BigDecimal("-100"), new BigDecimal("-50"), new BigDecimal("-25"),
            new BigDecimal("25"), new BigDecimal("50"), new BigDecimal("100"));

    private final HolidayCalendar calendar;
    private final CurveSnapshot curveSnapshot;
    private final DemandModelBook demandBook;
    private final SortedMap<String, DemandSeries> demandSeries;
    private final AuditStore auditStore;
    private final AuditReplayService replayService;

    public BondSphereController(HolidayCalendar calendar, CurveSnapshot curveSnapshot,
            DemandModelBook demandBook, SortedMap<String, DemandSeries> demandSeries,
            AuditStore auditStore) {
        this.calendar = Objects.requireNonNull(calendar, "calendar");
        this.curveSnapshot = Objects.requireNonNull(curveSnapshot, "curveSnapshot");
        this.demandBook = Objects.requireNonNull(demandBook, "demandBook");
        this.demandSeries = Objects.requireNonNull(demandSeries, "demandSeries");
        this.auditStore = Objects.requireNonNull(auditStore, "auditStore");
        this.replayService = new AuditReplayService(auditStore);
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "engine", "BondSphere 0.1.0",
                "javaVersion", System.getProperty("java.version"),
                "calendarId", calendar.id(),
                "curveSnapshotId", curveSnapshot.snapshotId(),
                "auditCount", auditStore.count());
    }

    @GetMapping("/samples")
    public Map<String, Object> samples() {
        return Map.of(
                "notice", "All bundled datasets are SYNTHETIC demonstration inputs.",
                "calendar", Map.of("id", calendar.id()),
                "curveSnapshot", curveSnapshot,
                "demandInstruments", demandBook.models().keySet());
    }

    @PostMapping("/bonds/price")
    public BondPriceResponse priceBond(@RequestBody BondPriceRequest req) {
        BondTerms terms = TermSheetParser.parse(req.toTermSheet());
        LocalDate settlement = LocalDate.parse(req.settlementDate());
        CompoundingFrequency comp = CompoundingFrequency.valueOf(
                req.compoundingFrequency() == null ? "SEMIANNUAL" : req.compoundingFrequency());
        YieldConvention conv = YieldConvention.valueOf(
                req.yieldConvention() == null ? "PERIODIC_COUPON_PERIOD" : req.yieldConvention());
        YieldInput yieldInput = YieldInput.of(req.annualYield(), comp, conv);
        BigDecimal notional = (req.notional() == null || req.notional().isBlank())
                ? terms.faceValue() : new BigDecimal(req.notional());

        CashFlowSchedule schedule = CashFlowGenerator.generate(terms, calendar);
        SettlementPosition position = SettlementCalculator.position(schedule, settlement);
        RiskReport risk = RiskCalculator.analyze(position, yieldInput, notional);
        BondValuation valuation = risk.valuation();
        InvariantReport invariants = ValuationInvariantVerifier.verify(valuation);
        AuditRecord audit = replayService.recordYieldValuation(
                terms, calendar, settlement, yieldInput, notional);

        List<BigDecimal> shockBps = (req.shockBps() == null || req.shockBps().isEmpty())
                ? DEFAULT_SHOCKS : req.shockBps();
        List<ShockRow> shocks = YieldShocks.ladder(risk, shockBps).stream()
                .map(s -> new ShockRow(
                        s.shockBasisPoints(),
                        s.shocked().pricePer100().cleanPer100(),
                        s.shocked().pricePer100().dirtyPer100(),
                        s.changePer100(),
                        s.durationEstimatePer100(),
                        s.convexityEstimatePer100()))
                .toList();

        List<FlowRow> flowRows = valuation.flows().stream()
                .map(df -> new FlowRow(
                        df.flow().accrualStart().toString(),
                        df.flow().accrualEnd().toString(),
                        df.flow().paymentDate().toString(),
                        df.compoundingPeriods().numerator() + "/" + df.compoundingPeriods().denominator(),
                        df.flow().couponAmount(),
                        df.flow().principalAmount(),
                        df.flow().totalAmount(),
                        df.discountFactor().setScale(10, RoundingMode.HALF_EVEN),
                        df.presentValue().setScale(6, RoundingMode.HALF_EVEN),
                        df.presentValuePer100().setScale(8, RoundingMode.HALF_EVEN)))
                .toList();

        return new BondPriceResponse(
                terms.bondId(),
                settlement.toString(),
                calendar.id(),
                valuation.pricePer100().cleanPer100(),
                valuation.pricePer100().accruedPer100(),
                valuation.pricePer100().dirtyPer100(),
                valuation.cleanAmount().setScale(2, RoundingMode.HALF_EVEN),
                valuation.accruedAmount().setScale(2, RoundingMode.HALF_EVEN),
                valuation.dirtyAmount().setScale(2, RoundingMode.HALF_EVEN),
                risk.macaulayDuration().setScale(8, RoundingMode.HALF_EVEN),
                risk.modifiedDuration().setScale(8, RoundingMode.HALF_EVEN),
                risk.convexity().setScale(8, RoundingMode.HALF_EVEN),
                risk.dv01Per100().setScale(8, RoundingMode.HALF_EVEN),
                risk.dv01Amount().setScale(4, RoundingMode.HALF_EVEN),
                invariants.passed(),
                invariants.checksExecuted(),
                audit.auditId(),
                audit.inputHash(),
                audit.outputHash(),
                flowRows,
                shocks);
    }

    @PostMapping("/bonds/solve-yield")
    public SolveYieldResponse solveYield(@RequestBody SolveYieldRequest req) {
        BondTerms terms = TermSheetParser.parse(req.toTermSheet());
        LocalDate settlement = LocalDate.parse(req.settlementDate());
        CompoundingFrequency comp = CompoundingFrequency.valueOf(
                req.compoundingFrequency() == null ? "SEMIANNUAL" : req.compoundingFrequency());
        YieldConvention conv = YieldConvention.valueOf(
                req.yieldConvention() == null ? "PERIODIC_COUPON_PERIOD" : req.yieldConvention());
        BigDecimal clean = new BigDecimal(req.targetCleanPer100());

        SettlementPosition pos = SettlementCalculator.position(
                CashFlowGenerator.generate(terms, calendar), settlement);
        YieldSolution solution = YieldSolver.solve(pos, clean, comp, conv);
        RiskReport risk = RiskCalculator.analyze(pos, solution.valuation().yieldInput());

        return new SolveYieldResponse(
                terms.bondId(),
                clean,
                solution.annualYield(),
                solution.iterations(),
                solution.bisectionSteps(),
                solution.valuation().pricePer100().cleanPer100(),
                solution.valuation().pricePer100().dirtyPer100(),
                solution.valuation().pricePer100().accruedPer100(),
                risk.modifiedDuration().setScale(8, RoundingMode.HALF_EVEN),
                risk.convexity().setScale(8, RoundingMode.HALF_EVEN),
                risk.dv01Per100().setScale(8, RoundingMode.HALF_EVEN));
    }

    @PostMapping("/curves/price")
    public CurvePriceResponse priceOnCurve(@RequestBody CurvePriceRequest req) {
        BondTerms terms = TermSheetParser.parse(req.toTermSheet());
        LocalDate settlement = LocalDate.parse(req.settlementDate());
        BigDecimal notional = (req.notional() == null || req.notional().isBlank())
                ? terms.faceValue() : new BigDecimal(req.notional());
        Spread spread = (req.spreadBps() == null || req.spreadBps().isBlank())
                ? Spread.NONE : Spread.ofBasisPoints(req.spreadBps());

        SettlementPosition pos = SettlementCalculator.position(
                CashFlowGenerator.generate(terms, calendar), settlement);

        BigDecimal solvedZSpreadBps = null;
        if (req.targetCleanPer100() != null && !req.targetCleanPer100().isBlank()) {
            var solved = SpreadSolver.solve(
                    pos, curveSnapshot.curve(), new BigDecimal(req.targetCleanPer100()));
            spread = solved.spread();
            solvedZSpreadBps = spread.rate().movePointRight(4).setScale(4, RoundingMode.HALF_EVEN);
        }

        CurveValuation valuation = CurvePricer.price(pos, curveSnapshot.curve(), spread, notional);
        CurveRisk curveRisk = CurveRisk.of(valuation);
        KeyRateRisk krd = KeyRateRisk.of(valuation);
        InvariantReport inv = ValuationInvariantVerifier.verify(valuation);

        BigDecimal parallelShiftBp = (req.parallelShockBps() == null || req.parallelShockBps().isBlank())
                ? new BigDecimal("50") : new BigDecimal(req.parallelShockBps());
        ScenarioResult parallelRes =
                CurveScenarios.apply(valuation, new ParallelShift(parallelShiftBp));

        BigDecimal twistShort = (req.twistShortBps() == null || req.twistShortBps().isBlank())
                ? new BigDecimal("-25") : new BigDecimal(req.twistShortBps());
        BigDecimal twistLong = (req.twistLongBps() == null || req.twistLongBps().isBlank())
                ? new BigDecimal("25") : new BigDecimal(req.twistLongBps());
        ScenarioResult twistRes =
                CurveScenarios.apply(valuation, new CurveTwist(twistShort, twistLong));

        Double demandPct = null;
        String demandId = null;
        if (demandBook.model(terms.bondId()).isPresent()) {
            DemandImpact impact = new DemandImpactAnalyzer(demandBook).of(valuation, parallelRes);
            demandPct = (impact.comparison().quantityRatio() - 1.0) * 100.0;
            demandId = terms.bondId();
        }

        List<KeyRateRow> keyRateRows = java.util.stream.IntStream.range(0, krd.points().size())
                .mapToObj(i -> {
                    var p = krd.points().get(i);
                    var curvePt = curveSnapshot.curve().points().get(i);
                    return new KeyRateRow(
                            p.tenor().map(Object::toString).orElse(p.date().toString()),
                            p.date().toString(),
                            curvePt.zeroRate().movePointRight(2).setScale(4, RoundingMode.HALF_EVEN),
                            p.effectiveDuration().setScale(6, RoundingMode.HALF_EVEN),
                            p.dv01Per100().setScale(6, RoundingMode.HALF_EVEN));
                })
                .toList();

        return new CurvePriceResponse(
                terms.bondId(),
                curveSnapshot.snapshotId(),
                curveSnapshot.curveId(),
                curveSnapshot.origin().name(),
                spread.rate().movePointRight(4).setScale(4, RoundingMode.HALF_EVEN),
                solvedZSpreadBps,
                valuation.pricePer100().cleanPer100(),
                valuation.pricePer100().accruedPer100(),
                valuation.pricePer100().dirtyPer100(),
                curveRisk.effectiveDuration().setScale(6, RoundingMode.HALF_EVEN),
                curveRisk.effectiveConvexity().setScale(6, RoundingMode.HALF_EVEN),
                curveRisk.dv01Per100().setScale(6, RoundingMode.HALF_EVEN),
                krd.totalEffectiveDuration().setScale(6, RoundingMode.HALF_EVEN),
                keyRateRows,
                parallelRes.changePer100().setScale(6, RoundingMode.HALF_EVEN),
                twistRes.changePer100().setScale(6, RoundingMode.HALF_EVEN),
                demandPct,
                demandId,
                inv.passed());
    }

    @PostMapping("/batch/price")
    public BatchPriceResponse batchPrice(@RequestBody(required = false) BatchPriceRequest req) {
        int count = (req == null || req.syntheticCount() == null) ? 200
                : Math.min(5000, Math.max(1, req.syntheticCount()));
        int threads = (req == null || req.threads() == null)
                ? BatchPricingEngine.defaultThreadCount()
                : Math.min(32, Math.max(1, req.threads()));
        boolean verify = req == null || req.verifyInvariants() == null || req.verifyInvariants();
        boolean record = req != null && Boolean.TRUE.equals(req.recordAudit());

        List<BatchBondTask> tasks = SampleDataLoader.syntheticPortfolio(count);
        BatchValuationSummary summary = BatchPricingEngine.execute(
                tasks, calendar, threads, verify, record ? auditStore : null);

        List<BatchItemSummary> preview = summary.results().stream()
                .limit(50)
                .map(r -> new BatchItemSummary(
                        r.index(),
                        r.taskId(),
                        r.bondId(),
                        r.succeeded(),
                        r.valuation().map(v -> v.pricePer100().cleanPer100()).orElse(null),
                        r.valuation().map(v -> v.pricePer100().dirtyPer100()).orElse(null),
                        r.risk().map(rk -> rk.modifiedDuration().setScale(6, RoundingMode.HALF_EVEN))
                                .orElse(null),
                        r.risk().map(rk -> rk.dv01Per100().setScale(6, RoundingMode.HALF_EVEN))
                                .orElse(null),
                        r.auditId().orElse(null),
                        r.error().orElse(null)))
                .toList();

        return new BatchPriceResponse(
                summary.totalCount(),
                summary.succeededCount(),
                summary.failedCount(),
                summary.threadCount(),
                summary.elapsedNanos() / 1_000_000.0,
                summary.throughputBondsPerSec(),
                summary.totalDirtyNotional().setScale(2, RoundingMode.HALF_EVEN),
                summary.totalDv01Amount().setScale(2, RoundingMode.HALF_EVEN),
                preview);
    }

    @GetMapping("/audit")
    public List<AuditRecord> recentAudits(
            @RequestParam(name = "limit", defaultValue = "25") int limit) {
        return auditStore.recent(Math.min(200, Math.max(1, limit)));
    }

    @PostMapping("/audit/{auditId}/replay")
    public ReplayResultResponse replayAudit(@PathVariable(name = "auditId") String auditId) {
        AuditRecord record = auditStore.findById(auditId)
                .orElseThrow(() -> new IllegalArgumentException("Audit record not found: " + auditId));
        var result = replayService.verifyStoredReplay(record, calendar);
        return new ReplayResultResponse(
                record.auditId(),
                record.bondId(),
                result.verified(),
                result.inputHashMatches(),
                result.outputHashMatches(),
                result.invariantsPassed(),
                record.cleanPer100(),
                result.replayed().pricePer100().cleanPer100(),
                result.replayed().pricePer100().dirtyPer100(),
                record.inputHash(),
                record.outputHash());
    }

    @GetMapping("/demand/models")
    public Map<String, DemandModel> demandModels() {
        return demandBook.models();
    }

    @GetMapping("/demand/series/{instrumentId}")
    public DemandSeries demandSeries(@PathVariable(name = "instrumentId") String instrumentId) {
        DemandSeries series = demandSeries.get(instrumentId);
        if (series == null) {
            throw new IllegalArgumentException("Unknown demand instrument: " + instrumentId);
        }
        return series;
    }

    @PostMapping("/demand/compare")
    public DemandComparison compareDemand(@RequestBody DemandCompareRequest req) {
        DemandModel model = demandBook.model(req.instrumentId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown demand instrument: " + req.instrumentId()));
        return model.compare(req.baselinePrice(), req.scenarioPrice());
    }

    @GetMapping("/benchmark")
    public BenchmarkRunner.BenchmarkResult benchmark(
            @RequestParam(name = "count", defaultValue = "1000") int count) {
        return BenchmarkRunner.run(Math.min(5000, Math.max(50, count)));
    }
}
