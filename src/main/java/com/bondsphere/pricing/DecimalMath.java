package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Discount factors base^-(n/d) in BigDecimal only. The JDK has no fractional power, so a
 * non-integer exponent is evaluated as exp(-(n/d) x ln(base)).
 *
 * <ul>
 *   <li>ln: take square roots until |x - 1| <= 0.1, then sum 2 x atanh((x-1)/(x+1)) and scale
 *       back by 2 per root.</li>
 *   <li>exp: halve until |z| <= 0.5, sum the Taylor series, then square once per halving.</li>
 * </ul>
 *
 * Intermediate work uses 50 significant digits. A series stops when its next term is below
 * 1e-55 in absolute value. Results are rounded once to DECIMAL128 (34 digits). If a limit is
 * reached a {@link PricingException} is thrown; no partial result is returned.
 */
final class DecimalMath {

    private static final MathContext WORK = new MathContext(50, RoundingMode.HALF_EVEN);
    private static final BigDecimal TOLERANCE = new BigDecimal("1E-55");
    private static final BigDecimal ROOT_TARGET = new BigDecimal("0.1");
    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal MAXIMUM_EXPONENT = BigDecimal.valueOf(10_000);
    private static final int MAXIMUM_ROOTS = 200;
    static final int MAXIMUM_TERMS = 500;

    private DecimalMath() {
    }

    /** (1 + annualYield / periodsPerYear)^-periods. */
    static BigDecimal discountFactor(
            BigDecimal annualYield, int periodsPerYear, YearFraction periods) {
        return new Discounter(annualYield, periodsPerYear).factor(periods);
    }

    /** Simple-interest discount factor 1 / (1 + y * (n / m)). */
    static BigDecimal simpleDiscountFactor(
            BigDecimal annualYield, int periodsPerYear, YearFraction periods) {
        BigDecimal years = BigDecimal.valueOf(periods.numerator())
                .divide(BigDecimal.valueOf(periods.denominator())
                        .multiply(BigDecimal.valueOf(periodsPerYear)), WORK);
        BigDecimal base = BigDecimal.ONE.add(annualYield.multiply(years, WORK), WORK);
        requirePositive(base);
        return BigDecimal.ONE.divide(base, MathContext.DECIMAL128);
    }

    /** Discount factors for one yield; the logarithm of the base is computed at most once. */
    static final class Discounter {

        private final BigDecimal base;
        private BigDecimal logarithm;

        Discounter(BigDecimal annualYield, int periodsPerYear) {
            base = BigDecimal.ONE.add(
                    annualYield.divide(BigDecimal.valueOf(periodsPerYear), WORK), WORK);
            requirePositive(base);
        }

        BigDecimal base() {
            return base;
        }

        BigDecimal factor(YearFraction periods) {
            return factorWork(periods).round(MathContext.DECIMAL128);
        }

        /**
         * Computes all discount factors for a sequence of exponents. When exponents form an
         * arithmetic progression (standard regular coupon periods), computes only the first
         * factor and step factor, then multiplies sequentially at 50-digit working precision.
         */
        List<BigDecimal> factors(List<YearFraction> exponents) {
            int count = exponents.size();
            List<BigDecimal> result = new ArrayList<>(count);
            if (count == 0) {
                return result;
            }
            if (count == 1) {
                result.add(factor(exponents.get(0)));
                return result;
            }
            YearFraction step = constantStep(exponents);
            if (step == null) {
                for (YearFraction periods : exponents) {
                    result.add(factor(periods));
                }
                return result;
            }
            BigDecimal current = factorWork(exponents.get(0));
            BigDecimal stepFactor = factorWork(step);
            result.add(current.round(MathContext.DECIMAL128));
            for (int i = 1; i < count; i++) {
                current = current.multiply(stepFactor, WORK);
                result.add(current.round(MathContext.DECIMAL128));
            }
            return result;
        }

