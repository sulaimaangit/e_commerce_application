package com.example.gateway_service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class GatewayErrorWebExceptionHandler implements WebExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable exception) {
        var response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(exception);
        }

        HttpStatus status = statusFor(exception);
        String path = exchange.getRequest().getURI().getRawPath();
        String message = messageFor(status);
        ApiErrorResponse error = ApiErrorResponse.create(status.value(), ApiErrorResponse.codeFor(status.value()),
                message, path);
        if (status.is5xxServerError()) {
            log.error("Gateway request failed traceId={} path={}", error.traceId(), path, exception);
        }

        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(error);
        } catch (JsonProcessingException serializationException) {
            return Mono.error(serializationException);
        }
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("X-Trace-Id", error.traceId());
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    static HttpStatus statusFor(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ResponseStatusException statusException) {
                return HttpStatus.valueOf(statusException.getStatusCode().value());
            }
            if (cause instanceof TimeoutException || cause instanceof SocketTimeoutException) {
                return HttpStatus.GATEWAY_TIMEOUT;
            }
            if (cause instanceof ConnectException || cause instanceof NoRouteToHostException
                    || cause instanceof UnknownHostException
                    || cause.getClass().getSimpleName().contains("NoAvailableServiceInstance")) {
                return HttpStatus.SERVICE_UNAVAILABLE;
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private String messageFor(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "Request is invalid";
            case UNAUTHORIZED -> "Authentication is required";
            case FORBIDDEN -> "You are not allowed to perform this action";
            case NOT_FOUND -> "Requested resource was not found";
            case TOO_MANY_REQUESTS -> "Too many requests";
            case BAD_GATEWAY -> "A downstream service returned an invalid response";
            case SERVICE_UNAVAILABLE -> "A downstream service is unavailable";
            case GATEWAY_TIMEOUT -> "A downstream service timed out";
            default -> status.is5xxServerError() ? "An unexpected error occurred" : status.getReasonPhrase();
        };
    }
}
