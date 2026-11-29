package com.example.order_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.KafkaEventConfiguration;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@Import({EventPublisher.class, KafkaEventConfiguration.class})
public class OrderServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
