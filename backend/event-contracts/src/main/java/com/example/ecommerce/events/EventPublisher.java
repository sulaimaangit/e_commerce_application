package com.example.ecommerce.events;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class EventPublisher {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public void publish(String topic, Long aggregateId, Object event) {
        try {
            EventEnvelope envelope = new EventEnvelope(UUID.randomUUID().toString(),
                    event.getClass().getSimpleName(), aggregateId.toString(), Instant.now(),
                    objectMapper.writeValueAsString(event));
            kafkaTemplate.send(topic, aggregateId.toString(), objectMapper.writeValueAsString(envelope))
                    .get(10, TimeUnit.SECONDS);
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Could not serialize event " + event.getClass().getSimpleName(), exception);
        }
    }
}
