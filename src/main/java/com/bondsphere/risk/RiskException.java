package com.bondsphere.risk;

/** A risk request that cannot be answered. Pricing failures stay as PricingException. */
public final class RiskException extends RuntimeException {

    public enum Reason {
        INVALID_SHOCK
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    RiskException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
