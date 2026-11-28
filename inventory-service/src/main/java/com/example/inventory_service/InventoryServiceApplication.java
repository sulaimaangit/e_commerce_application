package com.example.inventory_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.KafkaEventConfiguration;

@SpringBootApplication
@Import({EventPublisher.class, KafkaEventConfiguration.class})
public class InventoryServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }
}
