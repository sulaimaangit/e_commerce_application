package com.example.catalog_service;

import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.KafkaEventConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({EventPublisher.class, KafkaEventConfiguration.class})
public class CatalogServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CatalogServiceApplication.class, args);
    }
}
