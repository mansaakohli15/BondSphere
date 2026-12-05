package com.bondsphere.demand;

import com.bondsphere.marketdata.DataOrigin;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * Ordinary least squares of ln(Q) on ln(P), in double precision with centred sums. Standard
 * errors and intervals are the classical ones (independent, equal-variance errors). No
 * observation is ever removed.
 */
public final class LogLogRegression {

    public static final int MINIMUM_OBSERVATIONS = 3;
    public static final double DEFAULT_CONFIDENCE = 0.95;
    /** Smallest standard deviation of ln(P) for which a slope is estimated. */
    static final double SINGULAR_DEVIATION = 1e-8;
    static final double LOW_VARIATION_DEVIATION = 0.01;
    static final int SMALL_SAMPLE = 20;
    static final double OUTLIER_THRESHOLD = 3;
    /** A residual sum this small relative to the data is rounding noise: a perfect fit. */
    private static final double NOISE = 1e-24;

    private LogLogRegression() {
    }

    public static DemandModel fit(DemandSeries series) {
        return fit(series, DEFAULT_CONFIDENCE);
    }

    public static DemandModel fit(DemandSeries series, double confidence) {
        Checks.present(series, "series");
        if (!(confidence >= 0.5 && confidence <= 0.999)) {
            throw new DemandException(DemandException.Reason.INVALID_CONFIDENCE,
                    "confidence must be from 0.5 to 0.999: " + confidence);
        }
        List<DemandObservation> data = series.observations();
        int n = data.size();
        if (n < MINIMUM_OBSERVATIONS) {
            throw new DemandException(DemandException.Reason.INSUFFICIENT_OBSERVATIONS,
                    series.instrumentId() + " has " + n + " observations; at least "
                            + MINIMUM_OBSERVATIONS + " are needed");
        }
        double[] x = new double[n];
        double[] y = new double[n];
        double meanX = 0;
        double meanY = 0;
        double minimum = Double.MAX_VALUE;
        double maximum = 0;
        for (int i = 0; i < n; i++) {
            x[i] = StrictMath.log(data.get(i).price());
            y[i] = StrictMath.log(data.get(i).quantity());
            meanX += x[i] / n;
            meanY += y[i] / n;
            minimum = Math.min(minimum, data.get(i).price());
            maximum = Math.max(maximum, data.get(i).price());
        }
        double sxx = 0;
        double sxy = 0;
        double syy = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - meanX;
            double dy = y[i] - meanY;
            sxx += dx * dx;
            sxy += dx * dy;
            syy += dy * dy;
        }
        double deviation = Math.sqrt(sxx / n);
        if (minimum == maximum || !(deviation > SINGULAR_DEVIATION)) {
            throw new DemandException(DemandException.Reason.SINGULAR_PRICES,
                    series.instrumentId() + " prices do not vary enough to estimate a slope");
        }
        boolean constantQuantity =
                data.stream().mapToDouble(DemandObservation::quantity).distinct().count() == 1;
        double beta = constantQuantity ? 0 : sxy / sxx;
        double alpha = meanY - beta * meanX;

        double[] error = new double[n];
        double sse = 0;
        for (int i = 0; i < n; i++) {
            error[i] = y[i] - (alpha + beta * x[i]);
            sse += error[i] * error[i];
        }
        if (constantQuantity || sse <= NOISE * Math.max(1, syy)) {
            sse = 0;
            java.util.Arrays.fill(error, 0);
        }
        int df = n - 2;
        double variance = sse / df;
        double seBeta = Math.sqrt(variance / sxx);
        double seAlpha = Math.sqrt(variance * (1.0 / n + meanX * meanX / sxx));
        double critical = StudentT.criticalValue(confidence, df);
        double t = seBeta > 0 ? beta / seBeta : beta == 0 ? 0 : Math.copySign(
                Double.POSITIVE_INFINITY, beta);
        double p = StudentT.twoSidedProbability(t, df);

        OptionalDouble rSquared = constantQuantity ? OptionalDouble.empty()
                : OptionalDouble.of(Math.max(0, Math.min(1, 1 - sse / syy)));
        OptionalDouble adjusted = rSquared.isEmpty() ? rSquared
                : OptionalDouble.of(1 - (1 - rSquared.getAsDouble()) * (n - 1) / df);

        List<Residual> residuals = new ArrayList<>();
        boolean outliers = false;
        boolean influential = false;
        double smearing = 0;
        double differences = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - meanX;
            double leverage = 1.0 / n + dx * dx / sxx;
            double free = 1 - leverage;
            OptionalDouble studentized = OptionalDouble.empty();
            OptionalDouble cook = OptionalDouble.empty();
            if (sse > 0 && free > 1e-12) {
                cook = OptionalDouble.of(
                        error[i] * error[i] * leverage / (2 * variance * free * free));
                influential |= cook.getAsDouble() > Math.max(4.0 / n, 0.5);
                if (df > 1) {
                    double without = (sse - error[i] * error[i] / free) / (df - 1);
                    if (without > NOISE) {
                        double value = error[i] / Math.sqrt(without * free);
                        studentized = OptionalDouble.of(value);
                        outliers |= Math.abs(value) > OUTLIER_THRESHOLD;
                    }
                }
            }
            smearing += StrictMath.exp(error[i]) / n;
            if (i > 0) {
                differences += (error[i] - error[i - 1]) * (error[i] - error[i - 1]);
            }
            residuals.add(new Residual(data.get(i).observationId(), alpha + beta * x[i],
                    error[i], leverage, studentized, cook));
        }

        Set<Warning> warnings = EnumSet.noneOf(Warning.class);
        double lower = beta - critical * seBeta;
        double upper = beta + critical * seBeta;
        if (series.origin() == DataOrigin.SYNTHETIC) {
            warnings.add(Warning.SYNTHETIC_DATA);
        }
        if (n < SMALL_SAMPLE) {
            warnings.add(Warning.SMALL_SAMPLE);
        }
        if (deviation < LOW_VARIATION_DEVIATION) {
            warnings.add(Warning.LOW_PRICE_VARIATION);
        }
        if (constantQuantity) {
            warnings.add(Warning.CONSTANT_QUANTITY);
        }
        if (lower <= 0 && upper >= 0) {
            warnings.add(Warning.SLOPE_NOT_DISTINGUISHABLE_FROM_ZERO);
        }
        if (beta > 0) {
            warnings.add(Warning.POSITIVE_ELASTICITY);
        }
        if (outliers) {
            warnings.add(Warning.POSSIBLE_OUTLIERS);
        }
        if (influential) {
            warnings.add(Warning.INFLUENTIAL_OBSERVATIONS);
        }
        return new DemandModel(series.datasetId(), series.origin(), series.priceBasis(),
                series.instrumentId(), n, df, confidence, critical,
                new CoefficientEstimate(Checks.finite(alpha, "intercept"), seAlpha,
                        alpha - critical * seAlpha, alpha + critical * seAlpha),
                new CoefficientEstimate(Checks.finite(beta, "elasticity"), seBeta, lower, upper),
                t, p, rSquared, adjusted, Math.sqrt(variance),
                sse > 0 ? OptionalDouble.of(differences / sse) : OptionalDouble.empty(),
                meanX, sxx, minimum, maximum, Checks.finite(smearing, "smearing"), residuals,
                warnings);
    }
}
