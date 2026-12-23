package com.example.order_service.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order_service.payment.client.GatewayIntent;
import com.example.order_service.payment.client.PaymentGateway;
import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.payment.repository.PaymentRepository;
import com.example.order_service.payment.repository.PaymentWebhookEventRepository;
import com.example.order_service.outbox.OutboxEventRepository;
import com.example.order_service.payment.service.PaymentService;
import com.example.order_service.payment.service.StripeWebhookVerifier;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

@SpringBootTest(properties = {"spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "app.outbox.enabled=false"})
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
        @Bean @Primary StripeWebhookVerifier webhookVerifier() { return mock(StripeWebhookVerifier.class); }
    }
    @Autowired MockMvc mvc;
    @Autowired PaymentGateway gateway;
    @Autowired PaymentService paymentService;
    @Autowired PaymentRepository payments;
    @Autowired PaymentWebhookEventRepository webhookEvents;
    @Autowired OutboxEventRepository outboxEvents;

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

    @Test
    @WithMockUser(username = "payment-service", roles = "ADMIN")
    void duplicatePaymentRequestReplaysStoredResponseWithoutCallingGatewayAgain() throws Exception {
        when(gateway.createIntent(79L, new BigDecimal("25.00"), "INR", "order-79-attempt-1"))
                .thenReturn(new GatewayIntent("pi_test_79", "secret_79"));
        UUID key = UUID.randomUUID();
        String request = paymentRequest(79L, "25.00");

        var first = createPayment(key, request);
        var repeated = createPayment(key, request);

        assertThat(repeated.getResponse().getStatus()).isEqualTo(201);
        assertThat(repeated.getResponse().getContentAsString())
                .isEqualTo(first.getResponse().getContentAsString());
        verify(gateway, times(1)).createIntent(79L, new BigDecimal("25.00"), "INR", "order-79-attempt-1");
        assertThat(payments.findTopByOrderIdOrderByCreatedAtDesc(79L)).isPresent();
    }

    @Test
    @WithMockUser(username = "payment-service", roles = "ADMIN")
    void reusingPaymentKeyForDifferentRequestReturns422() throws Exception {
        when(gateway.createIntent(80L, new BigDecimal("25.00"), "INR", "order-80-attempt-1"))
                .thenReturn(new GatewayIntent("pi_test_80", "secret_80"));
        UUID key = UUID.randomUUID();

        createPayment(key, paymentRequest(80L, "25.00"));
        mvc.perform(post("/api/payments/internal/intents").with(user("payment-service").roles("ADMIN"))
                        .header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentRequest(80L, "26.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        verify(gateway, times(1)).createIntent(80L, new BigDecimal("25.00"), "INR", "order-80-attempt-1");
    }

    @Test
    void concurrentDuplicatePaymentRequestReturnsRetryableConflict() throws Exception {
        CountDownLatch gatewayEntered = new CountDownLatch(1);
        CountDownLatch allowGatewayResponse = new CountDownLatch(1);
        when(gateway.createIntent(81L, new BigDecimal("25.00"), "INR", "order-81-attempt-1"))
                .thenAnswer(invocation -> {
                    gatewayEntered.countDown();
                    if (!allowGatewayResponse.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release payment test");
                    }
                    return new GatewayIntent("pi_test_81", "secret_81");
                });
        UUID key = UUID.randomUUID();
        String request = paymentRequest(81L, "25.00");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> first = executor.submit(() -> createPayment(key, request).getResponse().getStatus());
            assertThat(gatewayEntered.await(5, TimeUnit.SECONDS)).isTrue();

            mvc.perform(post("/api/payments/internal/intents").with(user("payment-service").roles("ADMIN"))
                            .header("Idempotency-Key", key.toString())
                            .contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isConflict())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(jsonPath("$.code").value("CONFLICT"));

            allowGatewayResponse.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(201);
        } finally {
            allowGatewayResponse.countDown();
            executor.shutdownNow();
        }
        verify(gateway, times(1)).createIntent(81L, new BigDecimal("25.00"), "INR", "order-81-attempt-1");
    }

    @Test
    void duplicateStripeWebhookEventIsProcessedOnce() throws Exception {
        when(gateway.createIntent(82L, new BigDecimal("25.00"), "INR", "order-82-attempt-1"))
                .thenReturn(new GatewayIntent("pi_test_82", "secret_82"));
        var intent = paymentService.createIntent(new PaymentCreateRequest(82L, "buyer@example.com",
                new BigDecimal("25.00"), "INR", "order-82-attempt-1"));
        long outboxCount = outboxEvents.count();
        String eventId = "evt_" + UUID.randomUUID();
        String payload = """
                {"id":"%s","type":"payment_intent.succeeded","data":{"object":{"id":"pi_test_82"}}}
                """.formatted(eventId);

        mvc.perform(post("/api/payments/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        mvc.perform(post("/api/payments/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());

        assertThat(outboxEvents.count()).isEqualTo(outboxCount + 1);
        assertThat(outboxEvents.findAll().stream()
                .filter(event -> event.getEventType().equals("PaymentSucceeded"))).hasSize(1);
        assertThat(webhookEvents.existsById(eventId)).isTrue();
        assertThat(payments.findById(intent.id()).orElseThrow().getStatus().name()).isEqualTo("SUCCEEDED");
    }

    private org.springframework.test.web.servlet.MvcResult createPayment(UUID key, String request) throws Exception {
        return mvc.perform(post("/api/payments/internal/intents").with(user("payment-service").roles("ADMIN"))
                        .header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andReturn();
    }

    private String paymentRequest(long orderId, String amount) {
        return """
                {"orderId":%d,"ownerEmail":"buyer@example.com","amount":%s,"currency":"INR","idempotencyKey":"order-%d-attempt-1"}
                """.formatted(orderId, amount, orderId);
    }
}
