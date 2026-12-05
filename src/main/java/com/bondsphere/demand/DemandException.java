package com.bondsphere.demand;

/** Demand data or a request that cannot support a result. */
public final class DemandException extends RuntimeException {

    public enum Reason {
        MISSING_VALUE,
        NOT_FINITE,
        NOT_POSITIVE,
        MIXED_INSTRUMENTS,
        DUPLICATE_OBSERVATION,
        INVALID_DATASET,
        MALFORMED_INPUT,
        INSUFFICIENT_OBSERVATIONS,
        SINGULAR_PRICES,
        INVALID_CONFIDENCE,
        UNKNOWN_INSTRUMENT,
        PRICE_BASIS_MISMATCH,
        NUMERICAL_FAILURE
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    public DemandException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
