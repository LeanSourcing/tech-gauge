package com.lean.techgauge.common;

import java.net.URI;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.exc.MismatchedInputException;

/** Converts exceptions to RFC 9457 problem details without exposing internal information. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler implements ResponseBodyAdvice<Object> {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String INVALID_VALUE = "has an invalid value";

    record FieldProblem(String field, String message) {
    }

    private static final Comparator<FieldProblem> FIELD_ORDER =
            Comparator.comparing(FieldProblem::field).thenComparing(FieldProblem::message);

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::toFieldProblem)
                .sorted(FIELD_ORDER)
                .toList();
        return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
    }

    /**
     * A JSON value of the wrong type, such as an unknown enum value, or a number out of range is reported for its
     * field. Jackson stops at the first such value, so it is reported without the other validation errors.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof JacksonException jackson && isInvalidValue(jackson) && !jackson.getPath().isEmpty()) {
                List<FieldProblem> errors = List.of(new FieldProblem(fieldPath(jackson), INVALID_VALUE));
                return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
            }
        }
        return super.handleHttpMessageNotReadable(ex, headers, status, request);
    }

    /** Invalid query parameters and path variables, such as a malformed ID. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String field = ex instanceof MethodArgumentTypeMismatchException argumentMismatch
                ? argumentMismatch.getName()
                : ex.getPropertyName();
        List<FieldProblem> errors = List.of(new FieldProblem(field, INVALID_VALUE));
        return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
    }

    @ExceptionHandler
    ProblemDetail handleInvalidField(InvalidFieldException ex) {
        return validationProblem(ex.getViolations().stream()
                .map(violation -> new FieldProblem(violation.field(), violation.message()))
                .toList());
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleConflict(ConflictException ex) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, ex.getMessage());
        if (ex.getType() != null) {
            problem.setType(ex.getType());
        }
        return problem;
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLocking() {
        return handleConflict(ConflictException.staleVersion());
    }

    /**
     * Covers concurrent inserts that pass the service checks; other violations indicate a defect. The database's
     * message names the refused values, and for a check the whole row, so only the SQL state and the constraint are
     * logged, without the message or the stack trace (AUD U1).
     */
    @ExceptionHandler
    ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        String sqlState = NestedExceptionUtils.getMostSpecificCause(ex) instanceof SQLException sqlException
                ? sqlException.getSQLState()
                : null;
        if (UNIQUE_VIOLATION.equals(sqlState)) {
            return problem(HttpStatus.CONFLICT, "A record with the same unique value already exists.");
        }
        log.error("The database refused a write: SQL state {}, constraint {}", sqlState, constraintName(ex));
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }

    private static String constraintName(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return violation.getConstraintName();
            }
        }
        return null;
    }

    @ExceptionHandler
    ProblemDetail handleRejectedCredentials(UnauthenticatedException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleUnauthenticated() {
        return problem(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied() {
        return problem(HttpStatus.FORBIDDEN, "You do not have permission to perform this action.");
    }

    @ExceptionHandler
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error while handling a request", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    /** Adds the request path to every problem, including those created by Spring. */
    @Override
    public Object beforeBodyWrite(
            Object body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType,
            ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof ProblemDetail problem && problem.getInstance() == null) {
            problem.setInstance(URI.create(request.getURI().getRawPath()));
        }
        return body;
    }

    private static FieldProblem toFieldProblem(FieldError error) {
        // Conversion failure messages contain Java type names
        return new FieldProblem(error.getField(),
                error.isBindingFailure() ? INVALID_VALUE : error.getDefaultMessage());
    }

    private static boolean isInvalidValue(JacksonException ex) {
        return ex instanceof MismatchedInputException || ex instanceof InputCoercionException;
    }

    private static String fieldPath(JacksonException ex) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : ex.getPath()) {
            if (reference.getPropertyName() != null) {
                path.append(path.isEmpty() ? "" : ".").append(reference.getPropertyName());
            } else {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    private static ProblemDetail validationProblem(List<FieldProblem> errors) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "The request contains invalid data.");
        problem.setTitle("Validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        return ProblemDetail.forStatusAndDetail(status, detail);
    }
}
