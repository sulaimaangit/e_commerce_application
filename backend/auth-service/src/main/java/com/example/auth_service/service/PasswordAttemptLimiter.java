package com.example.auth_service.service;

import com.example.auth_service.exception.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limits password guessing per account. The gateway limits each address, but guesses at one account can come from many
 * addresses. Two sliding windows: a low limit for one client on one account, and a higher one for the account as a
 * whole, so that a single stranger cannot lock the owner out.
 *
 * <p>An attempt is counted before the password is checked and given back if it was right, so parallel guesses cannot
 * slip past. Addresses without an account are counted the same way: being limited says nothing about who exists.
 * Counters are in memory, per instance, like the gateway's.
 */
@Component
public class PasswordAttemptLimiter {
    private static final int SWEEP_ABOVE = 10_000;
    private static final long SWEEP_EVERY_MILLIS = 5_000;

    private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();
    private final AtomicLong lastSweep = new AtomicLong();
    private final int perClient;
    private final int perAccount;
    private final long windowMillis;
    private final Clock clock;

    @Autowired
    public PasswordAttemptLimiter(@Value("${app.auth.password-attempts.per-client:10}") int perClient,
            @Value("${app.auth.password-attempts.per-account:50}") int perAccount,
            @Value("${app.auth.password-attempts.window:PT15M}") Duration window) {
        this(perClient, perAccount, window, Clock.systemUTC());
    }

    PasswordAttemptLimiter(int perClient, int perAccount, Duration window, Clock clock) {
        this.perClient = perClient;
        this.perAccount = perAccount;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    /** Counts an attempt, or answers 429 if this client or this account has had too many. */
    public void attempt(String account, String client) {
        long now = clock.millis();
        sweep(now);
        long wait = acquire(clientKey(account, client), perClient, now);
        if (wait == 0) wait = acquire(accountKey(account), perAccount, now);
        if (wait > 0) {
            long minutes = (wait + 59) / 60;
            throw ApiException.tooManyRequests("Too many attempts. Please wait " + minutes
                    + (minutes == 1 ? " minute" : " minutes") + " and try again.", wait);
        }
    }

    /** The password was right: this client starts afresh, and the attempt no longer counts against the account. */
    public void succeeded(String account, String client) {
        attempts.remove(clientKey(account, client));
        Deque<Long> window = attempts.get(accountKey(account));
        if (window == null) return;
        synchronized (window) {
            window.pollLast();
        }
    }

    /** 0 if the attempt was counted, otherwise the seconds until another one is allowed. */
    private long acquire(String key, int max, long now) {
        Deque<Long> window = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= windowMillis) window.pollFirst();
            if (window.size() >= max) return Math.max(1, (window.peekFirst() + windowMillis - now + 999) / 1000);
            window.addLast(now);
            return 0;
        }
    }

    private void sweep(long now) {
        if (attempts.size() <= SWEEP_ABOVE) return;
        long last = lastSweep.get();
        if (now - last < SWEEP_EVERY_MILLIS || !lastSweep.compareAndSet(last, now)) return;
        attempts.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                Long newest = entry.getValue().peekLast();
                return newest == null || now - newest >= windowMillis;
            }
        });
    }

    private static String clientKey(String account, String client) {
        return "client:" + client + "|" + account;
    }

    private static String accountKey(String account) {
        return "account:" + account;
    }
}
