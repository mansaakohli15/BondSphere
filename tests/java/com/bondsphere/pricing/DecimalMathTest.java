package com.bondsphere.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.math.MathContext;
import org.junit.jupiter.api.Test;

/** Reference digits come from Python's decimal module at 45 digits. */
class DecimalMathTest {

    private static void close(String expected, BigDecimal actual) {
        BigDecimal reference = new BigDecimal(expected);
        BigDecimal error = actual.subtract(reference).abs()
                .divide(reference, MathContext.DECIMAL128);
        assertTrue(error.compareTo(new BigDecimal("1E-32")) < 0, "error " + error);
    }

    private static BigDecimal factor(String yield, int m, long numerator, long denominator) {
        return DecimalMath.discountFactor(
                new BigDecimal(yield), m, new YearFraction(numerator, denominator));
    }

    @Test
    void fractionalPowersMatchReferenceDigits() {
        close("0.993324161389571549301380438195253107731306142", factor("0.09", 2, 7, 46));
        close("0.945003104076458432413247208658702514937458626", factor("0.07", 1, 153, 183));
        close("100000", factor("-0.99", 1, 5, 2));
        close("3.12904442232737797247682796238021205419896759E-313", factor("10", 1, 3601, 12));
        close("0.999999966666668888888716049397119340315500797", factor("0.0000001", 1, 1, 3));
    }

    @Test
    void zeroYieldAndZeroTimeGiveOne() {
        assertEquals(0, factor("0", 2, 7, 46).compareTo(BigDecimal.ONE));
        assertEquals(0, factor("0.09", 2, 0, 1).compareTo(BigDecimal.ONE));
    }

    @Test
    void halfPeriodSquaredEqualsOnePeriod() {
        BigDecimal half = factor("0.09", 1, 1, 2);
        close(factor("0.09", 1, 1, 1).toString(), half.multiply(half));
    }

    @Test
    void limitsFailLoudly() {
        assertEquals(PricingException.Reason.NUMERICAL_FAILURE, assertThrows(
                PricingException.class,
                () -> DecimalMath.exp(new BigDecimal("0.4"), 3)).reason());
        assertEquals(PricingException.Reason.NUMERICAL_FAILURE, assertThrows(
                PricingException.class,
                () -> DecimalMath.exp(new BigDecimal("10001"), 500)).reason());
        assertEquals(PricingException.Reason.NON_POSITIVE_BASE, assertThrows(
                PricingException.class,
                () -> DecimalMath.ln(BigDecimal.ZERO)).reason());
    }
}
