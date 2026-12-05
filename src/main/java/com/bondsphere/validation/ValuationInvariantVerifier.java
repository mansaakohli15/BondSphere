package com.bondsphere.validation;

import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CurveFlow;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.DiscountedFlow;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import com.bondsphere.scenario.CurveRisk;
import com.bondsphere.scenario.KeyRateRisk;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Independent post-valuation invariant verifier. Enforces financial identities, arbitrage bounds,
 * monotonicity and replay determinism without modifying engine state.
 */
public final class ValuationInvariantVerifier {

    private static final BigDecimal ONE_BP = new BigDecimal("0.0001");
    private static final BigDecimal KRD_TOLERANCE = new BigDecimal("1E-3");

    private ValuationInvariantVerifier() {
    }

    public static InvariantReport verify(BondValuation valuation) {
        Objects.requireNonNull(valuation, "valuation");
        List<InvariantViolation> violations = new ArrayList<>();
        int checks = 0;

        // 1. Clean + Accrued = Dirty (both quoted and notional amounts)
        checks++;
        if (valuation.cleanAmount().add(valuation.accruedAmount())
                .compareTo(valuation.dirtyAmount()) != 0
                || valuation.pricePer100().cleanPer100()
                        .add(valuation.pricePer100().accruedPer100())
                        .compareTo(valuation.pricePer100().dirtyPer100()) != 0) {
            violations.add(new InvariantViolation("DIRTY_EQUALS_CLEAN_PLUS_ACCRUED",
                    "clean + accrued does not equal dirty"));
        }

        // 2. Dirty equals exact sum of discounted cash-flow PVs
        checks++;
        BigDecimal flowSum = valuation.flows().stream()
                .map(DiscountedFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (flowSum.compareTo(valuation.dirtyAmount()) != 0) {
            violations.add(new InvariantViolation("DIRTY_EQUALS_SUM_OF_FLOWS",
                    "sum(PV)=" + flowSum + " vs dirty=" + valuation.dirtyAmount()));
        }

        // 3. Accrued interest bounds: 0 <= accrued <= current period coupon
        checks++;
        if (valuation.accruedAmount().signum() < 0) {
            violations.add(new InvariantViolation("ACCRUED_NON_NEGATIVE",
                    "accrued=" + valuation.accruedAmount()));
        }
        valuation.position().accrual().ifPresent(accrual -> {
            if (valuation.position().accruedInterest().compareTo(accrual.couponAmount()) > 0) {
                violations.add(new InvariantViolation("ACCRUED_NOT_ABOVE_COUPON",
                        "accrued=" + valuation.position().accruedInterest()
                                + " > coupon=" + accrual.couponAmount()));
            }
        });

        // 4. Discount factor bounds
        checks++;
        boolean nonNegativeYield = valuation.yieldInput().annualYield().signum() >= 0;
        for (DiscountedFlow flow : valuation.flows()) {
            BigDecimal df = flow.discountFactor();
            if (df.signum() <= 0) {
                violations.add(new InvariantViolation("POSITIVE_DISCOUNT_FACTORS",
                        "non-positive discount factor " + df));
                break;
            }
            if (nonNegativeYield && df.compareTo(BigDecimal.ONE) > 0) {
                violations.add(new InvariantViolation("NON_NEGATIVE_YIELD_DF_BOUND",
                        "discount factor > 1 at non-negative yield: " + df));
                break;
            }
        }

        // 5. Monotonicity: strictly positive yield bump reduces dirty price if positive duration
        checks++;
        boolean hasPositiveExponent = valuation.flows().stream()
                .anyMatch(f -> f.compoundingPeriods().numerator() > 0);
        BigDecimal bumpedYield = valuation.yieldInput().annualYield().add(ONE_BP);
        if (hasPositiveExponent && bumpedYield.compareTo(YieldInput.MAXIMUM) <= 0) {
            BondValuation bumped = YieldPricer.price(
                    valuation.position(),
                    new YieldInput(bumpedYield, valuation.yieldInput().compounding(),
                            valuation.yieldInput().convention()),
                    valuation.notional());
            if (bumped.dirtyAmount().compareTo(valuation.dirtyAmount()) >= 0) {
                violations.add(new InvariantViolation("PRICE_YIELD_MONOTONICITY",
                        "dirty price did not decrease on +1bp bump: " + valuation.dirtyAmount()
                                + " -> " + bumped.dirtyAmount()));
            }
        }

        // 6. Deterministic replay
        checks++;
        BondValuation replayed = YieldPricer.price(
                valuation.position(), valuation.yieldInput(), valuation.notional());
        if (!replayed.equals(valuation)) {
            violations.add(new InvariantViolation("DETERMINISTIC_REPLAY",
                    "replayed valuation differed from original"));
        }

        return new InvariantReport(checks, violations);
    }

    public static InvariantReport verify(CurveValuation valuation) {
        Objects.requireNonNull(valuation, "valuation");
        List<InvariantViolation> violations = new ArrayList<>();
        int checks = 0;

        checks++;
        if (valuation.cleanAmount().add(valuation.accruedAmount())
                .compareTo(valuation.dirtyAmount()) != 0) {
            violations.add(new InvariantViolation("DIRTY_EQUALS_CLEAN_PLUS_ACCRUED",
                    "clean + accrued does not equal dirty"));
        }

        checks++;
        BigDecimal flowSum = valuation.flows().stream()
                .map(CurveFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (flowSum.compareTo(valuation.dirtyAmount()) != 0) {
            violations.add(new InvariantViolation("DIRTY_EQUALS_SUM_OF_FLOWS",
                    "sum(PV)=" + flowSum + " vs dirty=" + valuation.dirtyAmount()));
        }

        checks++;
        for (CurveFlow flow : valuation.flows()) {
            if (flow.discountFactor().signum() <= 0) {
                violations.add(new InvariantViolation("POSITIVE_DISCOUNT_FACTORS",
                        "non-positive curve discount factor " + flow.discountFactor()));
                break;
            }
        }

        checks++;
        CurveValuation replayed = CurvePricer.price(
                valuation.position(), valuation.curve(), valuation.spread(), valuation.notional());
        if (!replayed.equals(valuation)) {
            violations.add(new InvariantViolation("DETERMINISTIC_REPLAY",
                    "replayed curve valuation differed from original"));
        }

        return new InvariantReport(checks, violations);
    }

    public static InvariantReport verifyCurveRiskAdditivity(
            CurveRisk parallelRisk, KeyRateRisk keyRateRisk) {
        Objects.requireNonNull(parallelRisk, "parallelRisk");
        Objects.requireNonNull(keyRateRisk, "keyRateRisk");
        List<InvariantViolation> violations = new ArrayList<>();
        BigDecimal diff = parallelRisk.effectiveDuration()
                .subtract(keyRateRisk.totalEffectiveDuration()).abs();
        if (diff.compareTo(KRD_TOLERANCE) > 0) {
            violations.add(new InvariantViolation("KEY_RATE_DURATION_ADDITIVITY",
                    "parallel effective duration "
                            + parallelRisk.effectiveDuration().setScale(6, RoundingMode.HALF_EVEN)
                            + " differs from KRD sum "
                            + keyRateRisk.totalEffectiveDuration().setScale(6, RoundingMode.HALF_EVEN)
                            + " by " + diff));
        }
        return new InvariantReport(1, violations);
    }
}
