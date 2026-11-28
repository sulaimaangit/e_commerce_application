package com.example.cart_service.messaging;

import com.example.cart_service.service.CartService;
import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class CartPaymentListener {
    private final CartService cartService;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "cart-payment-events")
    public void onPaymentEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        if (!"PaymentSucceeded".equals(envelope.eventType())) return;
        SagaEvents.PaymentSucceeded event = EventPayloads.parse(envelope, SagaEvents.PaymentSucceeded.class, mapper);
        cartService.clear(event.ownerEmail());
    }
}
