package com.lean.techgauge.common;

import java.util.UUID;

/** Mapped to HTTP 404. The message is returned to the client. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, UUID id) {
        super("%s %s was not found.".formatted(resource, id));
    }
}
