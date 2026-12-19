package com.lean.techgauge.common;

import java.net.URI;

/** A request that conflicts with the current state. Mapped to HTTP 409; the message is returned to the client. */
public class ConflictException extends RuntimeException {

    /**
     * The problem type of a stale {@code version}: someone else saved the record first. Clients offer to reload it;
     * other conflicts keep the default type and are explained by their detail.
     */
    public static final URI STALE_VERSION_TYPE = URI.create("urn:techgauge:problem:stale-version");

    private final URI type;

    public ConflictException(String message) {
        this(message, null);
    }

    private ConflictException(String message, URI type) {
        super(message);
        this.type = type;
    }

    public static ConflictException staleVersion() {
        return new ConflictException("The record was changed by someone else. Reload it and try again.",
                STALE_VERSION_TYPE);
    }

    /** The problem type, or null for the default. */
    public URI getType() {
        return type;
    }
}
