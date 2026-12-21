package com.example.auth_service.exception;

import java.util.List;
import org.springframework.http.HttpStatus;

/** A client-facing error with the shared error code and optional per-field messages. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final List<ApiErrorResponse.FieldError> fieldErrors;
    private long retryAfterSeconds;

    public ApiException(HttpStatus status, String code, String message, List<ApiErrorResponse.FieldError> fieldErrors) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    /** 400 with one field message. Deliberately not 401: the SPA treats 401 as "session expired". */
    public static ApiException invalid(String message, String field, String fieldMessage) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message,
                List.of(new ApiErrorResponse.FieldError(field, fieldMessage)));
    }

    public static ApiException invalid(String message, List<ApiErrorResponse.FieldError> fields) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message, fields);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message, List.of());
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message, List.of());
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message, List.of());
    }

    public static ApiException conflict(String message, String field, String fieldMessage) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message,
                List.of(new ApiErrorResponse.FieldError(field, fieldMessage)));
    }

    /** 429 with the number of seconds after which the same request may be repeated. */
    public static ApiException tooManyRequests(String message, long retryAfterSeconds) {
        ApiException exception = new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message, List.of());
        exception.retryAfterSeconds = Math.max(1, retryAfterSeconds);
        return exception;
    }

    /** 400 for a link that is unknown, expired, already used, or of the wrong kind (deliberately not told apart). */
    public static ApiException invalidLink() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TOKEN",
                "This link is invalid or has expired. Request a new one and try again.", List.of());
    }

    public long retryAfterSeconds() { return retryAfterSeconds; }
    public HttpStatus status() { return status; }
    public String code() { return code; }
    public List<ApiErrorResponse.FieldError> fieldErrors() { return fieldErrors; }
}
