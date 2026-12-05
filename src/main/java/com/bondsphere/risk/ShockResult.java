package com.bondsphere.risk;

import com.bondsphere.pricing.BondValuation;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Effect of one yield shock. Changes are in dirty price: shocked minus base.
 *
 * @param shockBasisPoints positive means yields rise
 * @param shocked full revaluation at the shocked yield
 * @param changePer100 exact change from the two valuations
 * @param changeAmount the same for the notional
 * @param durationEstimatePer100 -Modified x P x dy
 * @param convexityEstimatePer100 duration estimate + 0.5 x Convexity x P x dy^2
 */
public record ShockResult(
        BigDecimal shockBasisPoints,
        BondValuation shocked,
        BigDecimal changePer100,
        BigDecimal changeAmount,
        BigDecimal durationEstimatePer100,
        BigDecimal convexityEstimatePer100) {

    public ShockResult {
        Objects.requireNonNull(shockBasisPoints, "shockBasisPoints");
        Objects.requireNonNull(shocked, "shocked");
        Objects.requireNonNull(changePer100, "changePer100");
        Objects.requireNonNull(changeAmount, "changeAmount");
        Objects.requireNonNull(durationEstimatePer100, "durationEstimatePer100");
        Objects.requireNonNull(convexityEstimatePer100, "convexityEstimatePer100");
    }
}
