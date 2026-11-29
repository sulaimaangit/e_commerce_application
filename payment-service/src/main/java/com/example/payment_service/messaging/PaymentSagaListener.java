package com.example.payment_service.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.payment_service.dto.PaymentCreateRequest;
import com.example.payment_service.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@Lazy(false)
@RequiredArgsConstructor
public class PaymentSagaListener {
    private final PaymentService paymentService;
    private final EventPublisher events;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "payment-commands", concurrency = "1")
    public void onPaymentCommand(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "PaymentIntentRequested" -> createIntent(envelope);
            case "PaymentCancellationRequested" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentCancellationRequested.class, mapper);
                paymentService.cancelOrRefund(event.paymentId());
            }
            default -> { }
        }
    }

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "payment-orders", concurrency = "1")
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "OrderUpdated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderUpdated.class, mapper);
                if (event.previousPaymentId() != null) paymentService.cancelOrRefund(event.previousPaymentId());
            }
            case "OrderCancelled" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderCancelled.class, mapper);
                if (event.paymentId() != null) paymentService.cancelOrRefund(event.paymentId());
            }
            default -> { }
        }
    }

    private void createIntent(EventEnvelope envelope) {
        var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentRequested.class, mapper);
        try {
            var payment = paymentService.createIntent(new PaymentCreateRequest(event.orderId(), event.ownerEmail(),
                    event.amount(), event.currency(), event.idempotencyKey()));
            events.publish(EventTopics.PAYMENT_EVENTS, event.orderId(), new SagaEvents.PaymentIntentCreated(
                    event.orderId(), payment.id(), event.idempotencyKey(), payment.gatewayIntentId(),
                    payment.clientSecret()));
        } catch (RuntimeException exception) {
            events.publish(EventTopics.PAYMENT_EVENTS, event.orderId(),
                    new SagaEvents.PaymentIntentFailed(event.orderId(), "Payment intent creation failed"));
        }
    }
}
