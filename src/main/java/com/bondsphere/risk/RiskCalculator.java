package com.bondsphere.risk;

import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.DiscountedFlow;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

/**
 * Analytic duration, convexity and DV01 from the pricing engine's own cash-flow breakdown. With
 * n_i compounding periods, m periods a year, PV_i per 100 and P their sum:
 *
 * <pre>
 * Macaulay  = sum(n_i/m x PV_i) / P
 * Modified  = Macaulay / (1 + y/m)
 * Convexity = sum(n_i (n_i + 1) x PV_i) / (P x m^2 x (1 + y/m)^2)
 * DV01      = Modified x P x 0.0001
 * </pre>
 *
 * Inputs are priced here, so a report cannot be built from a hand-made valuation. Stateless.
 */
public final class RiskCalculator {

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal ONE_BASIS_POINT = new BigDecimal("0.0001");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private RiskCalculator() {
    }

    public static RiskReport analyze(SettlementPosition position, YieldInput yieldInput) {
        Objects.requireNonNull(position, "position");
        return analyze(position, yieldInput, position.faceValue());
    }

    public static RiskReport analyze(
            SettlementPosition position, YieldInput yieldInput, BigDecimal notional) {
        BondValuation valuation = YieldPricer.price(position, yieldInput, notional);
        BigDecimal m = BigDecimal.valueOf(yieldInput.compounding().periodsPerYear());
        if (yieldInput.convention() == YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD
                && valuation.flows().size() == 1
                && (position.schedule().terms().couponFrequency()
                        != com.bondsphere.domain.CouponFrequency.ZERO
                        || valuation.flows().get(0).compoundingPeriods().numerator()
                                <= valuation.flows().get(0).compoundingPeriods().denominator())) {
            DiscountedFlow flow = valuation.flows().get(0);
            BigDecimal price = flow.presentValuePer100();
            BigDecimal years = flow.compoundingPeriods().toBigDecimal(PRECISION)
                    .divide(m, PRECISION);
            BigDecimal simpleBase = BigDecimal.ONE.add(
                    yieldInput.annualYield().multiply(years, PRECISION), PRECISION);
            BigDecimal modified = years.divide(simpleBase, PRECISION);
            BigDecimal convexity = BigDecimal.valueOf(2)
                    .multiply(years.multiply(years, PRECISION), PRECISION)
                    .divide(simpleBase.multiply(simpleBase, PRECISION), PRECISION);
            BigDecimal dv01Per100 = modified.multiply(price).multiply(ONE_BASIS_POINT)
                    .round(PRECISION);
            BigDecimal dv01Amount = dv01Per100.multiply(notional).divide(HUNDRED, PRECISION);
            return new RiskReport(valuation, years, modified, convexity, dv01Per100, dv01Amount);
        }
        BigDecimal base = BigDecimal.ONE.add(
                yieldInput.annualYield().divide(m, PRECISION), PRECISION);

        BigDecimal price = BigDecimal.ZERO;
        BigDecimal first = BigDecimal.ZERO;
        BigDecimal second = BigDecimal.ZERO;
        for (DiscountedFlow flow : valuation.flows()) {
            BigDecimal n = flow.compoundingPeriods().toBigDecimal(PRECISION);
            BigDecimal pv = flow.presentValuePer100();
            price = price.add(pv, PRECISION);
            first = first.add(n.multiply(pv, PRECISION), PRECISION);
            second = second.add(
                    n.multiply(n.add(BigDecimal.ONE), PRECISION).multiply(pv, PRECISION),
                    PRECISION);
        }
        BigDecimal macaulay = first.divide(price.multiply(m), PRECISION);
        BigDecimal modified = macaulay.divide(base, PRECISION);
        BigDecimal convexity = second.divide(
                price.multiply(m.multiply(m)).multiply(base.multiply(base)), PRECISION);
        BigDecimal dv01Per100 = modified.multiply(price).multiply(ONE_BASIS_POINT)
                .round(PRECISION);
        BigDecimal dv01Amount = dv01Per100.multiply(notional).divide(HUNDRED, PRECISION);
        return new RiskReport(valuation, macaulay, modified, convexity, dv01Per100, dv01Amount);
    }
}
