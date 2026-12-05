package com.bondsphere.validation;

import java.util.List;
import java.util.Objects;

/** Result of running independent invariant checks on a valuation. */
public record InvariantReport(int checksExecuted, List<InvariantViolation> violations) {

    public InvariantReport {
        if (checksExecuted < 0) {
            throw new IllegalArgumentException("checksExecuted must be >= 0");
        }
        violations = List.copyOf(violations);
    }

    public boolean passed() {
        return violations.isEmpty();
    }

    public void assertAllPassed() {
        if (!passed()) {
            throw new IllegalStateException("Invariant violations detected: " + violations);
        }
    }
}
