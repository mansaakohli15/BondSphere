package com.bondsphere.demand;

/** An OLS coefficient with its classical standard error and confidence interval. */
public record CoefficientEstimate(
        double value, double standardError, double lower, double upper) {
}
