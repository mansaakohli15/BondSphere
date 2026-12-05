package com.bondsphere.daycount;

public final class DayCountException extends RuntimeException {

    public enum Reason {
        MISSING_DATE,
        END_BEFORE_START,
        MISSING_COUPON_PERIOD,
        INVALID_COUPON_PERIOD,
        OUTSIDE_COUPON_PERIOD
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    DayCountException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
