package com.example.catalog_service.outbox;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class OutboxEventWriter {
    private final OutboxEventRepository outboxEvents;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, Long aggregateId, Object event) {
        String eventType = event.getClass().getSimpleName();
        Instant now = Instant.now();
        String payload;
        try {
            EventEnvelope envelope = new EventEnvelope(UUID.randomUUID().toString(), eventType,
                    aggregateId.toString(), now, objectMapper.writeValueAsString(event));
            payload = objectMapper.writeValueAsString(envelope);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize outbox event " + eventType, exception);
        }
        outboxEvents.save(new OutboxEvent(event instanceof SagaEvents.InventoryAdjusted ? "Product" : aggregateType(topic),
                aggregateId.toString(), topic,
                eventType, payload, now));
    }

    private String aggregateType(String topic) {
        return switch (topic) {
            case EventTopics.ORDER_EVENTS, EventTopics.INVENTORY_EVENTS, EventTopics.PAYMENT_EVENTS -> "Order";
            case EventTopics.PRODUCT_EVENTS -> "Product";
            default -> throw new IllegalArgumentException("Unsupported outbox topic");
        };
    }
}
