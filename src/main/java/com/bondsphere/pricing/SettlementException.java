package com.bondsphere.pricing;

public final class SettlementException extends RuntimeException {

    public enum Reason {
        BEFORE_ISSUE,
        ON_OR_AFTER_MATURITY,
        PAYMENT_ALREADY_MADE
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    SettlementException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
