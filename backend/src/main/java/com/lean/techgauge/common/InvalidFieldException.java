package com.lean.techgauge.common;

/** An invalid request field that Bean Validation cannot detect. Mapped to HTTP 400. */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
