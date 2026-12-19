package com.example.registry_service.exception;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ApiErrorResponse(Instant timestamp, int status, String code, String message, String path,
        String traceId, List<FieldError> fieldErrors) {
    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ApiErrorResponse create(int status, String code, String message, String path,
            List<FieldError> fieldErrors) {
        return new ApiErrorResponse(Instant.now(), status, code, message, path, UUID.randomUUID().toString(),
                fieldErrors);
    }

    public static String codeFor(int status) {
        return switch (status) {
            case 400 -> "BAD_REQUEST";
            case 401 -> "UNAUTHORIZED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 409 -> "CONFLICT";
            case 422 -> "UNPROCESSABLE_ENTITY";
            case 429 -> "RATE_LIMITED";
            case 502 -> "BAD_GATEWAY";
            case 503 -> "SERVICE_UNAVAILABLE";
            case 504 -> "GATEWAY_TIMEOUT";
            default -> status >= 500 ? "INTERNAL_ERROR" : "REQUEST_FAILED";
        };
    }

    public record FieldError(String field, String message) { }
}
