package com.bondsphere.pricing;

import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * A bond valued on a zero curve, as at settlement.
 *
 * @param settlementDiscountFactor from settlement back to the curve's as-of date
 */
public record CurveValuation(
        SettlementPosition position,
        ZeroCurve curve,
        Spread spread,
        BigDecimal notional,
        BigDecimal settlementDiscountFactor,
        List<CurveFlow> flows,
        BigDecimal dirtyAmount,
        BigDecimal accruedAmount,
        BigDecimal cleanAmount,
        PriceBreakdown pricePer100) {

    public CurveValuation {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(curve, "curve");
        Objects.requireNonNull(spread, "spread");
        Objects.requireNonNull(notional, "notional");
        Objects.requireNonNull(settlementDiscountFactor, "settlementDiscountFactor");
        Objects.requireNonNull(dirtyAmount, "dirtyAmount");
        Objects.requireNonNull(accruedAmount, "accruedAmount");
        Objects.requireNonNull(cleanAmount, "cleanAmount");
        Objects.requireNonNull(pricePer100, "pricePer100");
        flows = List.copyOf(flows);
        BigDecimal sum = flows.stream().map(CurveFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(dirtyAmount) != 0
                || cleanAmount.add(accruedAmount).compareTo(dirtyAmount) != 0) {
            throw new IllegalArgumentException(
                    "dirty must equal the sum of present values and clean plus accrued");
        }
    }
}
