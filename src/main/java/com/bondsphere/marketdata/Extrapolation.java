package com.bondsphere.marketdata;

/** What a curve does outside its first and last points. Always chosen explicitly. */
public enum Extrapolation {
    /** Requests outside the points are errors. */
    NONE,
    /** The end rate is held flat, and the result says so. */
    FLAT_ENDS
}
