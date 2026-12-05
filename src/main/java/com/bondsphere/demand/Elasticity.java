package com.bondsphere.demand;

/** Reading of an elasticity by its size. The sign is reported separately. */
public enum Elasticity {
    /** Quantity changes proportionally more than price: |beta| above 1. */
    ELASTIC,
    /** Quantity changes proportionally less than price: |beta| below 1. */
    INELASTIC,
    /** |beta| equal to 1 within 1e-9. */
    UNIT_ELASTIC,
    /** The confidence interval does not settle it. */
    INCONCLUSIVE;

    static final double UNIT_TOLERANCE = 1e-9;

    static Elasticity ofPoint(double beta) {
        double size = Math.abs(beta);
        if (Math.abs(size - 1) <= UNIT_TOLERANCE) {
            return UNIT_ELASTIC;
        }
        return size > 1 ? ELASTIC : INELASTIC;
    }

    /** Elastic or inelastic only when the whole interval agrees. */
    static Elasticity ofInterval(double lower, double upper) {
        if (upper < -1 || lower > 1) {
            return ELASTIC;
        }
        if (lower > -1 && upper < 1) {
            return INELASTIC;
        }
        return INCONCLUSIVE;
    }
}
