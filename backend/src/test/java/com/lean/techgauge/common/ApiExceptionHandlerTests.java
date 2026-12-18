package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

class ApiExceptionHandlerTests {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void mapsUniqueViolationsToConflict() {
        ProblemDetail problem = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("failed", new SQLException("uq_secret", "23505")));

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getDetail()).doesNotContain("uq_secret");
    }

    @Test
    void mapsOtherIntegrityViolationsToServerError() {
        ProblemDetail problem = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("failed", new SQLException("ck_secret", "23514")));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).doesNotContain("ck_secret");
    }

    @Test
    void mapsOptimisticLockingFailuresToConflict() {
        assertThat(handler.handleOptimisticLocking().getStatus()).isEqualTo(409);
    }

    @Test
    void hidesUnexpectedErrorDetails() {
        ProblemDetail problem = handler.handleUnexpected(new IllegalStateException("internal detail"));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).isEqualTo("An unexpected error occurred.");
    }
}
