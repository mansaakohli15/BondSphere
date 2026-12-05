package com.bondsphere.demand;

import com.bondsphere.marketdata.DataOrigin;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * A fitted ln(Q) = alpha + beta ln(P) model. It describes an association in the data; it does
 * not show that a price change causes the demand change.
 *
 * @param rSquared empty when ln(Q) does not vary
 * @param durbinWatson on time-ordered residuals; empty for a perfect fit
 * @param smearingFactor mean of exp(residual)
 */
public record DemandModel(
        String datasetId, DataOrigin origin, PriceBasis priceBasis, String instrumentId,
        int sampleSize, int degreesOfFreedom, double confidenceLevel, double criticalValue,
        CoefficientEstimate intercept, CoefficientEstimate elasticity, double tStatistic,
        double pValue, OptionalDouble rSquared, OptionalDouble adjustedRSquared,
        double residualStandardError, OptionalDouble durbinWatson, double meanLogPrice,
        double sumSquaresLogPrice, double minimumPrice, double maximumPrice,
        double smearingFactor, List<Residual> residuals, Set<Warning> warnings) {

    public DemandModel {
        residuals = List.copyOf(residuals);
        warnings = Set.copyOf(warnings);
    }

    /** From the point estimate of beta. */
    public Elasticity pointClassification() {
        return Elasticity.ofPoint(elasticity.value());
    }

    /** From the confidence interval of beta. */
    public Elasticity intervalClassification() {
        return Elasticity.ofInterval(elasticity.lower(), elasticity.upper());
    }

    public String interpretation() {
        double beta = elasticity.value();
        return String.format(java.util.Locale.ROOT,
                "%s: a 1%% higher price is associated with about %.4f%% %s quantity "
                        + "(point estimate %s, interval reading %s). Association, not causation.",
                instrumentId, Math.abs(beta), beta < 0 ? "lower" : "higher",
                pointClassification(), intervalClassification());
    }

    public Prediction predict(double price) {
        Checks.positive(price, "price");
        double x = StrictMath.log(price);
        double fitted = intercept.value() + elasticity.value() * x;
        double distance = x - meanLogPrice;
        double leverage = 1.0 / sampleSize + distance * distance / sumSquaresLogPrice;
        double mean = criticalValue * residualStandardError * Math.sqrt(leverage);
        double single = criticalValue * residualStandardError * Math.sqrt(1 + leverage);
        double median = exp(fitted);
        return new Prediction(price, median, Checks.finite(median * smearingFactor, "mean"),
                exp(fitted - mean), exp(fitted + mean), exp(fitted - single),
                exp(fitted + single), price < minimumPrice || price > maximumPrice);
    }

    public DemandComparison compare(double baselinePrice, double scenarioPrice) {
        Prediction baseline = predict(baselinePrice);
        Prediction scenario = predict(scenarioPrice);
        double logChange = StrictMath.log(scenarioPrice) - StrictMath.log(baselinePrice);
        double ratio = exp(elasticity.value() * logChange);
        double first = exp(elasticity.lower() * logChange);
        double second = exp(elasticity.upper() * logChange);
        return new DemandComparison(baseline, scenario,
                scenarioPrice / baselinePrice - 1, ratio - 1, ratio,
                Math.min(first, second), Math.max(first, second));
    }

    private static double exp(double value) {
        return Checks.finite(StrictMath.exp(value), "predicted quantity");
    }
}
