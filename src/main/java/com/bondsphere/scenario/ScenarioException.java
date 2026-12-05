package com.bondsphere.scenario;

public final class ScenarioException extends RuntimeException {

    public enum Reason {
        INVALID_SHOCK
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    ScenarioException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
