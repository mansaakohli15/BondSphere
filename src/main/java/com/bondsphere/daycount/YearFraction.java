package com.bondsphere.daycount;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.Objects;

/** An exact year fraction in lowest terms. Division happens only when a decimal is requested. */
public record YearFraction(long numerator, long denominator) {

    public YearFraction {
        if (numerator < 0 || denominator <= 0) {
            throw new IllegalArgumentException(
                    "Need numerator >= 0 and denominator > 0: " + numerator + "/" + denominator);
        }
        long gcd = BigInteger.valueOf(numerator).gcd(BigInteger.valueOf(denominator)).longValue();
        numerator /= gcd;
        denominator /= gcd;
    }

    public BigDecimal toBigDecimal(MathContext context) {
        Objects.requireNonNull(context, "context");
        if (context.getPrecision() == 0) {
            throw new IllegalArgumentException("A finite precision is required");
        }
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), context);
    }
}
