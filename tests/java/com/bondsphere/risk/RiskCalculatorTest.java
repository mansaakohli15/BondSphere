package com.bondsphere.risk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

/**
 * "Hand" values are short fractions. "QuantLib" values were printed by
 * scripts/quantlib_reference.py with QuantLib 1.44 (ACT/ACT ICMA only).
 */
class RiskCalculatorTest {

    private static final CompoundingFrequency ANNUAL = CompoundingFrequency.ANNUAL;
    private static final CompoundingFrequency SEMI = CompoundingFrequency.SEMIANNUAL;

    private static void near(String expected, BigDecimal actual, String tolerance) {
        BigDecimal error = actual.subtract(new BigDecimal(expected)).abs();
        assertTrue(error.compareTo(new BigDecimal(tolerance)) <= 0,
                "expected " + expected + " got " + actual.toPlainString());
    }

    private static BigDecimal ratio(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 25, RoundingMode.HALF_EVEN);
    }

    private static RiskReport report(SettlementPosition p, String yield, CompoundingFrequency c) {
        return RiskCalculator.analyze(p, YieldInput.of(yield, c));
    }

    @Test
    void handZeroCoupon() {
        RiskReport r = report(RiskBonds.zero("2028-01-01", "2026-01-01"), "0.05", ANNUAL);
        near("2", r.macaulayDuration(), "1E-25");
        near(ratio(40, 21).toPlainString(), r.modifiedDuration(), "1E-20");
        near(ratio(6 * 10000, 11025).toPlainString(), r.convexity(), "1E-20");
    }

    /** 2 year 10% annual bond at 10%: price 100, Macaulay 21/11, convexity 6200/1331. */
    @Test
    void handCouponBond() {
        RiskReport r = report(RiskBonds.annual("0.10"), "0.10", ANNUAL);
        near(ratio(21, 11).toPlainString(), r.macaulayDuration(), "1E-20");
        near(ratio(210, 121).toPlainString(), r.modifiedDuration(), "1E-20");
        near(ratio(6200, 1331).toPlainString(), r.convexity(), "1E-20");
        near(ratio(210, 12100).toPlainString(), r.dv01Per100(), "1E-20");
    }

    private static void quantLib(RiskReport r, String macaulay, String modified,
            String convexity) {
        near(macaulay, r.macaulayDuration(), "1E-9");
        near(modified, r.modifiedDuration(), "1E-9");
        near(convexity, r.convexity(), "1E-8");
    }

    @Test
    void quantLibReferences() {
        SettlementPosition semi = RiskBonds.semi(DayCountConvention.ACT_ACT_ICMA, "2026-12-04");
        quantLib(report(semi, "0.09", SEMI),
                "1.015541747042", "0.971810284251", "1.452511106552");
        quantLib(report(semi, "-0.0075", SEMI),
                "1.019874980547", "1.023713907701", "1.605763155553");
        quantLib(report(RiskBonds.of("2025-03-15", "2035-03-15", CouponFrequency.ANNUAL, "0.07",
                        DayCountConvention.ACT_ACT_ICMA, "2026-12-04"), "0.0725", ANNUAL),
                "6.229531625693", "5.808421096217", "46.059708196149");
        quantLib(report(RiskBonds.of("2026-02-15", "2031-02-15", CouponFrequency.QUARTERLY,
                        "0.092", DayCountConvention.ACT_ACT_ICMA, "2027-04-01"), "0.081",
                        CompoundingFrequency.QUARTERLY),
                "3.278262824554", "3.213195613383", "12.286084863228");
    }

    /** Compares the analytic measures with central differences of the price function. */
    @Test
    void matchesFiniteDifferencesForEveryDayCountFrequencyAndCompounding() {
        BigDecimal h = new BigDecimal("0.00001");
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            for (CouponFrequency frequency : CouponFrequency.values()) {
                for (CompoundingFrequency c : CompoundingFrequency.values()) {
                    SettlementPosition p = RiskBonds.of("2026-01-01", "2031-01-01", frequency,
                            frequency == CouponFrequency.ZERO ? "0" : "0.085", dayCount,
                            "2027-05-17");
                    RiskReport r = report(p, "0.09", c);
                    BigDecimal mid = r.valuation().dirtyAmount();
                    BigDecimal up = YieldPricer.price(p, YieldInput.of("0.09001", c))
                            .dirtyAmount();
                    BigDecimal down = YieldPricer.price(p, YieldInput.of("0.08999", c))
                            .dirtyAmount();
                    BigDecimal slope = down.subtract(up).divide(
                            mid.multiply(h).multiply(BigDecimal.valueOf(2)),
                            MathContext.DECIMAL128);
                    BigDecimal curve = up.add(down).subtract(mid).subtract(mid)
                            .divide(mid.multiply(h).multiply(h), MathContext.DECIMAL128);
                    near(slope.toPlainString(), r.modifiedDuration(), "1E-6");
                    near(curve.toPlainString(), r.convexity(), "1E-5");
                }
            }
        }
    }

    @Test
    void durationInvariants() {
        SettlementPosition p = RiskBonds.semi(DayCountConvention.ACT_ACT_ICMA, "2026-01-01");
        RiskReport positive = report(p, "0.09", SEMI);
        RiskReport zeroYield = report(p, "0", SEMI);
        RiskReport negative = report(p, "-0.02", SEMI);
        assertTrue(positive.macaulayDuration().compareTo(new BigDecimal("2")) < 0, "below term");
        assertTrue(positive.modifiedDuration().compareTo(positive.macaulayDuration()) < 0, "y>0");
        assertEquals(0, zeroYield.modifiedDuration().compareTo(zeroYield.macaulayDuration()));
        assertTrue(negative.modifiedDuration().compareTo(negative.macaulayDuration()) > 0, "y<0");
        assertTrue(positive.convexity().signum() > 0, "convexity");
        assertTrue(positive.dv01Per100().signum() > 0, "dv01");
    }

    @Test
    void zeroCouponMacaulayEqualsTimeToMaturity() {
        RiskReport r = report(RiskBonds.zero("2031-01-01", "2026-07-01"), "0.08", SEMI);
        near("4.5", r.macaulayDuration(), "1E-25");
    }

    @Test
    void longerMaturityAndLowerCouponMeanLongerDuration() {
        BigDecimal base = tenor("2031-01-01", "0.085");
        assertTrue(tenor("2041-01-01", "0.085").compareTo(base) > 0, "maturity");
        assertTrue(tenor("2031-01-01", "0.03").compareTo(base) > 0, "coupon");
    }

    private static BigDecimal tenor(String maturity, String coupon) {
        return report(RiskBonds.of("2026-01-01", maturity, CouponFrequency.SEMIANNUAL, coupon,
                DayCountConvention.ACT_ACT_ICMA, "2026-01-01"), "0.09", SEMI).macaulayDuration();
    }

    @Test
    void undiscountedLastPaymentHasNoYieldRisk() {
        RiskReport r = report(RiskBonds.of("2027-02-28", "2027-08-31",
                CouponFrequency.SEMIANNUAL, "0.085", DayCountConvention.THIRTY_E_360,
                "2027-08-30"), "0.09", SEMI);
        assertEquals(0, r.macaulayDuration().signum());
        assertEquals(0, r.convexity().signum());
        assertEquals(0, r.dv01Per100().signum());
    }

    @Test
    void notionalScalesOnlyAmounts() {
        SettlementPosition p = RiskBonds.semi(DayCountConvention.ACT_360, "2026-12-04");
        YieldInput y = YieldInput.of("0.09", SEMI);
        RiskReport one = RiskCalculator.analyze(p, y);
        RiskReport many = RiskCalculator.analyze(p, y, new BigDecimal("1000000"));
        assertEquals(one.modifiedDuration(), many.modifiedDuration());
        assertEquals(one.dv01Per100(), many.dv01Per100());
        near(many.dv01Per100().multiply(new BigDecimal("10000")).toPlainString(),
                many.dv01Amount(), "1E-25");
    }

    @Test
    void repeatedAnalysisIsIdentical() {
        SettlementPosition p = RiskBonds.semi(DayCountConvention.ACT_365F, "2026-12-04");
        assertEquals(report(p, "0.09", SEMI), report(p, "0.09", SEMI));
    }

    @Test
    void pricingFailuresAreNotSwallowed() {
        SettlementPosition p = RiskBonds.zero("2056-01-01", "2026-01-01");
        assertThrows(com.bondsphere.pricing.PricingException.class,
                () -> report(p, "10", ANNUAL));
    }
}
