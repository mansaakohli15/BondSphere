package com.bondsphere.scenario;

import com.bondsphere.pricing.CurveValuation;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

/**
 * Sensitivity to a parallel move of the zero curve, by full repricing at +/-1 basis point.
 *
 * @param effectiveDuration (P(-h) - P(+h)) / (2 P h)
 * @param effectiveConvexity (P(-h) + P(+h) - 2P) / (P h^2)
 * @param dv01Per100 (P(-h) - P(+h)) / 2 per 100 face; positive for a long holding
 */
public record CurveRisk(
        BigDecimal effectiveDuration, BigDecimal effectiveConvexity, BigDecimal dv01Per100,
        BigDecimal dv01Amount) {

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal STEP = new BigDecimal("0.0001");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public CurveRisk {
        Objects.requireNonNull(effectiveDuration, "effectiveDuration");
        Objects.requireNonNull(effectiveConvexity, "effectiveConvexity");
        Objects.requireNonNull(dv01Per100, "dv01Per100");
        Objects.requireNonNull(dv01Amount, "dv01Amount");
    }

    public static CurveRisk of(CurveValuation base) {
        ScenarioResult up = CurveScenarios.apply(base, new ParallelShift(BigDecimal.ONE));
        ScenarioResult down =
                CurveScenarios.apply(base, new ParallelShift(BigDecimal.ONE.negate()));
        BigDecimal price = CurveScenarios.per100(base);
        BigDecimal dv01 = down.changePer100().subtract(up.changePer100())
                .divide(TWO, PRECISION);
        BigDecimal duration = dv01.divide(price.multiply(STEP), PRECISION);
        BigDecimal convexity = down.changePer100().add(up.changePer100())
                .divide(price.multiply(STEP).multiply(STEP), PRECISION);
        BigDecimal amount = dv01.multiply(base.notional())
                .divide(BigDecimal.valueOf(100), PRECISION);
        return new CurveRisk(duration, convexity, dv01, amount);
    }
}
