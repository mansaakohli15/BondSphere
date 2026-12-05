package com.bondsphere.risk;

import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.DiscountedFlow;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Objects;

/**
 * Parallel yield shocks: the bond's single yield is moved by a number of basis points and the
 * bond is fully repriced. No yield curve is involved. A ladder is all or nothing: if one shock
 * fails, the call fails.
 */
public final class YieldShocks {

    public static final BigDecimal MAXIMUM_BASIS_POINTS = new BigDecimal("100000");
    public static final int MAXIMUM_DECIMALS = 8;

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private YieldShocks() {
    }

    public static ShockResult apply(RiskReport base, BigDecimal basisPoints) {
        Objects.requireNonNull(base, "base");
        if (basisPoints == null || basisPoints.abs().compareTo(MAXIMUM_BASIS_POINTS) > 0
                || basisPoints.stripTrailingZeros().scale() > MAXIMUM_DECIMALS) {
            throw new RiskException(RiskException.Reason.INVALID_SHOCK,
                    "shock must be within +/-" + MAXIMUM_BASIS_POINTS + " basis points with at "
                            + "most " + MAXIMUM_DECIMALS + " decimals: " + basisPoints);
        }
        BondValuation start = base.valuation();
        BigDecimal change = basisPoints.movePointLeft(4);
        YieldInput input = start.yieldInput();
        BondValuation shocked = YieldPricer.price(start.position(),
                new YieldInput(input.annualYield().add(change), input.compounding(),
                        input.convention()),
                start.notional());

        BigDecimal price = per100(start);
        BigDecimal changePer100 = per100(shocked).subtract(price, PRECISION);
        BigDecimal duration = base.modifiedDuration().multiply(price, PRECISION)
                .multiply(change, PRECISION).negate();
        BigDecimal convexity = duration.add(HALF.multiply(base.convexity())
                .multiply(price, PRECISION).multiply(change.multiply(change), PRECISION),
                PRECISION);
        return new ShockResult(basisPoints, shocked, changePer100,
                shocked.dirtyAmount().subtract(start.dirtyAmount(), PRECISION),
                duration, convexity);
    }

    /** Results in the order the shocks were given. */
    public static List<ShockResult> ladder(RiskReport base, List<BigDecimal> basisPoints) {
        Objects.requireNonNull(basisPoints, "basisPoints");
        return basisPoints.stream().map(shock -> apply(base, shock)).toList();
    }

    private static BigDecimal per100(BondValuation valuation) {
        return valuation.flows().stream().map(DiscountedFlow::presentValuePer100)
                .reduce(BigDecimal.ZERO, (a, b) -> a.add(b, PRECISION));
    }
}
