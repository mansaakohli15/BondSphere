package com.bondsphere.pricing;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Result of pricing a bond from a yield. The three amounts are for the notional and are not
 * rounded to currency; dirtyAmount is the exact sum of the flows' present values and equals
 * cleanAmount + accruedAmount. pricePer100 holds the quoted prices at 8 decimals.
 */
public record BondValuation(
        SettlementPosition position,
        YieldInput yieldInput,
        BigDecimal notional,
        List<DiscountedFlow> flows,
        BigDecimal dirtyAmount,
        BigDecimal accruedAmount,
        BigDecimal cleanAmount,
        PriceBreakdown pricePer100) {

    public BondValuation {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(yieldInput, "yieldInput");
        Objects.requireNonNull(notional, "notional");
        Objects.requireNonNull(dirtyAmount, "dirtyAmount");
        Objects.requireNonNull(accruedAmount, "accruedAmount");
        Objects.requireNonNull(cleanAmount, "cleanAmount");
        Objects.requireNonNull(pricePer100, "pricePer100");
        flows = List.copyOf(flows);
        BigDecimal sum = flows.stream().map(DiscountedFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(dirtyAmount) != 0
                || cleanAmount.add(accruedAmount).compareTo(dirtyAmount) != 0) {
            throw new IllegalArgumentException(
                    "dirty must equal the sum of present values and clean plus accrued");
        }
    }
}
