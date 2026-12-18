package com.lean.techgauge.common;

/** Rejected credentials, for example a failed login. Mapped to HTTP 401; the message is returned to the client. */
public class UnauthenticatedException extends RuntimeException {

    public UnauthenticatedException(String message) {
        super(message);
    }
}
