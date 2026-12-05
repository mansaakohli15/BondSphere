package com.bondsphere.marketdata;

/** Market data that is missing, malformed, out of range or too old. Nothing is guessed. */
public final class MarketDataException extends RuntimeException {

    public enum Reason {
        INVALID_TENOR,
        INVALID_CURVE,
        INVALID_SPREAD,
        INVALID_SNAPSHOT,
        MALFORMED_INPUT,
        BEFORE_AS_OF,
        OUTSIDE_CURVE,
        STALE_DATA,
        FUTURE_DATA,
        NOT_FOUND
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    MarketDataException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
