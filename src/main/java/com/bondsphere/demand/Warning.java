package com.bondsphere.demand;

/** Reasons to read a fitted model with care. None of them changes the numbers. */
public enum Warning {
    SYNTHETIC_DATA,
    SMALL_SAMPLE,
    LOW_PRICE_VARIATION,
    CONSTANT_QUANTITY,
    SLOPE_NOT_DISTINGUISHABLE_FROM_ZERO,
    POSITIVE_ELASTICITY,
    POSSIBLE_OUTLIERS,
    INFLUENTIAL_OBSERVATIONS
}
