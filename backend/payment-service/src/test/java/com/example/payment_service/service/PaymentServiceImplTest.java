package com.example.payment_service.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.payment_service.client.GatewayIntent;
import com.example.payment_service.client.PaymentGateway;
import com.example.payment_service.dto.PaymentCreateRequest;
import com.example.payment_service.entity.Payment;
import com.example.payment_service.entity.PaymentStatus;
import com.example.payment_service.outbox.OutboxEventWriter;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.payment_service.repository.PaymentRepository;
import com.example.payment_service.repository.PaymentWebhookEventRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {
    @Mock PaymentRepository payments;
    @Mock PaymentWebhookEventRepository webhookEvents;
    @Mock PaymentGateway gateway;
    @Mock OutboxEventWriter outboxEvents;
    @Mock StripeWebhookVerifier verifier;
    @InjectMocks PaymentServiceImpl service;

    @Test
    void createsIntentWithAmountAndReturnsExistingIntentForDuplicateKey() {
        PaymentCreateRequest request = new PaymentCreateRequest(15L, "buyer@example.com",
                new BigDecimal("12.50"), "INR", "order-15-attempt-1");
        when(payments.findByIdempotencyKey(request.idempotencyKey())).thenReturn(Optional.empty());
        when(gateway.createIntent(15L, request.amount(), "INR", request.idempotencyKey()))
                .thenReturn(new GatewayIntent("pi_test_15", "pi_secret_15"));
        when(payments.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));
        var created = service.createIntent(request);
        assertThat(created.status()).isEqualTo(PaymentStatus.REQUIRES_PAYMENT.name());
        assertThat(created.gatewayIntentId()).isEqualTo("pi_test_15");
        assertThat(created.clientSecret()).isEqualTo("pi_secret_15");

        Payment existing = new Payment();
        existing.setOrderId(15L); existing.setOwnerEmail("buyer@example.com");
        existing.setAmount(request.amount()); existing.setCurrency("INR");
        existing.setStatus(PaymentStatus.REQUIRES_PAYMENT); existing.setGatewayIntentId("pi_test_15");
        existing.setClientSecret("pi_secret_15"); existing.setIdempotencyKey(request.idempotencyKey());
        when(payments.findByIdempotencyKey(request.idempotencyKey())).thenReturn(Optional.of(existing));
        assertThat(service.createIntent(request).gatewayIntentId()).isEqualTo("pi_test_15");
        verify(gateway).createIntent(15L, request.amount(), "INR", request.idempotencyKey());
        verify(outboxEvents, never()).publish(any(), any(), any());
    }

    @Test
    void sagaIntentQueuesCreatedEventWithThePersistedPayment() {
        PaymentCreateRequest request = new PaymentCreateRequest(16L, "buyer@example.com",
                new BigDecimal("14.00"), "INR", "order-16-attempt-1");
        when(payments.findByIdempotencyKey(request.idempotencyKey())).thenReturn(Optional.empty());
        when(gateway.createIntent(16L, request.amount(), "INR", request.idempotencyKey()))
                .thenReturn(new GatewayIntent("pi_test_16", "secret_16"));
        when(payments.save(any(Payment.class))).thenAnswer(call -> {
            Payment payment = call.getArgument(0);
            payment.setId(116L);
            return payment;
        });

        service.createSagaIntent(request);

        verify(outboxEvents).publish(eq(EventTopics.PAYMENT_EVENTS), eq(16L), any(SagaEvents.PaymentIntentCreated.class));
    }

    @Test
    void failedSagaIntentQueuesFailureEventForRetryingOrder() {
        PaymentCreateRequest request = new PaymentCreateRequest(17L, "buyer@example.com",
                new BigDecimal("15.00"), "INR", "order-17-attempt-1");
        when(payments.findByIdempotencyKey(request.idempotencyKey())).thenReturn(Optional.empty());
        when(gateway.createIntent(17L, request.amount(), "INR", request.idempotencyKey()))
                .thenThrow(new IllegalStateException("gateway unavailable"));

        service.createSagaIntent(request);

        verify(outboxEvents).publish(eq(EventTopics.PAYMENT_EVENTS), eq(17L), any(SagaEvents.PaymentIntentFailed.class));
        verify(payments, never()).save(any(Payment.class));
    }
}
