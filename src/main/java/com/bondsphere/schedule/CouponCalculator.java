package com.bondsphere.schedule;

import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

/** Amount of one regular coupon. One division per amount, at DECIMAL128. */
final class CouponCalculator {

    static final MathContext PRECISION = MathContext.DECIMAL128;

    private CouponCalculator() {
    }

    static BigDecimal regularCoupon(BondTerms terms, YearFraction fraction) {
        Objects.requireNonNull(fraction, "fraction");
        BigDecimal annual = terms.faceValue().multiply(terms.couponRate());
        return switch (terms.dayCount()) {
            case ACT_ACT_ICMA, THIRTY_360_US_BOND, THIRTY_360_US_SIFMA, THIRTY_E_360 -> annual.divide(
                    BigDecimal.valueOf(terms.couponFrequency().paymentsPerYear()), PRECISION);
            case ACT_360, ACT_365F -> annual.multiply(BigDecimal.valueOf(fraction.numerator()))
                    .divide(BigDecimal.valueOf(fraction.denominator()), PRECISION);
        };
    }
}
