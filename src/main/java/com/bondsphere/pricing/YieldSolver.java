package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Yield from a clean price per 100 face: finds y with dirty(y) = clean + accrued, using the same
 * formula as {@link YieldPricer}. Dirty price never rises with yield, so the root is bracketed
 * by the supported yield range [-0.99, 10].
 *
 * <p>Newton-Raphson with the analytic derivative, kept inside the bracket. Bisection replaces
 * any step that would leave the bracket or would not at least halve the previous step. Stops when
 * the step or the bracket is at most 1e-12. Failure to stop within 100 iterations is an error.
 */
public final class YieldSolver {

    public static final BigDecimal TOLERANCE = new BigDecimal("1E-12");
    public static final int MAXIMUM_ITERATIONS = 100;
    public static final int YIELD_SCALE = 10;
    public static final BigDecimal MINIMUM_PRICE = new BigDecimal("1E-8");
    public static final BigDecimal MAXIMUM_PRICE = new BigDecimal("1E12");

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal END_NOISE = new BigDecimal("1E-28");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private YieldSolver() {
    }

    public static YieldSolution solve(SettlementPosition position, BigDecimal cleanPer100,
            CompoundingFrequency compounding, YieldConvention convention) {
        return solve(position, cleanPer100, compounding, convention, MAXIMUM_ITERATIONS);
    }

    static YieldSolution solve(SettlementPosition position, BigDecimal cleanPer100,
            CompoundingFrequency compounding, YieldConvention convention, int maximumIterations) {
        Objects.requireNonNull(position, "position");
        if (compounding == null) {
            throw failure(PricingException.Reason.UNSUPPORTED_COMPOUNDING,
                    "A compounding frequency is required");
        }
        if (convention == null) {
            throw failure(PricingException.Reason.UNSUPPORTED_YIELD,
                    "A supported yield convention is required");
        }
        if (cleanPer100 == null || cleanPer100.compareTo(MINIMUM_PRICE) < 0
                || cleanPer100.compareTo(MAXIMUM_PRICE) > 0) {
            throw failure(PricingException.Reason.INVALID_PRICE,
                    "clean price per 100 must be from " + MINIMUM_PRICE.toPlainString() + " to "
                            + MAXIMUM_PRICE.toPlainString() + ": " + cleanPer100);
        }
        YieldPricer.requireGenuine(position);
        List<YearFraction> exponents =
                YieldPricer.compoundingPeriods(position, compounding, convention);
        if (exponents.stream().allMatch(n -> n.numerator() == 0)) {
            throw failure(PricingException.Reason.YIELD_NOT_DETERMINED,
                    "no remaining payment is discounted on " + position.settlementDate()
                            + ", so the price does not depend on the yield");
        }
        BigDecimal target = cleanPer100.add(position.accruedPer100(), PRECISION);
        Curve curve = new Curve(
                position, exponents, compounding.periodsPerYear(), convention, target);

        BigDecimal low = YieldInput.MINIMUM;
        BigDecimal high = YieldInput.MAXIMUM;
        // A target within arithmetic noise of an end of the range is that end.
        BigDecimal noise = target.abs().multiply(END_NOISE);
        int atLow = sign(curve.at(low).error(), noise);
        int atHigh = sign(curve.at(high).error(), noise);
        if (atLow < 0 || atHigh > 0) {
            throw failure(PricingException.Reason.NO_YIELD_IN_RANGE,
                    "clean price " + cleanPer100 + " needs a yield outside " + low + " to "
                            + high);
        }
        if (atLow == 0 || atHigh == 0) {
            return solution(position, cleanPer100, atLow == 0 ? low : high,
                    compounding, convention, 0, 0);
        }

        BigDecimal guess = position.schedule().terms().couponRate();
        BigDecimal previousStep = high.subtract(low);
        int bisections = 0;
        for (int iteration = 1; iteration <= maximumIterations; iteration++) {
            Point point = curve.at(guess);
            int sign = point.error().signum();
            if (sign == 0) {
                return solution(position, cleanPer100, guess, compounding, convention,
                        iteration, bisections);
            }
            // Price too high means the yield is too low.
            if (sign > 0) {
                low = guess;
            } else {
                high = guess;
            }
            BigDecimal next = null;
            if (point.slope().signum() != 0) {
                BigDecimal newton = guess.subtract(
                        point.error().divide(point.slope(), PRECISION), PRECISION);
                BigDecimal step = newton.subtract(guess).abs();
                if (step.compareTo(TOLERANCE) <= 0) {
                    BigDecimal answer = newton.max(low).min(high);
                    return solution(position, cleanPer100, answer, compounding, convention,
                            iteration, bisections);
                }
                if (newton.compareTo(low) > 0 && newton.compareTo(high) < 0
                        && step.multiply(TWO).compareTo(previousStep) <= 0) {
                    next = newton;
                }
            }
            if (next == null) {
                next = low.add(high).divide(TWO, PRECISION);
                bisections++;
            }
            previousStep = next.subtract(guess).abs();
            if (high.subtract(low).compareTo(TOLERANCE) <= 0) {
                return solution(position, cleanPer100, next, compounding, convention,
                        iteration, bisections);
            }
            guess = next;
        }
        throw failure(PricingException.Reason.YIELD_NOT_CONVERGED,
                "no convergence in " + maximumIterations + " iterations for clean price "
                        + cleanPer100);
    }

