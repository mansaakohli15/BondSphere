package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import com.bondsphere.schedule.CashFlow;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * One payment's contribution to a valuation. Nothing here is rounded below DECIMAL128.
 *
 * @param flow the contractual payment, in amounts for the bond's face value
 * @param compoundingPeriods exact exponent n in (1 + y/m)^-n
 * @param amount coupon plus principal, scaled to the notional
 * @param presentValue discounted amount for the notional
 * @param presentValuePer100 discounted amount per 100 face
 */
public record DiscountedFlow(
        CashFlow flow,
        YearFraction compoundingPeriods,
        BigDecimal discountFactor,
        BigDecimal amount,
        BigDecimal presentValue,
        BigDecimal presentValuePer100) {

    public DiscountedFlow {
        Objects.requireNonNull(flow, "flow");
        Objects.requireNonNull(compoundingPeriods, "compoundingPeriods");
        Objects.requireNonNull(discountFactor, "discountFactor");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(presentValue, "presentValue");
        Objects.requireNonNull(presentValuePer100, "presentValuePer100");
    }
}
