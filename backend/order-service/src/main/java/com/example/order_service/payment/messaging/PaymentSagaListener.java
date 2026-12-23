package com.example.order_service.payment.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.repository.ProcessedEventRepository;
import com.example.order_service.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
@Lazy(false)
@RequiredArgsConstructor
public class PaymentSagaListener {
    private final PaymentService paymentService;
    private final ProcessedEventRepository processedEvents;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "payment-commands", concurrency = "1")
    @Transactional
    public void onPaymentCommand(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "PaymentIntentRequested" -> createIntent(envelope);
            case "PaymentCancellationRequested" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentCancellationRequested.class, mapper);
                processOnce(envelope, () -> paymentService.cancelOrRefund(event.paymentId()));
            }
            default -> { }
        }
    }

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "payment-orders", concurrency = "1")
    @Transactional
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        switch (envelope.eventType()) {
            case "OrderUpdated" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderUpdated.class, mapper);
                if (event.previousPaymentId() != null) {
                    processOnce(envelope, () -> paymentService.cancelOrRefund(event.previousPaymentId()));
                }
            }
            case "OrderCancelled" -> {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderCancelled.class, mapper);
                if (event.paymentId() != null) {
                    processOnce(envelope, () -> paymentService.cancelOrRefund(event.paymentId()));
                }
            }
            default -> { }
        }
    }

    private void createIntent(EventEnvelope envelope) {
        var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentRequested.class, mapper);
        processOnce(envelope, () -> paymentService.createSagaIntent(new PaymentCreateRequest(event.orderId(),
                event.ownerEmail(), event.amount(), event.currency(), event.idempotencyKey(), event.paymentMethod())));
    }

    /**
     * The processed-event table is shared with the order listeners in this service, so payment claims its own
     * prefixed key: an event that both sides handle is then processed once by each.
     */
    private void processOnce(EventEnvelope envelope, Runnable action) {
        if (processedEvents.claimIfNew(CLAIM_PREFIX + envelope.eventId())) action.run();
    }

    static final String CLAIM_PREFIX = "payment:";
}
