package com.example.payment_service.idempotency;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IdempotencyCleanupTask {
    private static final Logger log = LoggerFactory.getLogger(IdempotencyCleanupTask.class);
    private final IdempotencyKeyStore store;

    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void deleteExpired() {
        int deleted = store.deleteExpired();
        if (deleted > 0) {
            log.info("Deleted {} expired payment idempotency records", deleted);
        }
    }
}
