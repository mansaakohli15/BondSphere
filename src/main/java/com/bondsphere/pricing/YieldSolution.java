package com.bondsphere.pricing;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * A converged yield. Instances exist only for successful solves.
 *
 * @param targetCleanPer100 the clean price that was asked for
 * @param iterations price evaluations after the two bracket ends
 * @param bisectionSteps how many of those iterations moved by bisection
 * @param valuation the bond priced at the rounded yield; its yieldInput holds the answer
 */
public record YieldSolution(
        BigDecimal targetCleanPer100, int iterations, int bisectionSteps,
        BondValuation valuation) {

    public YieldSolution {
        Objects.requireNonNull(targetCleanPer100, "targetCleanPer100");
        Objects.requireNonNull(valuation, "valuation");
    }

    /** Annual yield as a decimal, rounded to 10 places. */
    public BigDecimal annualYield() {
        return valuation.yieldInput().annualYield();
    }
}
