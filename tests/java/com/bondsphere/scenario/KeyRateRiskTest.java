package com.bondsphere.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.validation.ValuationInvariantVerifier;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class KeyRateRiskTest {

    @Test
    void keyRateDurationsSumToParallelEffectiveDuration() {
        LocalDate asOf = LocalDate.parse("2026-12-04");
        ZeroCurve curve = new ZeroCurve(asOf, DayCountConvention.ACT_365F,
                CurveCompounding.SEMIANNUAL, Extrapolation.FLAT_ENDS, List.of(
                        CurvePoint.atTenor(asOf, "6M", "0.065"),
                        CurvePoint.atTenor(asOf, "2Y", "0.069"),
                        CurvePoint.atTenor(asOf, "5Y", "0.072"),
                        CurvePoint.atTenor(asOf, "10Y", "0.075")));

        CurveValuation valuation = CurvePricer.price(
                CurveBonds.bond("2026-01-01", "2031-01-01", CouponFrequency.SEMIANNUAL, "0.085",
                        BusinessDayConvention.UNADJUSTED, "2026-12-04"),
                curve, Spread.NONE);
        CurveRisk parallel = CurveRisk.of(valuation);
        KeyRateRisk krd = KeyRateRisk.of(valuation);

        assertEquals(4, krd.points().size());
        ValuationInvariantVerifier.verifyCurveRiskAdditivity(parallel, krd).assertAllPassed();
        assertTrue(krd.points().get(2).effectiveDuration().signum() > 0,
                "5Y bucket should carry positive exposure for a 5Y bond");
        assertEquals(0, krd.points().get(3).effectiveDuration().signum(),
                "10Y bucket beyond bond maturity should have zero KRD");
    }
}