        private BigDecimal factorWork(YearFraction periods) {
            if (periods.denominator() == 1) {
                BigDecimal growth = base.pow(Math.toIntExact(periods.numerator()), WORK);
                return BigDecimal.ONE.divide(growth, WORK);
            }
            if (logarithm == null) {
                logarithm = ln(base);
            }
            BigDecimal exponent = logarithm
                    .multiply(BigDecimal.valueOf(periods.numerator()), WORK)
                    .divide(BigDecimal.valueOf(periods.denominator()), WORK)
                    .negate();
            return exp(exponent, MAXIMUM_TERMS);
        }

        private static YearFraction constantStep(List<YearFraction> exponents) {
            YearFraction first = exponents.get(0);
            YearFraction second = exponents.get(1);
            long diffNum = second.numerator() * first.denominator()
                    - first.numerator() * second.denominator();
            if (diffNum < 0) {
                return null;
            }
            long diffDen = first.denominator() * second.denominator();
            YearFraction step = new YearFraction(diffNum, diffDen);
            for (int i = 2; i < exponents.size(); i++) {
                YearFraction prev = exponents.get(i - 1);
                YearFraction curr = exponents.get(i);
                long num = curr.numerator() * prev.denominator()
                        - prev.numerator() * curr.denominator();
                if (num < 0) {
                    return null;
                }
                long den = prev.denominator() * curr.denominator();
                if (!step.equals(new YearFraction(num, den))) {
                    return null;
                }
            }
            return step;
        }
    }

    static BigDecimal ln(BigDecimal value) {
        requirePositive(value);
        BigDecimal x = value;
        int roots = 0;
        while (x.subtract(BigDecimal.ONE).abs().compareTo(ROOT_TARGET) > 0) {
            if (roots == MAXIMUM_ROOTS) {
                throw failure("logarithm reduction did not converge for " + value);
            }
            x = x.sqrt(WORK);
            roots++;
        }
        BigDecimal t = x.subtract(BigDecimal.ONE).divide(x.add(BigDecimal.ONE), WORK);
        BigDecimal square = t.multiply(t, WORK);
        BigDecimal power = t;
        BigDecimal sum = t;
        for (int n = 3; ; n += 2) {
            power = power.multiply(square, WORK);
            BigDecimal term = power.divide(BigDecimal.valueOf(n), WORK);
            if (term.abs().compareTo(TOLERANCE) < 0) {
                break;
            }
            if (n > 2 * MAXIMUM_TERMS) {
                throw failure("logarithm series did not converge for " + value);
            }
            sum = sum.add(term, WORK);
        }
        return sum.multiply(TWO.pow(roots + 1), WORK);
    }

    static BigDecimal exp(BigDecimal value, int maximumTerms) {
        if (value.abs().compareTo(MAXIMUM_EXPONENT) > 0) {
            throw failure("exponent " + value.round(new MathContext(10)) + " is too large");
        }
        BigDecimal z = value;
        int halvings = 0;
        while (z.abs().compareTo(HALF) > 0) {
            z = z.divide(TWO, WORK);
            halvings++;
        }
        BigDecimal term = BigDecimal.ONE;
        BigDecimal sum = BigDecimal.ONE;
        for (int n = 1; ; n++) {
            term = term.multiply(z, WORK).divide(BigDecimal.valueOf(n), WORK);
            if (term.abs().compareTo(TOLERANCE) < 0) {
                break;
            }
            if (n >= maximumTerms) {
                throw failure("exponential series did not converge in " + maximumTerms
                        + " terms");
            }
            sum = sum.add(term, WORK);
        }
        for (int i = 0; i < halvings; i++) {
            sum = sum.multiply(sum, WORK);
        }
        return sum;
    }

    private static void requirePositive(BigDecimal value) {
        if (value.signum() <= 0) {
            throw new PricingException(PricingException.Reason.NON_POSITIVE_BASE,
                    "discount base must be positive: " + value);
        }
    }

    private static PricingException failure(String message) {
        return new PricingException(PricingException.Reason.NUMERICAL_FAILURE, message);
    }
}
