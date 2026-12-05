package com.bondsphere.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

/**
 * Two independent sources. "Hand" cases are short fractions that can be checked on paper.
 * "QuantLib" values were printed by scripts/quantlib_reference.py with QuantLib 1.44.
 * Derivations are in docs/pricing-verification.md.
 */
class ReferenceCasesTest {

    private static final String QUANTLIB_TOLERANCE = "1E-9";

    private static void near(String expected, BigDecimal actual, String tolerance) {
        BigDecimal error = actual.subtract(new BigDecimal(expected)).abs();
        assertTrue(error.compareTo(new BigDecimal(tolerance)) <= 0,
                "expected " + expected + " got " + actual.toPlainString());
    }

    private static void quantLib(String clean, String accrued, SettlementPosition p,
            String yield, CompoundingFrequency compounding) {
        BondValuation v = YieldPricer.price(p, YieldInput.of(yield, compounding));
        near(clean, v.cleanAmount(), QUANTLIB_TOLERANCE);
        near(accrued, v.accruedAmount(), QUANTLIB_TOLERANCE);
        YieldSolution solved = YieldSolver.solve(p, new BigDecimal(clean), compounding,
                YieldConvention.PERIODIC_COUPON_PERIOD);
        near(yield, solved.annualYield(), "1E-9");
    }

    private static void hand(long numerator, long denominator, String coupon, String yield) {
        BondValuation v = YieldPricer.price(
                Bonds.annual(coupon), YieldInput.of(yield, CompoundingFrequency.ANNUAL));
        BigDecimal expected = BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 20, RoundingMode.HALF_EVEN);
        near(expected.toPlainString(), v.dirtyAmount(), "1E-18");
    }

    /** 10/1.1 + 110/1.21 = 100 */
    @Test
    void handParBond() {
        hand(100, 1, "0.10", "0.10");
    }

    /** 10/1.08 + 110/1.08^2 = (10 x 108 + 110 x 100) x 100 / 108^2 = 1208000/11664 */
    @Test
    void handPremiumBond() {
        hand(1_208_000, 11_664, "0.10", "0.08");
    }

    /** 10/1.12 + 110/1.12^2 = (10 x 112 + 110 x 100) x 100 / 112^2 = 1212000/12544 */
    @Test
    void handDiscountBond() {
        hand(1_212_000, 12_544, "0.10", "0.12");
    }

    /** 10/0.99 + 110/0.99^2 = (10 x 99 + 110 x 100) x 100 / 99^2 = 1199000/9801 */
    @Test
    void handNegativeYield() {
        hand(1_199_000, 9_801, "0.10", "-0.01");
    }

    /** 100/1.05^2 = 1000000/11025 */
    @Test
    void handZeroCoupon() {
        BondValuation v = YieldPricer.price(Bonds.zero("2026-01-01", "2028-01-01",
                "2026-01-01"), YieldInput.of("0.05", CompoundingFrequency.ANNUAL));
        near("90.70294784580498866213", v.dirtyAmount(), "1E-18");
        assertEquals(1, v.flows().size());
        assertEquals(0, v.flows().get(0).flow().couponAmount().signum());
    }

    @Test
    void quantLibParPremiumDiscount() {
        quantLib("100", "0", Bonds.icma("2026-07-01"), "0.085", CompoundingFrequency.SEMIANNUAL);
        quantLib("104.646373003513", "0", Bonds.icma("2026-01-01"), "0.06",
                CompoundingFrequency.SEMIANNUAL);
        quantLib("95.618562347777", "0", Bonds.icma("2026-01-01"), "0.11",
                CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void quantLibFractionalPeriodWithAccrued() {
        quantLib("99.485741424645", "3.603260869565", Bonds.icma("2026-12-04"), "0.09",
                CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void quantLibCompoundingDifferentFromCouponFrequency() {
        quantLib("99.680247695324", "3.603260869565", Bonds.icma("2026-12-04"), "0.09",
                CompoundingFrequency.ANNUAL);
    }

    @Test
    void quantLibNegativeYield() {
        quantLib("110.013970988706", "3.603260869565", Bonds.icma("2026-12-04"), "-0.0075",
                CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void quantLibOtherCouponFrequencies() {
        quantLib("98.434466139231", "5.063013698630",
                Bonds.coupon("2025-03-15", "2035-03-15", 1, "0.07", "2026-12-04"), "0.0725",
                CompoundingFrequency.ANNUAL);
        quantLib("103.620332717872", "1.162921348315",
                Bonds.coupon("2026-02-15", "2031-02-15", 4, "0.092", "2027-04-01"), "0.081",
                CompoundingFrequency.QUARTERLY);
        quantLib("97.227030225371", "0.700000000000",
                Bonds.coupon("2026-01-10", "2029-01-10", 12, "0.105", "2026-12-04"), "0.12",
                CompoundingFrequency.MONTHLY);
    }

    @Test
    void quantLibMonthEndSchedule() {
        quantLib("98.518336685411", "0.364285714286",
                Bonds.coupon("2026-02-28", "2031-02-28", 2, "0.078", "2027-09-17"), "0.083",
                CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void quantLibBothThirty360Variants() {
        quantLib("99.486367237494", "3.612500000000", Bonds.thirty360("2026-12-04"), "0.09",
                CompoundingFrequency.SEMIANNUAL);
        quantLib("99.486367237494", "3.612500000000", Bonds.thirtyE360("2026-12-04"), "0.09",
                CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void quantLibZeroCoupon() {
        quantLib("67.556416882580", "0", Bonds.zero("2026-01-01", "2031-01-01", "2026-01-01"),
                "0.08", CompoundingFrequency.SEMIANNUAL);
        quantLib("74.201873664009", "0", Bonds.zero("2026-01-01", "2031-01-01", "2027-03-13"),
                "0.08", CompoundingFrequency.SEMIANNUAL);
    }

    @Test
    void actualDayCountsAgreeOnAccruedButNotOnPeriodicDiscounting() {
        String[][] cases = {{"3.683333333333", "103.158839555900"},
            {"3.632876712329", "103.118043348640"}};
        SettlementPosition[] positions = {
            Bonds.act360("2026-12-04"), Bonds.act365("2026-12-04")};
        for (int i = 0; i < cases.length; i++) {
            BondValuation v = YieldPricer.price(
                    positions[i], YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL));
            near(cases[i][0], v.accruedAmount(), QUANTLIB_TOLERANCE);
            assertTrue(v.dirtyAmount().subtract(new BigDecimal(cases[i][1])).abs()
                    .compareTo(new BigDecimal("0.001")) > 0, "known periodic difference");

            // Under DAY_COUNT_COMPOUNDED, BondSphere matches QuantLib 1.44 to 1e-9.
            BondValuation dc = YieldPricer.price(positions[i], YieldInput.of(
                    "0.09", CompoundingFrequency.SEMIANNUAL,
                    YieldConvention.DAY_COUNT_COMPOUNDED));
            near(cases[i][1], dc.dirtyAmount(), QUANTLIB_TOLERANCE);
            YieldSolution solved = YieldSolver.solve(positions[i], dc.cleanAmount(),
                    CompoundingFrequency.SEMIANNUAL, YieldConvention.DAY_COUNT_COMPOUNDED);
            near("0.09", solved.annualYield(), QUANTLIB_TOLERANCE);
        }
    }
}
