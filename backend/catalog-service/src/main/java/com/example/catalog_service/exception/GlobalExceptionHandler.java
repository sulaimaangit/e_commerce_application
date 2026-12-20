package com.example.catalog_service.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiErrorResponse> validation(MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(this::fieldError).toList();
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", request, fields);
    }

    /** A query/path value of the wrong type (e.g. from=yesterday, page=abc) is the caller's mistake. */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiErrorResponse> typeMismatch(
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException exception,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid request parameters", request,
                List.of(new ApiErrorResponse.FieldError(exception.getName(), "Invalid value")));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiErrorResponse> malformed(HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Malformed request body", request, List.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiErrorResponse> constraint(ConstraintViolationException exception, HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fields = exception.getConstraintViolations().stream()
                .map(violation -> new ApiErrorResponse.FieldError(violation.getPropertyPath().toString(),
                        safeFieldMessage(violation.getMessage())))
                .toList();
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid request parameters", request, fields);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiErrorResponse> api(ApiException exception, HttpServletRequest request) {
        return response(exception.status(), exception.code(), exception.getMessage(), request,
                exception.fieldErrors());
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiErrorResponse> status(ResponseStatusException exception, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
            return internal(exception, request);
        }
        String message = status.is5xxServerError() || exception.getReason() == null
                ? status.getReasonPhrase()
                : exception.getReason();
        String code = ApiErrorResponse.codeFor(status.value());
        if (status == HttpStatus.CONFLICT && message.toLowerCase().contains("stock")) {
            code = "OUT_OF_STOCK";
        }
        return response(status, code, message, request, List.of());
    }

    /** Two writers raced on a versioned row; whoever lost must reload. */
    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    ResponseEntity<ApiErrorResponse> staleWrite(HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "CONFLICT",
                "This product's stock was changed by someone else or by a new order. Reload and try again.", request,
                List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiErrorResponse> conflict(HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "CONFLICT", "Request conflicts with existing data", request, List.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiErrorResponse> unexpected(Exception exception, HttpServletRequest request) {
        if (exception instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
            if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
                return internal(exception, request);
            }
            String message = status.is5xxServerError() ? status.getReasonPhrase()
                    : errorResponse.getBody().getDetail();
            return response(status, ApiErrorResponse.codeFor(status.value()),
                    message == null ? status.getReasonPhrase() : message, request, List.of());
        }
        return internal(exception, request);
    }

    private ResponseEntity<ApiErrorResponse> internal(Exception exception, HttpServletRequest request) {
        ApiErrorResponse error = ApiErrorResponse.create(HttpStatus.INTERNAL_SERVER_ERROR.value(), "INTERNAL_ERROR",
                "An unexpected error occurred", request.getRequestURI(), List.of());
        log.error("Unhandled request error traceId={} path={}", error.traceId(), error.path(), exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).header("X-Trace-Id", error.traceId())
                .body(error);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String code, String message,
            HttpServletRequest request, List<ApiErrorResponse.FieldError> fields) {
        ApiErrorResponse error = ApiErrorResponse.create(status.value(), code, message, request.getRequestURI(),
                fields);
        return ResponseEntity.status(status).header("X-Trace-Id", error.traceId()).body(error);
    }

    private ApiErrorResponse.FieldError fieldError(FieldError error) {
        return new ApiErrorResponse.FieldError(error.getField(), safeFieldMessage(error.getDefaultMessage()));
    }

    private String safeFieldMessage(String message) {
        if (message == null || message.contains("java.") || message.contains("org.")
                || message.toLowerCase().contains("class") || message.toLowerCase().contains("type")) {
            return "Invalid value";
        }
        return message;
    }
}
