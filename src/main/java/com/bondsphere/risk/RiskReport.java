package com.bondsphere.risk;

import com.bondsphere.pricing.BondValuation;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Yield risk of one valuation, at DECIMAL128 and not rounded. All measures use the dirty price.
 *
 * @param macaulayDuration present-value weighted time to payment, in years of n/m
 * @param modifiedDuration -(1/P) dP/dy
 * @param convexity (1/P) d2P/dy2
 * @param dv01Per100 modified duration x dirty per 100 x 0.0001; positive for a long holding
 * @param dv01Amount the same for the notional
 */
public record RiskReport(
        BondValuation valuation,
        BigDecimal macaulayDuration,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01Per100,
        BigDecimal dv01Amount) {

    public RiskReport {
        Objects.requireNonNull(valuation, "valuation");
        Objects.requireNonNull(macaulayDuration, "macaulayDuration");
        Objects.requireNonNull(modifiedDuration, "modifiedDuration");
        Objects.requireNonNull(convexity, "convexity");
        Objects.requireNonNull(dv01Per100, "dv01Per100");
        Objects.requireNonNull(dv01Amount, "dv01Amount");
    }
}
