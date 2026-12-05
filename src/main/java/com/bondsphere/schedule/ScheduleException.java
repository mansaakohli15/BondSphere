package com.bondsphere.schedule;

public final class ScheduleException extends RuntimeException {

    public enum Reason {
        IRREGULAR_PERIOD,
        INCONSISTENT_SCHEDULE,
        MISMATCHED_TERMS,
        MISMATCHED_PAYMENT_DATES
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    ScheduleException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
