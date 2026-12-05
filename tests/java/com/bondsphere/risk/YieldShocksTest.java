package com.bondsphere.risk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.PricingException;
import com.bondsphere.pricing.YieldInput;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class YieldShocksTest {

    private static RiskReport base() {
        return RiskCalculator.analyze(
                RiskBonds.semi(DayCountConvention.ACT_ACT_ICMA, "2026-12-04"),
                YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL));
    }

    private static ShockResult shock(String basisPoints) {
        return YieldShocks.apply(base(), new BigDecimal(basisPoints));
    }

    private static BigDecimal gap(BigDecimal estimate, ShockResult result) {
        return estimate.subtract(result.changePer100()).abs();
    }

    @Test
    void zeroShockChangesNothing() {
        ShockResult r = shock("0");
        assertEquals(0, r.changePer100().signum());
        assertEquals(0, r.changeAmount().signum());
        assertEquals(base().valuation(), r.shocked());
    }

    /** 2 year 10% annual bond from 10% to 11%: 10/1.11 + 110/1.11^2 - 100. */
    @Test
    void handShock() {
        RiskReport r = RiskCalculator.analyze(RiskBonds.annual("0.10"),
                YieldInput.of("0.10", CompoundingFrequency.ANNUAL));
        ShockResult up = YieldShocks.apply(r, new BigDecimal("100"));
        BigDecimal expected = new BigDecimal("-1.71252333414495576657");
        assertTrue(up.changePer100().subtract(expected).abs()
                .compareTo(new BigDecimal("1E-18")) < 0, up.changePer100().toPlainString());
    }

    @Test
    void ratesUpLowersPriceAndRatesDownRaisesItByMore() {
        ShockResult up = shock("200");
        ShockResult down = shock("-200");
        assertTrue(up.changePer100().signum() < 0, "up");
        assertTrue(down.changePer100().signum() > 0, "down");
        assertTrue(down.changePer100().compareTo(up.changePer100().negate()) > 0, "convexity");
    }

    @Test
    void convexityImprovesTheEstimate() {
        for (String bp : List.of("-300", "-100", "-10", "10", "100", "300")) {
            ShockResult r = shock(bp);
            assertTrue(gap(r.convexityEstimatePer100(), r)
                    .compareTo(gap(r.durationEstimatePer100(), r)) < 0, bp);
        }
    }

    @Test
    void oneBasisPointMatchesDv01() {
        BigDecimal dv01 = base().dv01Per100();
        BigDecimal central = shock("-1").changePer100().subtract(shock("1").changePer100())
                .multiply(new BigDecimal("0.5"));
        assertTrue(central.subtract(dv01).abs().compareTo(new BigDecimal("1E-8")) < 0,
                "dv01 " + dv01 + " central " + central);
    }

    @Test
    void ladderKeepsOrderAndRepeats() {
        List<BigDecimal> shocks = List.of(
                new BigDecimal("50"), new BigDecimal("-50"), new BigDecimal("0.5"));
        List<ShockResult> first = YieldShocks.ladder(base(), shocks);
        assertEquals(first, YieldShocks.ladder(base(), shocks));
        assertEquals(shocks, first.stream().map(ShockResult::shockBasisPoints).toList());
    }

    @Test
    void invalidShocksAreRejected() {
        for (String bp : List.of("100001", "0.000000001")) {
            assertEquals(RiskException.Reason.INVALID_SHOCK,
                    assertThrows(RiskException.class, () -> shock(bp)).reason());
        }
        assertThrows(RiskException.class, () -> YieldShocks.apply(base(), null));
    }

    @Test
    void shockLeavingTheYieldRangeFails() {
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                assertThrows(PricingException.class, () -> shock("-11000")).reason());
        assertThrows(PricingException.class, () -> YieldShocks.ladder(
                base(), List.of(BigDecimal.ONE, new BigDecimal("99999"))));
    }
}
