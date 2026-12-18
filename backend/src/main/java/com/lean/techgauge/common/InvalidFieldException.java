package com.lean.techgauge.common;

import java.util.List;

/** Invalid request fields that Bean Validation cannot detect. Mapped to HTTP 400 with every violation. */
public class InvalidFieldException extends RuntimeException {

    /** One invalid field. The field may be a path such as {@code competencies[1].weight}. */
    public record Violation(String field, String message) {
    }

    private final List<Violation> violations;

    public InvalidFieldException(String field, String message) {
        this(List.of(new Violation(field, message)));
    }

    /** The violations are reported in the given order, which should follow the request. */
    public InvalidFieldException(List<Violation> violations) {
        super(requireNotEmpty(violations).getFirst().message());
        this.violations = List.copyOf(violations);
    }

    private static List<Violation> requireNotEmpty(List<Violation> violations) {
        if (violations.isEmpty()) {
            throw new IllegalArgumentException("At least one violation is required");
        }
        return violations;
    }

    public List<Violation> getViolations() {
        return violations;
    }

    /** The first invalid field. */
    public String getField() {
        return violations.getFirst().field();
    }
}
