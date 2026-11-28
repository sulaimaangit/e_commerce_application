package com.example.inventory_service.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.inventory_service.dto.ReservationItemRequest;
import com.example.inventory_service.dto.ReservationRequest;
import com.example.inventory_service.service.InventoryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class InventorySagaListener {
    private final InventoryService inventoryService;
    private final EventPublisher events;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.PRODUCT_EVENTS, groupId = "inventory-product-events")
    public void onProductEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        if (!"ProductCreated".equals(envelope.eventType())) return;
        var event = EventPayloads.parse(envelope, SagaEvents.ProductCreated.class, mapper);
        inventoryService.initializeStock(event.productId(), event.initialStock());
    }

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "inventory-order-events")
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "OrderPlaced" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderPlaced.class, mapper);
                reserve(event.orderId(), event.items());
            }
            case "OrderUpdated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderUpdated.class, mapper);
                reserve(event.orderId(), event.items());
            }
            case "OrderCancelled" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderCancelled.class, mapper);
                release(event.orderId());
            }
            default -> { }
        }
    }

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "inventory-payment-events")
    public void onPaymentEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "PaymentSucceeded" -> commitIfReserved(
                    EventPayloads.parse(envelope, SagaEvents.PaymentSucceeded.class, mapper).orderId());
            case "PaymentFailed" -> release(
                    EventPayloads.parse(envelope, SagaEvents.PaymentFailed.class, mapper).orderId());
            default -> { }
        }
    }

    private void reserve(Long orderId, List<SagaEvents.LineItem> lines) {
        try {
            inventoryService.reserve(new ReservationRequest(orderId,
                    lines.stream().map(line -> new ReservationItemRequest(line.productId(), line.quantity())).toList()));
            events.publish(EventTopics.INVENTORY_EVENTS, orderId, new SagaEvents.InventoryReserved(orderId));
        } catch (ResponseStatusException exception) {
            events.publish(EventTopics.INVENTORY_EVENTS, orderId,
                    new SagaEvents.InventoryReservationFailed(orderId, exception.getReason()));
        }
    }

    private void release(Long orderId) {
        try { inventoryService.release(orderId); }
        catch (ResponseStatusException exception) {
            if (exception.getStatusCode().value() != 404) throw exception;
        }
    }

    private void commitIfReserved(Long orderId) {
        var reservation = inventoryService.getReservation(orderId);
        if ("RESERVED".equals(reservation.status())) inventoryService.commit(orderId);
    }
}
