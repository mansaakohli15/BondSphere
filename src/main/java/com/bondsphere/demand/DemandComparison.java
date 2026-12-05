package com.bondsphere.demand;

/**
 * Model demand at two prices.
 *
 * @param quantityRatio (scenario price / baseline price)^beta
 * @param ratioLower from the confidence interval of beta
 */
public record DemandComparison(
        Prediction baseline, Prediction scenario, double priceChangeFraction,
        double quantityChangeFraction, double quantityRatio, double ratioLower,
        double ratioUpper) {
}
