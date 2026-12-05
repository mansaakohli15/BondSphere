package com.bondsphere.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.CurveSnapshot;
import com.bondsphere.marketdata.DataOrigin;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.MarketDataException;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.StalenessPolicy;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.CurveDiscounting;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.PricingException;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.SnapshotValuation;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CurvePricingTest {

    private static void near(String expected, BigDecimal actual, String tolerance) {
        assertTrue(actual.subtract(new BigDecimal(expected)).abs()
                .compareTo(new BigDecimal(tolerance)) <= 0,
                "expected " + expected + " got " + actual.toPlainString());
    }

    /** 10/1.08 + 110/1.1^2 */
    @Test
    void handPriceOnATwoPointCurve() {
        CurveValuation v = CurvePricer.price(
                CurveBonds.twoYear(), CurveBonds.annual("0.08", "0.10"), Spread.NONE);
        near("100.1683501683501683501683501683", v.dirtyAmount(), "1E-24");
    }

    /** A 200 bp spread on 8% and 8% gives a flat 10%, so the 10% bond is at par. */
    @Test
    void spreadIsAddedToTheZeroRate() {
        CurveValuation v = CurvePricer.price(CurveBonds.twoYear(),
                CurveBonds.annual("0.08", "0.08"), Spread.ofBasisPoints("200"));
        near("100", v.dirtyAmount(), "1E-28");
    }

    @Test
    void discountFactorsFollowTheCurveCompounding() {
        LocalDate asOf = LocalDate.parse("2026-01-01");
        LocalDate twoYears = LocalDate.parse("2028-01-01");
        for (CurveCompounding c : CurveCompounding.values()) {
            ZeroCurve curve = new ZeroCurve(asOf, DayCountConvention.ACT_365F, c,
                    Extrapolation.FLAT_ENDS, List.of(CurvePoint.atTenor(asOf, "1Y", "0.05"),
                            CurvePoint.atTenor(asOf, "3Y", "0.05")));
            BigDecimal factor = CurveDiscounting.discountFactor(curve, Spread.NONE, twoYears);
            BigDecimal expected = c == CurveCompounding.CONTINUOUS
                    ? new BigDecimal("0.9048374180359595731642490594")
                    : BigDecimal.ONE.divide(BigDecimal.ONE.add(new BigDecimal("0.05")
                            .divide(BigDecimal.valueOf(c.periodsPerYear()), MathContext.DECIMAL128))
                            .pow(2 * c.periodsPerYear()), MathContext.DECIMAL128);
            near(expected.toPlainString(), factor, "1E-27");
            assertEquals(BigDecimal.ONE, CurveDiscounting.discountFactor(curve, Spread.NONE, asOf));
        }
    }

    @Test
    void agreesWithQuantLib() {
        near("107.707171274546", CurvePricer.price(CurveBonds.bond("2026-01-01", "2031-01-01",
                CouponFrequency.SEMIANNUAL, "0.085", BusinessDayConvention.UNADJUSTED,
                "2026-12-04"), CurveBonds.reference(), Spread.NONE).dirtyAmount(), "1E-9");
        near("101.015084393743", CurvePricer.price(CurveBonds.bond("2025-03-15", "2035-03-15",
                CouponFrequency.ANNUAL, "0.07", BusinessDayConvention.UNADJUSTED,
                "2026-12-04"), CurveBonds.reference(), Spread.NONE).dirtyAmount(), "1E-9");
    }

    @Test
    void settlementAfterAsOfIsDiscountedBackToSettlement() {
        SettlementPosition later = CurveBonds.bond("2026-01-01", "2031-01-01",
                CouponFrequency.SEMIANNUAL, "0.085", BusinessDayConvention.UNADJUSTED,
                "2027-08-02");
        CurveValuation v = CurvePricer.price(later, CurveBonds.reference(), Spread.NONE);
        BigDecimal atSettlement = CurveDiscounting.discountFactor(
                CurveBonds.reference(), Spread.NONE, later.settlementDate());
        BigDecimal fromAsOf = CurveDiscounting.discountFactor(CurveBonds.reference(),
                Spread.NONE, v.flows().get(0).flow().paymentDate());
        near(fromAsOf.divide(atSettlement, MathContext.DECIMAL128).toPlainString(),
                v.flows().get(0).discountFactor(), "1E-30");
        assertEquals(v.dirtyAmount(), v.flows().stream().map(f -> f.presentValue())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void paymentsAreDiscountedFromAdjustedDates() {
        // The contractual coupon date 2026-05-31 is a Sunday.
        SettlementPosition sunday = CurveBonds.bond("2025-11-30", "2026-11-30",
                CouponFrequency.SEMIANNUAL, "0.085", BusinessDayConvention.FOLLOWING,
                "2026-01-05");
        assertEquals(LocalDate.parse("2026-06-01"),
                CurvePricer.price(sunday, CurveBonds.annualFrom("2026-01-05"), Spread.NONE)
                        .flows().get(0).zeroRate().date());
    }

    @Test
    void flowsBeyondTheCurveFailWithoutExtrapolation() {
        SettlementPosition longBond = CurveBonds.bond("2026-01-01", "2031-01-01",
                CouponFrequency.ANNUAL, "0.07", BusinessDayConvention.UNADJUSTED, "2026-01-01");
        assertEquals(MarketDataException.Reason.OUTSIDE_CURVE, assertThrows(
                MarketDataException.class, () -> CurvePricer.price(
                        longBond, CurveBonds.annual("0.05", "0.05"), Spread.NONE)).reason());
    }

    @Test
    void settlementBeforeAsOfFails() {
        assertEquals(MarketDataException.Reason.BEFORE_AS_OF, assertThrows(
                MarketDataException.class, () -> CurvePricer.price(
                        CurveBonds.twoYear(), CurveBonds.reference(), Spread.NONE)).reason());
    }

    @Test
    void spreadThatLeavesTheRateRangeFails() {
        assertThrows(PricingException.class, () -> CurvePricer.price(CurveBonds.twoYear(),
                CurveBonds.annual("-0.5", "-0.5"), new Spread(new BigDecimal("-0.6"))));
    }

    @Test
    void snapshotPricingChecksAgeAndKeepsTheLabel() {
        CurveSnapshot snapshot = new CurveSnapshot("SYNTHETIC-T1", "T", DataOrigin.SYNTHETIC,
                "test", Instant.parse("2026-01-01T10:00:00Z"),
                CurveBonds.annual("0.08", "0.10"));
        StalenessPolicy policy = new StalenessPolicy(Duration.ofHours(1));
        SettlementPosition p = CurveBonds.twoYear();
        SnapshotValuation v = CurvePricer.priceFromSnapshot(p, snapshot, Spread.NONE,
                p.faceValue(), Instant.parse("2026-01-01T10:30:00Z"), policy);
        assertEquals("SYNTHETIC-T1", v.snapshot().snapshotId());
        assertEquals(v, CurvePricer.priceFromSnapshot(p, snapshot, Spread.NONE,
                p.faceValue(), Instant.parse("2026-01-01T10:30:00Z"), policy));
        assertEquals(MarketDataException.Reason.STALE_DATA, assertThrows(
                MarketDataException.class, () -> CurvePricer.priceFromSnapshot(p, snapshot,
                        Spread.NONE, p.faceValue(), Instant.parse("2026-01-02T10:00:00Z"),
                        policy)).reason());
    }
}
