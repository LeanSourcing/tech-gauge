package com.lean.techgauge.common;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * The ID of the current request (AUD A5). It is returned in the {@value #HEADER} response header, added to every log
 * line and stored with each audit entry, so that an entry leads to the log lines of its request.
 */
public final class RequestId {

    public static final String HEADER = "X-Request-Id";

    /** The key in the logging context (MDC), used by {@code logging.pattern.level}. */
    public static final String MDC_KEY = "requestId";

    /** Values a proxy may send; anything else could put text of the caller's choice into the logs. */
    private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private RequestId() {
    }

    /** The current request's ID; empty outside a request, for example at startup. */
    public static Optional<String> current() {
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }

    /** The incoming ID when it is acceptable, otherwise a new one. */
    static String accept(String incoming) {
        return incoming != null && ACCEPTED.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
    }
}
