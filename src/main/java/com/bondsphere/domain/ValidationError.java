package com.bondsphere.domain;

import java.util.Objects;

public record ValidationError(ErrorCode code, String field, String message) {

    public ValidationError {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(message, "message");
    }
}
