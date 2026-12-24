package com.example.auth_service.service;

import com.example.auth_service.repository.RefreshTokenSessionRepo;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes sign-in sessions a day after they expired. Until then rotated and revoked rows are needed: they are how the
 * reuse of a stolen token is noticed. Without this the table grows by a row for every token refresh, for ever.
 */
// not lazy: the service starts with lazy initialisation, which would otherwise never register the schedule
@Lazy(false)
@Component
public class RefreshTokenCleanup {
    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanup.class);
    static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(1);

    private final RefreshTokenSessionRepo sessions;

    public RefreshTokenCleanup(RefreshTokenSessionRepo sessions) {
        this.sessions = sessions;
    }

    @Scheduled(cron = "${app.auth.session-cleanup-cron:0 45 3 * * *}", zone = "Asia/Kolkata")
    public void purge() {
        int removed = sessions.deleteExpiredBefore(Instant.now().minus(KEEP_AFTER_EXPIRY));
        if (removed > 0) log.info("Removed {} expired sign-in sessions", removed);
    }
}
