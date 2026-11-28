package com.example.notification_service;

import com.example.ecommerce.events.KafkaEventConfiguration;
import com.example.ecommerce.events.EventPublisher;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({EventPublisher.class, KafkaEventConfiguration.class})
public class NotificationServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
