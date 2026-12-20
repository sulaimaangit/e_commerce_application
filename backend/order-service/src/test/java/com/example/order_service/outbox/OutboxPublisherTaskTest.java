package com.example.order_service.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTaskTest {
    @Mock OutboxEventRepository outboxEvents;
    @Mock KafkaTemplate<String, String> kafkaTemplate;
    @InjectMocks OutboxPublisherTask publisher;

    @Test
    void retriesAnUnpublishedEventAfterKafkaRecovers() {
        OutboxEvent event = new OutboxEvent("Order", "42", "ecommerce.order.events",
                "OrderPlaced", "{\"eventId\":\"stable-event-id\"}", Instant.now());
        CompletableFuture<SendResult<String, String>> failedSend = new CompletableFuture<>();
        failedSend.completeExceptionally(new IllegalStateException("broker unavailable"));
        CompletableFuture<SendResult<String, String>> restoredSend = CompletableFuture.completedFuture(null);
        when(outboxEvents.findDueForUpdate(any(Instant.class), eq(10))).thenReturn(List.of(event));
        when(kafkaTemplate.send("ecommerce.order.events", "42", event.getPayload()))
                .thenReturn(failedSend, restoredSend);

        publisher.publishBatch();

        assertThat(event.getAttempts()).isEqualTo(1);
        assertThat(event.getPublishedAt()).isNull();
        assertThat(event.getNextAttemptAt()).isAfter(Instant.now());

        publisher.publishBatch();

        assertThat(event.getPublishedAt()).isNotNull();
        assertThat(event.getAttempts()).isEqualTo(1);
        verify(kafkaTemplate, times(2))
                .send("ecommerce.order.events", "42", "{\"eventId\":\"stable-event-id\"}");
    }
}
