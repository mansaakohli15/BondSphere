package com.bondsphere.pricing;

import com.bondsphere.marketdata.ZeroRate;
import com.bondsphere.schedule.CashFlow;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * One payment valued on a curve.
 *
 * @param zeroRate the curve reading at the payment date, before spread
 * @param discountFactor from the payment date back to settlement
 */
public record CurveFlow(
        CashFlow flow,
        ZeroRate zeroRate,
        BigDecimal discountFactor,
        BigDecimal amount,
        BigDecimal presentValue,
        BigDecimal presentValuePer100) {

    public CurveFlow {
        Objects.requireNonNull(flow, "flow");
        Objects.requireNonNull(zeroRate, "zeroRate");
        Objects.requireNonNull(discountFactor, "discountFactor");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(presentValue, "presentValue");
        Objects.requireNonNull(presentValuePer100, "presentValuePer100");
    }
}
