package com.lean.techgauge.common;

/** Mapped to HTTP 404. The message is returned to the client. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Long id) {
        super("%s %s was not found.".formatted(resource, id));
    }
}
