package com.bondsphere.domain;

import java.util.List;
import java.util.stream.Collectors;

public final class InvalidTermSheetException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<ValidationError> errors;

    InvalidTermSheetException(List<ValidationError> errors) {
        super("Invalid term sheet: " + errors.stream()
                .map(e -> e.field() + " " + e.code() + " (" + e.message() + ")")
                .collect(Collectors.joining("; ")));
        this.errors = List.copyOf(errors);
    }

    public List<ValidationError> errors() {
        return errors;
    }
}
