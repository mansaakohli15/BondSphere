package com.bondsphere.demand;

final class Checks {

    private Checks() {
    }

    static void text(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new DemandException(DemandException.Reason.MISSING_VALUE, name + " is required");
        }
    }

    static void present(Object value, String name) {
        if (value == null) {
            throw new DemandException(DemandException.Reason.MISSING_VALUE, name + " is required");
        }
    }

    static void positive(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new DemandException(
                    DemandException.Reason.NOT_FINITE, name + " must be finite: " + value);
        }
        if (value <= 0) {
            throw new DemandException(
                    DemandException.Reason.NOT_POSITIVE, name + " must be above 0: " + value);
        }
    }

    static double finite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new DemandException(
                    DemandException.Reason.NUMERICAL_FAILURE, name + " is not finite");
        }
        return value;
    }
}
