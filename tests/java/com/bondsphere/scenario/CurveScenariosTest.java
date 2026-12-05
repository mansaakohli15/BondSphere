package com.bondsphere.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.marketdata.MarketDataException;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CurveScenariosTest {

    private static CurveValuation base() {
        return CurvePricer.price(CurveBonds.bond("2026-01-01", "2031-01-01",
                CouponFrequency.SEMIANNUAL, "0.085", BusinessDayConvention.UNADJUSTED,
                "2026-12-04"), CurveBonds.reference(), Spread.ofBasisPoints("50"));
    }

    private static ParallelShift parallel(String bp) {
        return new ParallelShift(new BigDecimal(bp));
    }

    private static CurveTwist twist(String shortEnd, String longEnd) {
        return new CurveTwist(new BigDecimal(shortEnd), new BigDecimal(longEnd));
    }

    private static BigDecimal rate(ZeroCurve curve, int point) {
        return curve.points().get(point).zeroRate();
    }

    @Test
    void parallelShiftMovesEveryPointAndLeavesTheBaseAlone() {
        ZeroCurve curve = CurveBonds.reference();
        ZeroCurve up = parallel("25").applyTo(curve);
        for (int i = 0; i < 4; i++) {
            assertEquals(0, rate(up, i).subtract(rate(curve, i))
                    .compareTo(new BigDecimal("0.0025")));
        }
        assertEquals(CurveBonds.reference(), curve);
    }

    @Test
    void twistMovesTheEndsByTheGivenAmountsAndInterpolatesInTime() {
        ZeroCurve curve = CurveBonds.reference();
        ZeroCurve steep = twist("-25", "25").applyTo(curve);
        assertEquals(0, rate(steep, 0).compareTo(new BigDecimal("0.0625")));
        assertEquals(0, rate(steep, 3).compareTo(new BigDecimal("0.0775")));
        assertTrue(rate(steep, 1).compareTo(rate(curve, 1)) < 0, "short side down");
    }

    @Test
    void equalEndsMakeATwistAParallelShift() {
        assertEquals(parallel("40").applyTo(CurveBonds.reference()),
                twist("40", "40").applyTo(CurveBonds.reference()));
    }

    @Test
    void pricesMoveAgainstRates() {
        CurveValuation base = base();
        ScenarioResult up = CurveScenarios.apply(base, parallel("100"));
        ScenarioResult down = CurveScenarios.apply(base, parallel("-100"));
        assertTrue(up.changePer100().signum() < 0, "up");
        assertTrue(down.changePer100().compareTo(up.changePer100().negate()) > 0, "convex");
        assertEquals(0, CurveScenarios.apply(base, parallel("0")).changePer100().signum());
        assertEquals(base.spread(), up.shocked().spread());
    }

    @Test
    void steepenerOnTheLongEndLowersTheLongBond() {
        assertTrue(CurveScenarios.apply(base(), twist("0", "100")).changePer100().signum() < 0,
                "long end up");
    }

    @Test
    void curveRiskIsPositiveAndConsistent() {
        CurveRisk risk = CurveRisk.of(base());
        assertTrue(risk.effectiveDuration().compareTo(new BigDecimal("2")) > 0
                && risk.effectiveDuration().compareTo(new BigDecimal("4.1")) < 0,
                "duration " + risk.effectiveDuration());
        assertTrue(risk.effectiveConvexity().signum() > 0, "convexity");
        BigDecimal tenBp = CurveScenarios.apply(base(), parallel("-10")).changePer100()
                .subtract(CurveScenarios.apply(base(), parallel("10")).changePer100())
                .divide(new BigDecimal("20"));
        assertTrue(tenBp.subtract(risk.dv01Per100()).abs()
                .compareTo(new BigDecimal("0.000001")) < 0, "dv01 " + risk.dv01Per100());
        assertEquals(risk, CurveRisk.of(base()));
    }

    /** One payment 730 days out: effective duration of (1+r)^-2 is about 2/(1+r). */
    @Test
    void zeroCouponCurveDurationMatchesTheClosedForm() {
        CurveValuation v = CurvePricer.price(CurveBonds.bond("2026-01-01", "2028-01-01",
                CouponFrequency.ZERO, "0", BusinessDayConvention.UNADJUSTED, "2026-01-01"),
                CurveBonds.annual("0.05", "0.05"), Spread.NONE);
        BigDecimal expected = new BigDecimal("1.904761904761904762");
        assertTrue(CurveRisk.of(v).effectiveDuration().subtract(expected).abs()
                .compareTo(new BigDecimal("0.000001")) < 0, "duration");
    }

    @Test
    void invalidAndOutOfRangeShocksFail() {
        assertThrows(ScenarioException.class, () -> parallel("100001"));
        assertThrows(ScenarioException.class, () -> twist("0", "0.000000001"));
        assertThrows(ScenarioException.class, () -> new ParallelShift(null));
        assertThrows(MarketDataException.class, () -> CurveScenarios.ladder(
                base(), List.of(parallel("1"), parallel("-20000"))));
    }
}
