package com.example.catalog_service.exception;

import java.util.List;
import org.springframework.http.HttpStatus;

/** A client-facing error that carries the shared error code and optional per-field messages. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final List<ApiErrorResponse.FieldError> fieldErrors;

    public ApiException(HttpStatus status, String code, String message,
            List<ApiErrorResponse.FieldError> fieldErrors) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ApiException conflict(String message, String field, String fieldMessage) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message,
                List.of(new ApiErrorResponse.FieldError(field, fieldMessage)));
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message, List.of());
    }

    public static ApiException invalid(String message, String field, String fieldMessage) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message,
                List.of(new ApiErrorResponse.FieldError(field, fieldMessage)));
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message, List.of());
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }
    public List<ApiErrorResponse.FieldError> fieldErrors() { return fieldErrors; }
}
