package com.example.order_service.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.ecommerce.events.EventEnvelope;
import com.example.ecommerce.events.EventPayloads;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.ProductDetails;
import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@EmbeddedKafka(partitions = 1, topics = {EventTopics.ORDER_EVENTS, EventTopics.INVENTORY_EVENTS,
        EventTopics.PAYMENT_EVENTS, EventTopics.PRODUCT_EVENTS,
        EventTopics.ORDER_EVENTS + ".DLT", EventTopics.INVENTORY_EVENTS + ".DLT",
        EventTopics.PAYMENT_EVENTS + ".DLT", EventTopics.PRODUCT_EVENTS + ".DLT"})
class OrderSagaKafkaApiTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @TestConfiguration
    static class SagaEmulators {
        @Bean(name = "mockProductCatalogClient") @Primary
        ProductCatalogClient productCatalogClient() { return mock(ProductCatalogClient.class); }
        @Bean @Lazy(false) InventoryEmulator inventoryEmulator(EventPublisher events, ObjectMapper mapper) {
            return new InventoryEmulator(events, mapper);
        }
        @Bean @Lazy(false) PaymentEmulator paymentEmulator(EventPublisher events, ObjectMapper mapper) {
            return new PaymentEmulator(events, mapper);
        }
    }

    static class InventoryEmulator {
        private final EventPublisher events;
        private final ObjectMapper mapper;
        InventoryEmulator(EventPublisher events, ObjectMapper mapper) { this.events = events; this.mapper = mapper; }
        @KafkaListener(topics = EventTopics.ORDER_EVENTS, groupId = "order-saga-test-inventory")
        void onOrder(String message) throws Exception {
            EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
            if ("OrderPlaced".equals(envelope.eventType())) {
                var event = EventPayloads.parse(envelope, SagaEvents.OrderPlaced.class, mapper);
                events.publish(EventTopics.INVENTORY_EVENTS, event.orderId(),
                        new SagaEvents.InventoryReserved(event.orderId()));
            }
        }
    }

    static class PaymentEmulator {
        private final EventPublisher events;
        private final ObjectMapper mapper;
        PaymentEmulator(EventPublisher events, ObjectMapper mapper) { this.events = events; this.mapper = mapper; }
        @KafkaListener(topics = EventTopics.PAYMENT_EVENTS, groupId = "order-saga-test-payment")
        void onPayment(String message) throws Exception {
            EventEnvelope envelope = mapper.readValue(message, EventEnvelope.class);
            if ("PaymentIntentRequested".equals(envelope.eventType())) {
                var event = EventPayloads.parse(envelope, SagaEvents.PaymentIntentRequested.class, mapper);
                events.publish(EventTopics.PAYMENT_EVENTS, event.orderId(), new SagaEvents.PaymentIntentCreated(
                        event.orderId(), 880L, event.idempotencyKey(), "pi_test_saga", "secret_test_saga"));
            }
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ProductCatalogClient catalog;
    @Autowired EventPublisher events;
    @Autowired ObjectMapper mapper;

    @Test
    @WithMockUser(username = "buyer@example.com")
    void orderApiCompletesInventoryAndPaymentIntentStepsOverKafka() throws Exception {
        when(catalog.findById(91L)).thenReturn(new ProductDetails(91L, "Kafka Mug", "Mug",
                new BigDecimal("9.25"), 0, "Example", "Kitchen", "Drinkware", null));
        mvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":91,\"quantity\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(2));
        String request = """
                {"items":[{"productId":91,"quantity":2,"unitPrice":0.01}]}
                """;
        String created = mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(18.50)).andReturn().getResponse().getContentAsString();
        Long orderId = mapper.readTree(created).get("id").asLong();

        String pendingPayment = awaitOrder(orderId, "pi_test_saga");
        assertThat(mapper.readTree(pendingPayment).get("paymentClientSecret").asString()).isEqualTo("secret_test_saga");
        events.publish(EventTopics.PAYMENT_EVENTS, orderId,
                new SagaEvents.PaymentSucceeded(orderId, 880L, "buyer@example.com"));
        awaitOrder(orderId, "CONFIRMED");

        mvc.perform(get("/api/orders/{id}", orderId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentIntentId").value("pi_test_saga"));
        mvc.perform(get("/api/cart")).andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(0));
    }

    private String awaitOrder(Long orderId, String expectedValue) throws Exception {
        long until = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        String json = "";
        while (System.nanoTime() < until) {
            json = mvc.perform(get("/api/orders/{id}", orderId)).andReturn().getResponse().getContentAsString();
            var body = mapper.readTree(json);
            if (expectedValue.equals(body.path("status").asString())
                    || expectedValue.equals(body.path("paymentIntentId").asString())) return json;
            TimeUnit.MILLISECONDS.sleep(100);
        }
        throw new AssertionError("Order " + orderId + " did not reach " + expectedValue + ": " + json);
    }
}
