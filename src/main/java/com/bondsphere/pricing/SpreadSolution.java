package com.bondsphere.pricing;

import com.bondsphere.marketdata.Spread;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Z-spread solution from a clean price per 100 face against a zero curve.
 *
 * @param targetCleanPer100 caller's clean price per 100 face
 * @param spread solved constant spread rounded half-even to {@link YieldSolver#YIELD_SCALE} places
 * @param valuation curve valuation repriced at {@code spread}
 */
public record SpreadSolution(
        BigDecimal targetCleanPer100,
        int iterations,
        int bisectionSteps,
        Spread spread,
        CurveValuation valuation) {

    public SpreadSolution {
        Objects.requireNonNull(targetCleanPer100, "targetCleanPer100");
        Objects.requireNonNull(spread, "spread");
        Objects.requireNonNull(valuation, "valuation");
        if (iterations < 0 || bisectionSteps < 0 || bisectionSteps > iterations) {
            throw new IllegalArgumentException("invalid solver counts");
        }
    }
}
