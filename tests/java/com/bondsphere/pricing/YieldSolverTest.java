package com.bondsphere.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class YieldSolverTest {

    private static final CompoundingFrequency SEMI = CompoundingFrequency.SEMIANNUAL;
    private static final YieldConvention CONVENTION = YieldConvention.PERIODIC_COUPON_PERIOD;

    private static YieldSolution solve(SettlementPosition p, String clean) {
        return YieldSolver.solve(p, new BigDecimal(clean), SEMI, CONVENTION);
    }

    private static PricingException.Reason rejected(Runnable action) {
        return assertThrows(PricingException.class, () -> action.run()).reason();
    }

    private static void roundTrip(SettlementPosition p, String yield, CompoundingFrequency c) {
        BigDecimal clean = YieldPricer.price(p, YieldInput.of(yield, c)).cleanAmount();
        YieldSolution s = YieldSolver.solve(p, clean, c, CONVENTION);
        BigDecimal error = s.annualYield().subtract(new BigDecimal(yield)).abs();
        assertTrue(error.compareTo(new BigDecimal("1E-10")) <= 0,
                yield + " came back as " + s.annualYield() + " for " + p.schedule().terms());
    }

    @Test
    void roundTripsAcrossBondTypesMaturitiesFrequenciesAndYields() {
        List<String> yields = List.of("-0.05", "-0.0025", "0", "0.0001", "0.07", "0.25", "1.5");
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            for (CouponFrequency frequency : CouponFrequency.values()) {
                for (String maturity : List.of("2027-01-01", "2031-01-01", "2046-01-01")) {
                    SettlementPosition p = Bonds.of("2026-01-01", maturity, frequency,
                            frequency == CouponFrequency.ZERO ? "0" : "0.085", dayCount,
                            "2026-12-04");
                    for (String yield : yields) {
                        roundTrip(p, yield, SEMI);
                    }
                }
            }
        }
    }

    @Test
    void roundTripsForEveryCompoundingFrequency() {
        for (CompoundingFrequency c : CompoundingFrequency.values()) {
            roundTrip(Bonds.icma("2026-12-04"), "0.0912345678", c);
        }
    }

    @Test
    void theEndsOfTheYieldRangeAreSolvable() {
        roundTrip(Bonds.icma("2026-12-04"), "-0.99", SEMI);
        roundTrip(Bonds.icma("2026-12-04"), "10", SEMI);
    }

    @Test
    void oneDayBeforeMaturity() {
        roundTrip(Bonds.icma("2027-12-31"), "0.09", SEMI);
    }

    @Test
    void extremeStartingPointsFallBackToBisectionAndStillConverge() {
        YieldSolution s = solve(Bonds.zero("2026-01-01", "2056-01-01", "2026-01-01"), "0.001");
        assertTrue(s.iterations() <= YieldSolver.MAXIMUM_ITERATIONS, "iterations");
        assertTrue(s.bisectionSteps() > 0, "bisection used");
        BigDecimal error = s.valuation().cleanAmount().subtract(new BigDecimal("0.001")).abs();
        assertTrue(error.compareTo(new BigDecimal("1E-8")) < 0, "reprices " + error);
    }

    @Test
    void solvingTwiceGivesTheSameResult() {
        SettlementPosition p = Bonds.act365("2026-12-04");
        assertEquals(solve(p, "99.25"), solve(p, "99.25"));
    }

    @Test
    void invalidPricesAreRejected() {
        SettlementPosition p = Bonds.icma("2026-12-04");
        for (String clean : List.of("0", "-5", "1E-999999999", "1E13")) {
            assertEquals(PricingException.Reason.INVALID_PRICE, rejected(() -> solve(p, clean)));
        }
        assertEquals(PricingException.Reason.INVALID_PRICE,
                rejected(() -> YieldSolver.solve(p, null, SEMI, CONVENTION)));
        assertEquals(PricingException.Reason.UNSUPPORTED_COMPOUNDING, rejected(
                () -> YieldSolver.solve(p, BigDecimal.TEN, null, CONVENTION)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD, rejected(
                () -> YieldSolver.solve(p, BigDecimal.TEN, SEMI, null)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> YieldInput.of("nine percent", SEMI)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> YieldInput.of(null, SEMI)));
    }

    @Test
    void pricesWithNoRootInTheRangeAreRejected() {
        SettlementPosition p = Bonds.icma("2026-12-04");
        assertEquals(PricingException.Reason.NO_YIELD_IN_RANGE,
                rejected(() -> solve(p, "100000")));
        assertEquals(PricingException.Reason.NO_YIELD_IN_RANGE,
                rejected(() -> solve(p, "0.5")));
    }

    @Test
    void priceThatDoesNotDependOnYieldIsRejected() {
        SettlementPosition p = Bonds.of("2027-02-28", "2027-08-31", CouponFrequency.SEMIANNUAL,
                "0.085", DayCountConvention.THIRTY_E_360, "2027-08-30");
        assertEquals(PricingException.Reason.YIELD_NOT_DETERMINED,
                rejected(() -> solve(p, "100")));
    }

    @Test
    void runningOutOfIterationsIsAnError() {
        assertEquals(PricingException.Reason.YIELD_NOT_CONVERGED,
                rejected(() -> YieldSolver.solve(Bonds.icma("2026-12-04"),
                        new BigDecimal("80"), SEMI, CONVENTION, 1)));
    }

    @Test
    void priceFallsStrictlyAsYieldRisesForEveryBondType() {
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            for (CouponFrequency frequency : CouponFrequency.values()) {
                SettlementPosition p = Bonds.of("2026-01-01", "2031-01-01", frequency,
                        frequency == CouponFrequency.ZERO ? "0" : "0.085", dayCount,
                        "2027-05-31");
                BigDecimal previous = null;
                for (int basisPoints = -200; basisPoints <= 2000; basisPoints += 100) {
                    BigDecimal price = YieldPricer.price(p, new YieldInput(
                            BigDecimal.valueOf(basisPoints, 4), SEMI, CONVENTION)).dirtyAmount();
                    assertTrue(previous == null || price.compareTo(previous) < 0,
                            "not falling " + dayCount + " " + frequency + " " + basisPoints);
                    previous = price;
                }
            }
        }
    }

    @Test
    void dirtyDropsByTheCouponAcrossACouponDate() {
        BondValuation before = YieldPricer.price(
                Bonds.icma("2026-06-30"), YieldInput.of("0.09", SEMI));
        BondValuation on = YieldPricer.price(
                Bonds.icma("2026-07-01"), YieldInput.of("0.09", SEMI));
        BigDecimal drop = before.dirtyAmount().subtract(on.dirtyAmount());
        assertTrue(drop.subtract(new BigDecimal("4.25")).abs()
                .compareTo(new BigDecimal("0.05")) < 0, "drop " + drop);
        assertTrue(before.cleanAmount().subtract(on.cleanAmount()).abs()
                .compareTo(new BigDecimal("0.05")) < 0, "clean is continuous");
    }
}
