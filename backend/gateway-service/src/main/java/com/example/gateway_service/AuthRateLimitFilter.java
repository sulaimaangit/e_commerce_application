package com.example.gateway_service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Slows down guessing on the endpoints that check secrets. Sliding window per client and per group of endpoints:
 * sign-in/registration/Google (and redeeming emailed links), account secrets (password, email change, account
 * deletion), endpoints that send mail (forgot password, resend verification: the strictest, so nobody can be mail-bombed
 * through us), and a looser one for token refresh and logout. Counters live in this gateway instance only. Runs before security so it also covers
 * the public sign-in endpoints.
 */
@Component
@Order(-200)
public class AuthRateLimitFilter implements WebFilter {
    private enum Group { SIGN_IN, ACCOUNT_SECRETS, SESSION, MAIL }

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final int strictMax;
    private final int sessionMax;
    private final int mailMax;
    private final long windowMillis;
    private final Clock clock;

    @Autowired
    public AuthRateLimitFilter(ObjectMapper objectMapper,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.strict-max:15}") int strictMax,
            @Value("${app.rate-limit.session-max:120}") int sessionMax,
            @Value("${app.rate-limit.mail-max:5}") int mailMax,
            @Value("${app.rate-limit.window-seconds:60}") long windowSeconds) {
        this(objectMapper, enabled, strictMax, sessionMax, mailMax, windowSeconds, Clock.systemUTC());
    }

    AuthRateLimitFilter(ObjectMapper objectMapper, boolean enabled, int strictMax, int sessionMax, int mailMax,
            long windowSeconds, Clock clock) {
        this.mailMax = mailMax;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.strictMax = strictMax;
        this.sessionMax = sessionMax;
        this.windowMillis = windowSeconds * 1000;
        this.clock = clock;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        Group group = enabled ? groupOf(exchange.getRequest().getMethod(), exchange.getRequest().getURI().getPath()) : null;
        if (group == null) return chain.filter(exchange);
        long retryAfter = tryAcquire(group.name() + ":" + clientKey(exchange), limitOf(group));
        if (retryAfter == 0) return chain.filter(exchange);
        return tooMany(exchange, retryAfter);
    }

    private Group groupOf(HttpMethod method, String path) {
        if (HttpMethod.POST.equals(method)) {
            switch (path) {
                case "/api/auth/login", "/api/auth/register", "/api/auth/google", "/api/auth/verify-email",
                        "/api/auth/reset-password", "/api/auth/confirm-email-change" -> {
                    return Group.SIGN_IN;
                }
                case "/api/auth/forgot-password", "/api/auth/resend-verification" -> {
                    return Group.MAIL;
                }
                case "/api/users/me/password", "/api/users/me/email" -> {
                    return Group.ACCOUNT_SECRETS;
                }
                case "/api/auth/refresh", "/api/auth/logout" -> {
                    return Group.SESSION;
                }
                default -> {
                    return null;
                }
            }
        }
        if (HttpMethod.DELETE.equals(method) && "/api/users/me".equals(path)) return Group.ACCOUNT_SECRETS;
        return null;
    }

    private int limitOf(Group group) {
        return switch (group) {
            case SESSION -> sessionMax;
            case MAIL -> mailMax;
            default -> strictMax;
        };
    }

    /** The first X-Forwarded-For hop (set by the Nginx proxy in front of the gateway), else the socket address. */
    private String clientKey(ServerWebExchange exchange) {
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        var address = exchange.getRequest().getRemoteAddress();
        return address == null || address.getAddress() == null ? "unknown" : address.getAddress().getHostAddress();
    }

    /** Returns 0 when the request may proceed, otherwise the seconds until it would be allowed. */
    long tryAcquire(String key, int max) {
        long now = clock.millis();
        if (hits.size() > 20_000) hits.entrySet().removeIf(e -> e.getValue().isEmpty() || now - e.getValue().peekLast() > windowMillis);
        Deque<Long> window = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= windowMillis) window.pollFirst();
            if (window.size() >= max) {
                return Math.max(1, (window.peekFirst() + windowMillis - now + 999) / 1000);
            }
            window.addLast(now);
            return 0;
        }
    }

    private Mono<Void> tooMany(ServerWebExchange exchange, long retryAfterSeconds) {
        var response = exchange.getResponse();
        ApiErrorResponse error = ApiErrorResponse.create(HttpStatus.TOO_MANY_REQUESTS.value(), "RATE_LIMITED",
                "Too many attempts. Please wait a moment and try again.", exchange.getRequest().getURI().getRawPath());
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(error);
        } catch (JsonProcessingException exception) {
            return Mono.error(exception);
        }
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("Retry-After", String.valueOf(retryAfterSeconds));
        response.getHeaders().set("X-Trace-Id", error.traceId());
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }
}
