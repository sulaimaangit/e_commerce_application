package com.example.gateway_service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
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
 * through us), placing or editing orders (each one reserves stock), and a looser one for token refresh and logout.
 * Counters live in this gateway instance only. Runs before security so it also covers the public sign-in endpoints, and
 * after {@link ClientAddressFilter}, which decides who the client is.
 */
@Component
@Order(-200)
public class AuthRateLimitFilter implements WebFilter {
    private enum Group { SIGN_IN, ACCOUNT_SECRETS, SESSION, MAIL, ORDER }

    /** Sweep idle clients out once this many are tracked, at most once per {@link #SWEEP_EVERY_MILLIS}. */
    private static final int SWEEP_ABOVE = 20_000;
    private static final long SWEEP_EVERY_MILLIS = 5_000;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final int strictMax;
    private final int sessionMax;
    private final int mailMax;
    private final int orderMax;
    private final long windowMillis;
    private final Clock clock;
    private final AtomicLong lastSweep = new AtomicLong();

    @Autowired
    public AuthRateLimitFilter(ObjectMapper objectMapper,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.strict-max:15}") int strictMax,
            @Value("${app.rate-limit.session-max:120}") int sessionMax,
            @Value("${app.rate-limit.mail-max:5}") int mailMax,
            @Value("${app.rate-limit.order-max:20}") int orderMax,
            @Value("${app.rate-limit.window-seconds:60}") long windowSeconds) {
        this(objectMapper, enabled, strictMax, sessionMax, mailMax, orderMax, windowSeconds, Clock.systemUTC());
    }

    AuthRateLimitFilter(ObjectMapper objectMapper, boolean enabled, int strictMax, int sessionMax, int mailMax,
            int orderMax, long windowSeconds, Clock clock) {
        this.mailMax = mailMax;
        this.orderMax = orderMax;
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
        long retryAfter = tryAcquire(group.name() + ":" + ClientAddressFilter.rateLimitKey(exchange), limitOf(group));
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
                case "/api/orders" -> {
                    return Group.ORDER;
                }
                default -> {
                    return null;
                }
            }
        }
        if (HttpMethod.PUT.equals(method) && path.startsWith("/api/orders/")) return Group.ORDER;
        if (HttpMethod.DELETE.equals(method) && "/api/users/me".equals(path)) return Group.ACCOUNT_SECRETS;
        return null;
    }

    private int limitOf(Group group) {
        return switch (group) {
            case SESSION -> sessionMax;
            case MAIL -> mailMax;
            case ORDER -> orderMax;
            default -> strictMax;
        };
    }

    /** Returns 0 when the request may proceed, otherwise the seconds until it would be allowed. */
    long tryAcquire(String key, int max) {
        long now = clock.millis();
        sweep(now);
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

    /** Forgets clients that have gone quiet. Rate-limited itself, so a flood of new clients cannot make it the hot path. */
    private void sweep(long now) {
        if (hits.size() <= SWEEP_ABOVE) return;
        long last = lastSweep.get();
        if (now - last < SWEEP_EVERY_MILLIS || !lastSweep.compareAndSet(last, now)) return;
        hits.entrySet().removeIf(entry -> {
            Deque<Long> window = entry.getValue();
            synchronized (window) {
                Long newest = window.peekLast();
                return newest == null || now - newest > windowMillis;
            }
        });
    }

    private Mono<Void> tooMany(ServerWebExchange exchange, long retryAfterSeconds) {
        var response = exchange.getResponse();
        ApiErrorResponse error = ApiErrorResponse.create(HttpStatus.TOO_MANY_REQUESTS.value(), "RATE_LIMITED",
                "Too many attempts. Please wait a moment and try again.", exchange.getRequest().getURI().getRawPath());
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(error);
        } catch (JacksonException exception) {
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
