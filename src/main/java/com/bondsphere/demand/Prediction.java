package com.bondsphere.demand;

/**
 * Demand predicted at one price.
 *
 * @param medianQuantity exp(alpha + beta ln P)
 * @param smearedMeanQuantity median times the mean of exp(residual), Duan's correction
 * @param meanLower confidence bounds of the fitted median
 * @param intervalLower bounds for a single new observation, assuming normal log errors
 * @param outsideObservedPrices true when the price is outside the fitted data
 */
public record Prediction(
        double price, double medianQuantity, double smearedMeanQuantity, double meanLower,
        double meanUpper, double intervalLower, double intervalUpper,
        boolean outsideObservedPrices) {
}
