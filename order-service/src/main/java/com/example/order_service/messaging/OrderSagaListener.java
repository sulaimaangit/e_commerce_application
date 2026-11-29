package com.example.order_service.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Lazy(false)
@RequiredArgsConstructor
public class OrderSagaListener {
    private final OrderService orderService;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.INVENTORY_EVENTS, groupId = "order-inventory-events", concurrency = "1")
    public void onInventoryEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "InventoryReserved" -> orderService.inventoryReserved(
                    EventPayloads.parse(envelope, SagaEvents.InventoryReserved.class, mapper).orderId());
            case "InventoryReservationFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.InventoryReservationFailed.class, mapper);
                orderService.inventoryReservationFailed(event.orderId(), event.reason());
            }
            default -> { }
        }
    }

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "order-payment-events", concurrency = "1")
    public void onPaymentEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "PaymentIntentCreated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentCreated.class, mapper);
                orderService.paymentIntentCreated(event.orderId(), event.paymentId(), event.idempotencyKey(),
                        event.gatewayIntentId(), event.clientSecret());
            }
            case "PaymentIntentFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentFailed.class, mapper);
                orderService.paymentIntentFailed(event.orderId(), event.reason());
            }
            case "PaymentSucceeded" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentSucceeded.class, mapper);
                orderService.paymentSucceeded(event.orderId(), event.paymentId());
            }
            case "PaymentFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentFailed.class, mapper);
                orderService.paymentFailed(event.orderId(), event.paymentId());
            }
            default -> { }
        }
    }
}
