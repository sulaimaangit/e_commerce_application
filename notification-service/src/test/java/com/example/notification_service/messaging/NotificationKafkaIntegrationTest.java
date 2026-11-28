package com.example.notification_service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.notification_service.service.EmailSender;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"})
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {EventTopics.ORDER_EVENTS,
        EventTopics.ORDER_EVENTS + ".DLT", EventTopics.INVENTORY_EVENTS,
        EventTopics.INVENTORY_EVENTS + ".DLT", EventTopics.PAYMENT_EVENTS,
        EventTopics.PAYMENT_EVENTS + ".DLT", EventTopics.PRODUCT_EVENTS,
        EventTopics.PRODUCT_EVENTS + ".DLT"})
class NotificationKafkaIntegrationTest {
    @TestConfiguration
    static class TestBeans {
        @Bean @Primary RecordingEmailSender recordingEmailSender() { return new RecordingEmailSender(); }
    }

    static class RecordingEmailSender implements EmailSender {
        private final BlockingQueue<Email> sent = new LinkedBlockingQueue<>();
        @Override public void send(String recipient, String subject, String body) {
            sent.add(new Email(recipient, subject, body));
        }
        Email poll(Duration timeout) throws InterruptedException {
            return sent.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }
    }
    record Email(String recipient, String subject, String body) { }

    @Autowired EventPublisher eventPublisher;
    @Autowired RecordingEmailSender emailSender;
    @Autowired MockMvc mvc;

    @Test
    void consumesOrderStatusEventAndExposesCapabilities() throws Exception {
        eventPublisher.publish(EventTopics.ORDER_EVENTS, 321L,
                new SagaEvents.OrderStatusChanged(321L, "DELIVERED", "customer@example.com"));

        Email email = emailSender.poll(Duration.ofSeconds(10));
        assertThat(email).isNotNull();
        assertThat(email.recipient()).isEqualTo("customer@example.com");
        assertThat(email.subject()).isEqualTo("Order 321 is DELIVERED");

        mvc.perform(get("/api/notifications/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryMode").value("logger (development)"));
    }
}
