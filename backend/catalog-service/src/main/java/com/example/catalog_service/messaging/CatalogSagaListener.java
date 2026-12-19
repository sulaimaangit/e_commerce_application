package com.example.catalog_service.messaging;

import com.example.catalog_service.service.CatalogService;
import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Lazy(false)
@RequiredArgsConstructor
public class CatalogSagaListener {
    private final CatalogService catalogService;
    private final EventPublisher eventPublisher;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "catalog-order-events", concurrency = "1")
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "OrderPlaced" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderPlaced.class, mapper);
                publishReservation(envelope, event.orderId(), event.items());
            }
            case "OrderUpdated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderUpdated.class, mapper);
                publishReservation(envelope, event.orderId(), event.items());
            }
            default -> { }
        }
    }

    private void publishReservation(EventEnvelope envelope, Long orderId, java.util.List<SagaEvents.LineItem> items) {
        boolean reserved;
        String reason = "Insufficient stock";
        try {
            reserved = catalogService.reserve(items);
        } catch (RuntimeException exception) {
            reserved = false;
            reason = exception.getMessage() == null ? "Product inventory unavailable" : exception.getMessage();
        }
        if (reserved) {
            eventPublisher.publish(EventTopics.INVENTORY_EVENTS, orderId, new SagaEvents.InventoryReserved(orderId));
        } else {
            eventPublisher.publish(EventTopics.INVENTORY_EVENTS, orderId,
                    new SagaEvents.InventoryReservationFailed(orderId, reason));
        }
    }
}