    private static int sign(BigDecimal value, BigDecimal noise) {
        return value.abs().compareTo(noise) <= 0 ? 0 : value.signum();
    }

    private static YieldSolution solution(SettlementPosition position, BigDecimal clean,
            BigDecimal yield, CompoundingFrequency compounding, YieldConvention convention,
            int iterations, int bisections) {
        YieldInput rounded = new YieldInput(
                yield.setScale(YIELD_SCALE, RoundingMode.HALF_EVEN), compounding, convention);
        return new YieldSolution(
                clean, iterations, bisections, YieldPricer.price(position, rounded));
    }

    private static PricingException failure(PricingException.Reason reason, String message) {
        return new PricingException(reason, message);
    }

    /** @param error dirty per 100 minus target; slope is d(dirty per 100)/dy */
    private record Point(BigDecimal error, BigDecimal slope) {
    }

    private record Curve(SettlementPosition position, List<YearFraction> exponents,
            int periodsPerYear, YieldConvention convention, BigDecimal target) {

        Point at(BigDecimal yield) {
            BigDecimal face = position.faceValue();
            if (YieldPricer.isSimpleLastPeriod(position, convention, exponents)) {
                YearFraction n = exponents.get(0);
                BigDecimal factor = DecimalMath.simpleDiscountFactor(yield, periodsPerYear, n);
                BigDecimal discounted =
                        position.remainingFlows().get(0).totalAmount().multiply(factor);
                BigDecimal price = discounted.multiply(HUNDRED).divide(face, PRECISION);
                BigDecimal years = n.toBigDecimal(PRECISION)
                        .divide(BigDecimal.valueOf(periodsPerYear), PRECISION);
                BigDecimal simpleBase =
                        BigDecimal.ONE.add(yield.multiply(years, PRECISION), PRECISION);
                BigDecimal slope = price.multiply(years, PRECISION).negate()
                        .divide(simpleBase, PRECISION);
                return new Point(price.subtract(target, PRECISION), slope);
            }
            DecimalMath.Discounter discounter =
                    new DecimalMath.Discounter(yield, periodsPerYear);
            List<BigDecimal> factors = discounter.factors(exponents);
            BigDecimal value = BigDecimal.ZERO;
            BigDecimal weighted = BigDecimal.ZERO;
            for (int i = 0; i < exponents.size(); i++) {
                YearFraction n = exponents.get(i);
                BigDecimal discounted = position.remainingFlows().get(i).totalAmount()
                        .multiply(factors.get(i));
                value = value.add(discounted);
                weighted = weighted.add(
                        discounted.multiply(n.toBigDecimal(PRECISION), PRECISION));
            }
            BigDecimal price = value.multiply(HUNDRED).divide(face, PRECISION);
            // dP/dy = -sum(n x PV) / (m x (1 + y/m))
            BigDecimal slope = weighted.multiply(HUNDRED).negate().divide(
                    face.multiply(BigDecimal.valueOf(periodsPerYear))
                            .multiply(discounter.base()), PRECISION);
            return new Point(price.subtract(target, PRECISION), slope);
        }
    }
}
