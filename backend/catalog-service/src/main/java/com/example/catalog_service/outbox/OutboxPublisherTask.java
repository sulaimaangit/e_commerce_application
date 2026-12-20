package com.example.catalog_service.outbox;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "app.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class OutboxPublisherTask {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherTask.class);
    private static final int BATCH_SIZE = 10;

    private final OutboxEventRepository outboxEvents;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1500}")
    @Transactional
    public void publishBatch() {
        for (OutboxEvent event : outboxEvents.findDueForUpdate(Instant.now(), BATCH_SIZE)) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
                event.markPublished(Instant.now());
            } catch (InterruptedException exception) {
                recordFailure(event, exception);
                Thread.currentThread().interrupt();
                break;
            } catch (Exception exception) {
                recordFailure(event, exception);
            }
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void deleteOldPublishedEvents() {
        outboxEvents.deletePublishedBefore(Instant.now().minus(3, ChronoUnit.DAYS));
    }

    private void recordFailure(OutboxEvent event, Exception exception) {
        int attempt = event.recordFailure(Instant.now());
        log.warn("Outbox publish failed for row {} on attempt {} ({})",
                event.getId(), attempt, exception.getClass().getSimpleName());
    }
}
