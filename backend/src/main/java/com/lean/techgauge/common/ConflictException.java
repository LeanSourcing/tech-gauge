package com.lean.techgauge.common;

/** A request that conflicts with the current state. Mapped to HTTP 409; the message is returned to the client. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }

    public static ConflictException staleVersion() {
        return new ConflictException("The record was changed by someone else. Reload it and try again.");
    }
}
