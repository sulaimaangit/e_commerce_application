package com.example.payment_service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.payment_service.client.GatewayIntent;
import com.example.payment_service.client.PaymentGateway;
import com.example.ecommerce.events.EventPublisher;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PaymentServiceIntegrationTest {
    @Container static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }
    @TestConfiguration static class Mocks {
        @Bean @Primary PaymentGateway gateway() { return mock(PaymentGateway.class); }
        @Bean(name = "mockEventPublisher") @Primary EventPublisher events() { return mock(EventPublisher.class); }
    }
    @Autowired MockMvc mvc;
    @Autowired PaymentGateway gateway;

    @Test @WithMockUser(username = "payment-service", roles = "ADMIN")
    void createsPaymentIntentAndPersistsIt() throws Exception {
        when(gateway.createIntent(77L, new BigDecimal("25.00"), "INR", "order-77-attempt-1"))
                .thenReturn(new GatewayIntent("pi_test_77", "secret_77"));
        mvc.perform(post("/api/payments/internal/intents").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":77,"ownerEmail":"buyer@example.com","amount":25.00,"currency":"INR","idempotencyKey":"order-77-attempt-1"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.orderId").value(77))
                .andExpect(jsonPath("$.gatewayIntentId").value("pi_test_77"))
                .andExpect(jsonPath("$.status").value("REQUIRES_PAYMENT"));
    }

    @Test @WithMockUser(username = "payment-service", roles = "ADMIN")
    void rejectsNonIndianPaymentCurrency() throws Exception {
        mvc.perform(post("/api/payments/internal/intents").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":78,"ownerEmail":"buyer@example.com","amount":25.00,"currency":"USD","idempotencyKey":"order-78-attempt-1"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
