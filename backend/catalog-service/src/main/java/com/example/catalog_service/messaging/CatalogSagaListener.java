package com.example.catalog_service.messaging;

import com.example.catalog_service.service.CatalogService;
import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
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
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "catalog-order-events", concurrency = "1")
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "OrderPlaced" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderPlaced.class, mapper);
                catalogService.reserveAndPublish(envelope.eventId(), event.orderId(), event.items());
            }
            case "OrderUpdated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderUpdated.class, mapper);
                catalogService.reserveAndPublish(envelope.eventId(), event.orderId(), event.items());
            }
            case "OrderStatusChanged" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderStatusChanged.class, mapper);
                if ("CONFIRMED".equals(event.status())) {
                    catalogService.commitReservation(envelope.eventId(), event.orderId());
                }
            }
            case "OrderCancelled" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderCancelled.class, mapper);
                catalogService.releaseReservation(envelope.eventId(), event.orderId());
            }
            default -> { }
        }
    }
}
