package com.example.payment_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.KafkaEventConfiguration;

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
@Import({EventPublisher.class, KafkaEventConfiguration.class})
public class PaymentServiceApplication {
    public static void main(String[] args) { SpringApplication.run(PaymentServiceApplication.class, args); }
}
