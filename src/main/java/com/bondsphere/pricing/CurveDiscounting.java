package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.marketdata.ZeroRate;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Discount factor from a curve's as-of date: (1 + (r+s)/m)^(-m t) for periodic compounding,
 * exp(-(r+s) t) for continuous. The factor for the as-of date itself is 1.
 */
public final class CurveDiscounting {

    private static final MathContext WORK = new MathContext(50);

    private CurveDiscounting() {
    }

    public static BigDecimal discountFactor(ZeroCurve curve, Spread spread, LocalDate date) {
        Objects.requireNonNull(curve, "curve");
        Objects.requireNonNull(spread, "spread");
        if (curve.asOf().equals(date)) {
            return BigDecimal.ONE;
        }
        return factor(curve.compounding(), spread, curve.zeroRate(date));
    }

    static BigDecimal factor(CurveCompounding compounding, Spread spread, ZeroRate zero) {
        BigDecimal rate = zero.rate().add(spread.rate());
        if (rate.compareTo(ZeroCurve.MINIMUM_RATE) < 0
                || rate.compareTo(ZeroCurve.MAXIMUM_RATE) > 0) {
            throw new PricingException(PricingException.Reason.UNSUPPORTED_YIELD,
                    "zero rate plus spread " + rate + " at " + zero.date()
                            + " is outside -0.99 to 10");
        }
        YearFraction t = zero.time();
        int m = compounding.periodsPerYear();
        if (m == 0) {
            BigDecimal exponent = rate.multiply(BigDecimal.valueOf(t.numerator()))
                    .divide(BigDecimal.valueOf(t.denominator()), WORK).negate();
            return DecimalMath.exp(exponent, DecimalMath.MAXIMUM_TERMS)
                    .round(MathContext.DECIMAL128);
        }
        return DecimalMath.discountFactor(rate, m,
                new YearFraction(Math.multiplyExact(t.numerator(), (long) m), t.denominator()));
    }
}
