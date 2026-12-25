package com.lean.techgauge.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.SQLException;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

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
    @ExtendWith(OutputCaptureExtension.class)
    void logsOnlyTheSqlStateAndTheConstraintOfARefusedWrite(CapturedOutput output) {
        String message = "Failing row contains (7, Ada Lovelace, ada@example.com)";
        ProblemDetail problem = handler.handleDataIntegrityViolation(new DataIntegrityViolationException(message,
                new ConstraintViolationException(message, new SQLException(message, "23514"), "ck_candidate_phone")));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(output.getAll())
                .contains("The database refused a write: SQL state 23514, constraint ck_candidate_phone")
                .doesNotContain("Ada Lovelace", "ada@example.com", "Failing row");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsNothingForADuplicate(CapturedOutput output) {
        handler.handleDataIntegrityViolation(new DataIntegrityViolationException("Key (email)=(ada@example.com)",
                new SQLException("Key (email)=(ada@example.com)", "23505")));

        assertThat(output.getAll()).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsTheSqlStateWithoutAConstraintWhenHibernateDidNotNameIt(CapturedOutput output) {
        String message = "Failing row contains (7, Ada Lovelace, ada@example.com)";
        ProblemDetail problem = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException(message, new SQLException(message, "23514")));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(output.getAll())
                .contains("The database refused a write: SQL state 23514, constraint null")
                .doesNotContain("Ada Lovelace", "ada@example.com", "Failing row");
    }

    @Test
    void mapsOptimisticLockingFailuresToAStaleVersionConflict() {
        ProblemDetail problem = handler.handleOptimisticLocking();

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getType()).isEqualTo(ConflictException.STALE_VERSION_TYPE);
    }

    @Test
    void keepsTheDefaultTypeForOtherConflicts() {
        ProblemDetail problem = handler.handleConflict(new ConflictException("A level with code X already exists."));

        assertThat(problem.getStatus()).isEqualTo(409);
        // No type: omitted from the response, which RFC 9457 defines as "about:blank"
        assertThat(problem.getType()).isNull();
        assertThat(problem.getDetail()).isEqualTo("A level with code X already exists.");
    }

    @Test
    void hidesUnexpectedErrorDetails() {
        ProblemDetail problem = handler.handleUnexpected(new IllegalStateException("internal detail"));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).isEqualTo("An unexpected error occurred.");
    }

    @Test
    void reportsTheJsonPathOfAValueOfTheWrongType() {
        ProblemDetail problem = unreadable("""
                {"items": [{"quantity": 1}, {"quantity": "many"}]}
                """);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsEntry("errors",
                List.of(new ApiExceptionHandler.FieldProblem("items[1].quantity", "has an invalid value")));
    }

    @Test
    void reportsANumberOutOfRangeForItsField() {
        ProblemDetail problem = unreadable("""
                {"items": [{"quantity": 99999999999999999999}]}
                """);

        assertThat(problem.getProperties()).containsEntry("errors",
                List.of(new ApiExceptionHandler.FieldProblem("items[0].quantity", "has an invalid value")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"items\": [", "[]"})
    void reportsMalformedJsonWithoutFieldErrors(String json) {
        ProblemDetail problem = unreadable(json);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties() == null || !problem.getProperties().containsKey("errors")).isTrue();
    }

    record Item(Integer quantity) {
    }

    record Order(List<Item> items) {
    }

    private ProblemDetail unreadable(String json) {
        JacksonException failure = catchThrowableOfType(JacksonException.class,
                () -> JsonMapper.builder().build().readValue(json, Order.class));
        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                new HttpMessageNotReadableException("unreadable", failure, new MockHttpInputMessage(new byte[0])),
                new HttpHeaders(), HttpStatus.BAD_REQUEST, new ServletWebRequest(new MockHttpServletRequest()));
        return (ProblemDetail) response.getBody();
    }
}
