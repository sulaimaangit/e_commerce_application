package com.example.notification_service.messaging;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class OrderNotificationListener {
    private final NotificationService notificationService;
    private final ObjectMapper mapper;

    @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "notification-order-events")
    public void onOrderEvent(String message) throws Exception {
        EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
        if (!"OrderStatusChanged".equals(envelope.eventType())) return;
        notificationService.orderStatusChanged(
                EventPayloads.parse(envelope, SagaEvents.OrderStatusChanged.class, mapper));
    }
}
