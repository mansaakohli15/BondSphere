package com.bondsphere.validation;

import java.util.Objects;

/** Single failed invariant check on a valuation or risk result. */
public record InvariantViolation(String rule, String detail) {

    public InvariantViolation {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(detail, "detail");
    }
}
