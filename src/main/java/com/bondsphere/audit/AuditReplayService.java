package com.bondsphere.audit;

import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import com.bondsphere.validation.InvariantReport;
import com.bondsphere.validation.ValuationInvariantVerifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Records deterministic valuation audits and verifies exact replay against stored hashes. */
public final class AuditReplayService {

    public record ReplayVerification(
            boolean inputHashMatches,
            boolean outputHashMatches,
            boolean invariantsPassed,
            BondValuation replayed) {

        public boolean verified() {
            return inputHashMatches && outputHashMatches && invariantsPassed;
        }
    }

    private final AuditStore store;

    public AuditReplayService(AuditStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public AuditRecord recordYieldValuation(BondTerms terms, BusinessCalendar calendar,
            LocalDate settlementDate, YieldInput yieldInput, BigDecimal notional) {
        CashFlowSchedule schedule = CashFlowGenerator.generate(terms, calendar);
        SettlementPosition position = SettlementCalculator.position(schedule, settlementDate);
        RiskReport risk = RiskCalculator.analyze(position, yieldInput, notional);
        BondValuation valuation = risk.valuation();
        InvariantReport invariants = ValuationInvariantVerifier.verify(valuation);

        String replaySpec = InputHasher.canonicalYieldSpec(
                terms, calendar.id(), settlementDate, yieldInput, notional);
        String inputHash = InputHasher.sha256(replaySpec);
        String outputHash = InputHasher.hashYieldOutput(valuation);

        AuditRecord record = new AuditRecord(
                UUID.randomUUID().toString(),
                Instant.now(),
                "YIELD_PRICE",
                terms.bondId(),
                inputHash,
                outputHash,
                valuation.pricePer100().cleanPer100(),
                valuation.pricePer100().dirtyPer100(),
                valuation.pricePer100().accruedPer100(),
                yieldInput.annualYield(),
                risk.modifiedDuration(),
                risk.dv01Per100(),
                invariants.passed(),
                String.format("%s | settle=%s | clean=%s | yield=%s",
                        terms.bondId(), settlementDate,
                        valuation.pricePer100().cleanPer100(), yieldInput.annualYield()),
                replaySpec);
        store.save(record);
        return record;
    }

    public ReplayVerification verifyReplay(AuditRecord original, BondTerms terms,
            BusinessCalendar calendar, LocalDate settlementDate, YieldInput yieldInput,
            BigDecimal notional) {
        Objects.requireNonNull(original, "original");
        String recomputedInputHash = InputHasher.hashYieldInputs(
                terms, calendar.id(), settlementDate, yieldInput, notional);
        CashFlowSchedule schedule = CashFlowGenerator.generate(terms, calendar);
        SettlementPosition position = SettlementCalculator.position(schedule, settlementDate);
        BondValuation replayed = YieldPricer.price(position, yieldInput, notional);
        String recomputedOutputHash = InputHasher.hashYieldOutput(replayed);
        boolean invariantsPassed = ValuationInvariantVerifier.verify(replayed).passed();
        return new ReplayVerification(
                original.inputHash().equals(recomputedInputHash),
                original.outputHash().equals(recomputedOutputHash),
                invariantsPassed,
                replayed);
    }

    /** Reconstructs the original valuation request from {@link AuditRecord#replaySpec()} and verifies parity. */
    public ReplayVerification verifyStoredReplay(AuditRecord original, BusinessCalendar calendar) {
        Objects.requireNonNull(original, "original");
        Objects.requireNonNull(calendar, "calendar");
        if (original.replaySpec() == null || original.replaySpec().isBlank()) {
            throw new IllegalArgumentException(
                    "Audit record " + original.auditId() + " has no stored replay specification");
        }
        String[] parts = original.replaySpec().split("\\|", -1);
        if (parts.length != 16 || !"YIELD_VALUATION".equals(parts[0])) {
            throw new IllegalArgumentException("Unsupported replay specification");
        }
        if (!calendar.id().equals(parts[10])) {
            throw new IllegalArgumentException(
                    "Audit calendar " + parts[10] + " does not match " + calendar.id());
        }
        BondTerms terms = new BondTerms(
                parts[1],
                new BigDecimal(parts[2]),
                new BigDecimal(parts[3]),
                new BigDecimal(parts[4]),
                LocalDate.parse(parts[5]),
                LocalDate.parse(parts[6]),
                CouponFrequency.valueOf(parts[7]),
                DayCountConvention.valueOf(parts[8]),
                BusinessDayConvention.valueOf(parts[9]));
        LocalDate settlementDate = LocalDate.parse(parts[11]);
        YieldInput yieldInput = new YieldInput(
                new BigDecimal(parts[12]),
                CompoundingFrequency.valueOf(parts[13]),
                YieldConvention.valueOf(parts[14]));
        BigDecimal notional = new BigDecimal(parts[15]);
        return verifyReplay(original, terms, calendar, settlementDate, yieldInput, notional);
    }
}
