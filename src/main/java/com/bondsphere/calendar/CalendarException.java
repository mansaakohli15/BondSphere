package com.bondsphere.calendar;

public final class CalendarException extends RuntimeException {

    public enum Reason {
        INVALID_CALENDAR,
        OUTSIDE_COVERAGE,
        NO_BUSINESS_DAY
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    CalendarException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
