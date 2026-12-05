package com.bondsphere.pricing;

/** Valuation was refused. No price or yield is returned in any of these cases. */
public final class PricingException extends RuntimeException {

    public enum Reason {
        UNSUPPORTED_YIELD,
        UNSUPPORTED_COMPOUNDING,
        NON_POSITIVE_BASE,
        INVALID_NOTIONAL,
        INVALID_SETTLEMENT_POSITION,
        NO_FUTURE_CASH_FLOWS,
        PRICE_BELOW_PRECISION,
        INVALID_PRICE,
        NO_YIELD_IN_RANGE,
        YIELD_NOT_DETERMINED,
        YIELD_NOT_CONVERGED,
        NUMERICAL_FAILURE
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    PricingException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
