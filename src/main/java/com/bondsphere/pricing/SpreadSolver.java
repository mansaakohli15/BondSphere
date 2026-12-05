package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.marketdata.ZeroRate;
import com.bondsphere.schedule.CashFlow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Solves for the constant zero-volatility spread (Z-spread) over a {@link ZeroCurve} that
 * reproduces a target clean price per 100 face. Uses bracketed Newton-Raphson with analytic
 * derivatives and bisection fallback.
 */
public final class SpreadSolver {

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal END_NOISE = new BigDecimal("1E-28");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private SpreadSolver() {
    }

    public static SpreadSolution solve(
            SettlementPosition position, ZeroCurve curve, BigDecimal cleanPer100) {
        return solve(position, curve, cleanPer100, YieldSolver.MAXIMUM_ITERATIONS);
    }

    static SpreadSolution solve(SettlementPosition position, ZeroCurve curve,
            BigDecimal cleanPer100, int maximumIterations) {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(curve, "curve");
        if (cleanPer100 == null || cleanPer100.compareTo(YieldSolver.MINIMUM_PRICE) < 0
                || cleanPer100.compareTo(YieldSolver.MAXIMUM_PRICE) > 0) {
            throw failure(PricingException.Reason.INVALID_PRICE,
                    "clean price per 100 must be from "
                            + YieldSolver.MINIMUM_PRICE.toPlainString() + " to "
                            + YieldSolver.MAXIMUM_PRICE.toPlainString() + ": " + cleanPer100);
        }
        YieldPricer.requireGenuine(position);

        ZeroRate settlementRate = curve.asOf().equals(position.settlementDate())
                ? new ZeroRate(position.settlementDate(), new YearFraction(0, 1),
                        BigDecimal.ZERO, ZeroRate.Source.POINT)
                : curve.zeroRate(position.settlementDate());
        List<ZeroRate> flowRates = new ArrayList<>(position.remainingFlows().size());
        for (CashFlow flow : position.remainingFlows()) {
            flowRates.add(curve.zeroRate(flow.paymentDate()));
        }

        BigDecimal minRate = settlementRate.rate();
        BigDecimal maxRate = settlementRate.rate();
        for (ZeroRate zr : flowRates) {
            minRate = minRate.min(zr.rate());
            maxRate = maxRate.max(zr.rate());
        }
        if (curve.asOf().equals(position.settlementDate()) && !flowRates.isEmpty()) {
            minRate = flowRates.get(0).rate();
            maxRate = flowRates.get(0).rate();
            for (ZeroRate zr : flowRates) {
                minRate = minRate.min(zr.rate());
                maxRate = maxRate.max(zr.rate());
            }
        }

        BigDecimal low = ZeroCurve.MINIMUM_RATE.max(ZeroCurve.MINIMUM_RATE.subtract(minRate))
                .setScale(ZeroCurve.MAXIMUM_DECIMALS, RoundingMode.CEILING);
        BigDecimal high = ZeroCurve.MAXIMUM_RATE.min(ZeroCurve.MAXIMUM_RATE.subtract(maxRate))
                .setScale(ZeroCurve.MAXIMUM_DECIMALS, RoundingMode.FLOOR);
        if (low.compareTo(high) > 0) {
            throw failure(PricingException.Reason.NO_YIELD_IN_RANGE,
                    "curve rates leave no valid spread bracket");
        }

        boolean allZeroDuration = flowRates.stream().allMatch(
                zr -> zr.time().numerator() == settlementRate.time().numerator()
                        && zr.time().denominator() == settlementRate.time().denominator());
        if (allZeroDuration) {
            throw failure(PricingException.Reason.YIELD_NOT_DETERMINED,
                    "all remaining payments settle at the same curve time as settlement");
        }

        BigDecimal target = cleanPer100.add(position.accruedPer100(), PRECISION);
        Objective objective = new Objective(
                position, curve, settlementRate, flowRates, target);

        BigDecimal noise = target.abs().multiply(END_NOISE);
        int atLow = sign(objective.at(low).error(), noise);
        int atHigh = sign(objective.at(high).error(), noise);
        if (atLow < 0 || atHigh > 0) {
            throw failure(PricingException.Reason.NO_YIELD_IN_RANGE,
                    "clean price " + cleanPer100 + " needs a Z-spread outside " + low + " to "
                            + high);
        }
        if (atLow == 0 || atHigh == 0) {
            return solution(position, curve, cleanPer100, atLow == 0 ? low : high, 0, 0);
        }

        BigDecimal guess = BigDecimal.ZERO.max(low).min(high);
        if (guess.compareTo(low) == 0 || guess.compareTo(high) == 0) {
            guess = low.add(high).divide(TWO, PRECISION);
        }
        BigDecimal previousStep = high.subtract(low);
        int bisections = 0;
        for (int iteration = 1; iteration <= maximumIterations; iteration++) {
            Point point = objective.at(guess);
            int sign = point.error().signum();
            if (sign == 0) {
                return solution(position, curve, cleanPer100, guess, iteration, bisections);
            }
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
                if (step.compareTo(YieldSolver.TOLERANCE) <= 0) {
                    BigDecimal answer = newton.max(low).min(high);
                    return solution(
                            position, curve, cleanPer100, answer, iteration, bisections);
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
            if (high.subtract(low).compareTo(YieldSolver.TOLERANCE) <= 0) {
                return solution(position, curve, cleanPer100, next, iteration, bisections);
            }
            guess = next;
        }
        throw failure(PricingException.Reason.YIELD_NOT_CONVERGED,
                "Z-spread did not converge in " + maximumIterations + " iterations for clean "
                        + cleanPer100);
    }

    private static int sign(BigDecimal value, BigDecimal noise) {
        return value.abs().compareTo(noise) <= 0 ? 0 : value.signum();
    }

    private static SpreadSolution solution(SettlementPosition position, ZeroCurve curve,
            BigDecimal clean, BigDecimal spreadRate, int iterations, int bisections) {
        Spread spread = new Spread(
                spreadRate.setScale(YieldSolver.YIELD_SCALE, RoundingMode.HALF_EVEN));
        CurveValuation valuation = CurvePricer.price(position, curve, spread);
        return new SpreadSolution(clean, iterations, bisections, spread, valuation);
    }

    private static PricingException failure(PricingException.Reason reason, String message) {
        return new PricingException(reason, message);
    }

    private record Point(BigDecimal error, BigDecimal slope) {
    }

    private record Objective(
            SettlementPosition position,
            ZeroCurve curve,
            ZeroRate settlementRate,
            List<ZeroRate> flowRates,
            BigDecimal target) {

        Point at(BigDecimal spreadRate) {
            Spread spread = new Spread(
                    spreadRate.setScale(ZeroCurve.MAXIMUM_DECIMALS, RoundingMode.HALF_EVEN));
            BigDecimal toSettlement = curve.asOf().equals(position.settlementDate())
                    ? BigDecimal.ONE
                    : CurveDiscounting.factor(curve.compounding(), spread, settlementRate);
            BigDecimal settleTerm = timeSensitivity(settlementRate, spread.rate());

            BigDecimal value = BigDecimal.ZERO;
            BigDecimal derivativeSum = BigDecimal.ZERO;
            int m = curve.compounding().periodsPerYear();
            for (int i = 0; i < flowRates.size(); i++) {
                ZeroRate zr = flowRates.get(i);
                BigDecimal factor = CurveDiscounting.factor(curve.compounding(), spread, zr)
                        .divide(toSettlement, PRECISION);
                BigDecimal pv = position.remainingFlows().get(i).totalAmount().multiply(factor);
                value = value.add(pv);
                BigDecimal flowTerm = m == 0
                        ? zr.time().toBigDecimal(PRECISION)
                        : timeSensitivity(zr, spread.rate());
                BigDecimal settleSens = curve.asOf().equals(position.settlementDate())
                        ? BigDecimal.ZERO
                        : (m == 0 ? settlementRate.time().toBigDecimal(PRECISION) : settleTerm);
                derivativeSum = derivativeSum.add(
                        pv.multiply(settleSens.subtract(flowTerm, PRECISION), PRECISION));
            }
            BigDecimal face = position.faceValue();
            BigDecimal price = value.multiply(HUNDRED).divide(face, PRECISION);
            BigDecimal slope = derivativeSum.multiply(HUNDRED).divide(face, PRECISION);
            return new Point(price.subtract(target, PRECISION), slope);
        }

        private BigDecimal timeSensitivity(ZeroRate zr, BigDecimal spreadRate) {
            int m = curve.compounding().periodsPerYear();
            BigDecimal t = zr.time().toBigDecimal(PRECISION);
            if (m == 0) {
                return t;
            }
            BigDecimal base = BigDecimal.ONE.add(
                    zr.rate().add(spreadRate).divide(BigDecimal.valueOf(m), PRECISION), PRECISION);
            return t.divide(base, PRECISION);
        }
    }
}
