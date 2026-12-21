package com.example.auth_service.service;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes e-mail tokens that expired, or were used, more than seven days ago. Runs nightly (Asia/Kolkata). */
// not lazy: the service starts with lazy initialisation, which would otherwise never register the schedule
@Lazy(false)
@Component
public class EmailTokenCleanup {
    private static final Logger log = LoggerFactory.getLogger(EmailTokenCleanup.class);
    static final Duration RETENTION = Duration.ofDays(7);

    private final EmailTokenService tokens;

    public EmailTokenCleanup(EmailTokenService tokens) {
        this.tokens = tokens;
    }

    @Scheduled(cron = "${app.auth.token-cleanup-cron:0 30 3 * * *}", zone = "Asia/Kolkata")
    public void purge() {
        int removed = tokens.purge(RETENTION);
        if (removed > 0) log.info("Removed {} expired or used email tokens", removed);
    }
}
