package com.example.order_service.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.repository.ProcessedEventRepository;
import com.example.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
@Lazy(false)
@RequiredArgsConstructor
public class OrderSagaListener {
    private final OrderService orderService;
    private final ProcessedEventRepository processedEvents;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.INVENTORY_EVENTS, groupId = "order-inventory-events", concurrency = "1")
    @Transactional
    public void onInventoryEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "InventoryReserved" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.InventoryReserved.class, mapper);
                processOnce(envelope, () -> orderService.inventoryReserved(event.orderId()));
            }
            case "InventoryReservationFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.InventoryReservationFailed.class, mapper);
                processOnce(envelope,
                        () -> orderService.inventoryReservationFailed(event.orderId(), event.reason()));
            }
            default -> { }
        }
    }

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "order-payment-events", concurrency = "1")
    @Transactional
    public void onPaymentEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "PaymentIntentCreated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentCreated.class, mapper);
                processOnce(envelope, () -> orderService.paymentIntentCreated(event.orderId(), event.paymentId(),
                        event.idempotencyKey(), event.gatewayIntentId(), event.clientSecret(), event.paymentMethod(),
                        event.provider()));
            }
            case "PaymentIntentFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentFailed.class, mapper);
                processOnce(envelope, () -> orderService.paymentIntentFailed(event.orderId(), event.reason()));
            }
            case "PaymentSucceeded" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentSucceeded.class, mapper);
                processOnce(envelope, () -> orderService.paymentSucceeded(event.orderId(), event.paymentId(),
                        event.paymentMethod(), event.paidAt()));
            }
            case "PaymentFailed" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentFailed.class, mapper);
                processOnce(envelope, () -> orderService.paymentFailed(event.orderId(), event.paymentId()));
            }
            case "PaymentCancelled" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentCancelled.class, mapper);
                processOnce(envelope, () -> orderService.paymentCancelled(event.orderId(), event.paymentId()));
            }
            case "PaymentRefunded" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentRefunded.class, mapper);
                processOnce(envelope, () -> orderService.paymentRefunded(event.orderId(), event.paymentId(),
                        event.amount(), event.refundedAt()));
            }
            default -> { }
        }
    }

    private void processOnce(EventEnvelope envelope, Runnable action) {
        if (processedEvents.claimIfNew(envelope.eventId())) action.run();
    }
}
