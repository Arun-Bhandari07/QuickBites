package com.quickbites.shared;


import java.util.List;
import java.util.UUID;
import java.net.URI;
import java.util.Locale;
import org.slf4j.MDC;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    public record Violation(String field, String message) {}

    // Only pass public, application-authored messages here, never database or parser errors.
    public static ProblemDetail problem(HttpStatusCode status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setType(URI.create("urn:quickbites:problem:" + code.toLowerCase(Locale.ROOT).replace('_','-')));
        body.setProperty("code", code);
        if (MDC.get("traceId") != null) body.setProperty("traceId", MDC.get("traceId"));
        return body;
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        HttpStatus http = HttpStatus.valueOf(status.value());
        ProblemDetail error = problem(http, http.name(), http.getReasonPhrase());
        if (ex instanceof MethodArgumentNotValidException invalid) {
            error = problem(http, "VALIDATION_FAILED", "Check the highlighted fields.");
            List<Violation> errors = invalid.getBindingResult().getFieldErrors().stream()
                    .map(e -> new Violation(e.getField(), e.getDefaultMessage())).toList();
            error.setProperty("errors", errors);
        } else if (ex instanceof HandlerMethodValidationException && status.is4xxClientError()) {
            error = problem(http, "VALIDATION_FAILED", "Invalid request parameter.");
        } else if (ex instanceof HttpMessageNotReadableException) {
            error = problem(http, "INVALID_BODY", "Missing or malformed request body.");
        } else if (http.is5xxServerError()) {
            error = serverError(ex, http, http.name(), "Request could not be completed.");
        }
        // Preserve framework headers such as Allow on a 405.
        return super.handleExceptionInternal(ex, error, headers, status, request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail missing(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    ProblemDetail badRequest(BadRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage());
    }

    @ExceptionHandler(ResourceAlreadyExistsException.class)
    ProblemDetail conflict(ResourceAlreadyExistsException ex) {
        return problem(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage());
    }

    @ExceptionHandler(TooManyRequests.class)
    ResponseEntity<ProblemDetail> rateLimited(TooManyRequests ex) {
        return ResponseEntity.status(429).header(HttpHeaders.RETRY_AFTER, Long.toString(ex.retryAfter()))
                .body(problem(HttpStatus.TOO_MANY_REQUESTS,"RATE_LIMIT_EXCEEDED","Request limit exceeded."));
    }

    @ExceptionHandler(Conflict.class)
    ProblemDetail domainConflict(Conflict ex) {
        return problem(HttpStatus.CONFLICT, ex.code(), ex.getMessage());
    }

    @ExceptionHandler(TransientDataAccessException.class)
    ResponseEntity<ProblemDetail> contention(TransientDataAccessException ex) {
        return ResponseEntity.status(503).header(HttpHeaders.RETRY_AFTER, "2")
                .body(serverError(ex, HttpStatus.SERVICE_UNAVAILABLE, "RETRY_LATER", "Temporarily busy. Retry later."));
    }

    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    ProblemDetail conflict() {
        return problem(HttpStatus.CONFLICT, "DATA_CONFLICT", "Resource already exists, changed or is still in use.");
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(problem(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required or credentials invalid."));
    }

    @ExceptionHandler({AuthenticationServiceException.class, CannotCreateTransactionException.class, ProviderUnavailable.class,
            DataAccessResourceFailureException.class})
    ProblemDetail unavailable(Exception ex) {
        return serverError(ex, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Service temporarily unavailable.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail forbidden() {
        return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", "Insufficient permissions.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        return serverError(ex, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected server error.");
    }

    private ProblemDetail serverError(Exception ex, HttpStatus status, String code, String detail) {
        String id = UUID.randomUUID().toString();
        // Provider and SQL exception messages can contain user data. Log location, never payloads.
        log.atError().addKeyValue("errorId", id).addKeyValue("exception", ex.getClass().getName())
                .addKeyValue("source", ex.getStackTrace().length == 0 ? "unknown" : ex.getStackTrace()[0].toString())
                .log(code);
        ProblemDetail error = problem(status, code, detail);
        error.setProperty("errorId", id);
        return error;
    }
}
