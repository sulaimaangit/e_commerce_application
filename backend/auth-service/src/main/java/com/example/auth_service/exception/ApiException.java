package com.example.auth_service.exception;

import java.util.List;
import org.springframework.http.HttpStatus;

/** A client-facing error with the shared error code and optional per-field messages. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final List<ApiErrorResponse.FieldError> fieldErrors;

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

    public HttpStatus status() { return status; }
    public String code() { return code; }
    public List<ApiErrorResponse.FieldError> fieldErrors() { return fieldErrors; }
}
