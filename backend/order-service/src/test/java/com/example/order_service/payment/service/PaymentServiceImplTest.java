package com.example.order_service.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.order_service.payment.client.GatewayIntent;
import com.example.order_service.payment.client.PaymentGateway;
import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.payment.entity.Payment;
import com.example.order_service.payment.entity.PaymentStatus;
import com.example.order_service.outbox.OutboxEventWriter;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.payment.repository.PaymentRepository;
import com.example.order_service.payment.repository.PaymentWebhookEventRepository;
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

    private Payment payment(PaymentStatus status) {
        Payment payment = new Payment();
        payment.setId(50L); payment.setOrderId(60L); payment.setOwnerEmail("buyer@example.com");
        payment.setAmount(new BigDecimal("900.00")); payment.setCurrency("INR");
        payment.setStatus(status); payment.setGatewayIntentId("pi_test_50");
        return payment;
    }

    @Test
    void storesTheChosenPaymentMethodAndProviderAndDefaultsToCardWhenMissing() {
        when(gateway.name()).thenReturn("stripe");
        when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(gateway.createIntent(any(), any(), any(), any())).thenReturn(new GatewayIntent("pi_1", "s_1"));
        when(payments.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));

        var upi = service.createIntent(new PaymentCreateRequest(21L, "buyer@example.com",
                new BigDecimal("10.00"), "INR", "k-21", "upi"));
        var legacy = service.createIntent(new PaymentCreateRequest(22L, "buyer@example.com",
                new BigDecimal("10.00"), "INR", "k-22"));
        var odd = service.createIntent(new PaymentCreateRequest(23L, "buyer@example.com",
                new BigDecimal("10.00"), "INR", "k-23", "bitcoin"));

        assertThat(upi.paymentMethod()).isEqualTo("UPI");
        assertThat(upi.provider()).isEqualTo("stripe");
        assertThat(legacy.paymentMethod()).isEqualTo("CARD");
        assertThat(odd.paymentMethod()).isEqualTo("UNKNOWN");
    }

    @Test
    void sagaIntentCreatedEventCarriesMethodAndProvider() {
        when(gateway.name()).thenReturn("stub");
        when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(gateway.createIntent(any(), any(), any(), any())).thenReturn(new GatewayIntent("pi_test_9", "s_9"));
        when(payments.save(any(Payment.class))).thenAnswer(call -> { Payment p = call.getArgument(0); p.setId(9L); return p; });

        service.createSagaIntent(new PaymentCreateRequest(31L, "buyer@example.com", new BigDecimal("10.00"), "INR",
                "k-31", "NET_BANKING"));

        var captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(eq(EventTopics.PAYMENT_EVENTS), eq(31L), captor.capture());
        var event = (SagaEvents.PaymentIntentCreated) captor.getValue();
        assertThat(event.paymentMethod()).isEqualTo("NET_BANKING");
        assertThat(event.provider()).isEqualTo("stub");
    }

    @Test
    void cancellingAnUnpaidPaymentPublishesPaymentCancelled() {
        Payment unpaid = payment(PaymentStatus.REQUIRES_PAYMENT);
        when(payments.findById(50L)).thenReturn(Optional.of(unpaid));

        service.cancelOrRefund(50L);

        assertThat(unpaid.getStatus()).isEqualTo(PaymentStatus.CANCELED);
        verify(outboxEvents).publish(EventTopics.PAYMENT_EVENTS, 60L, new SagaEvents.PaymentCancelled(60L, 50L));
    }

    @Test
    void refundingASucceededPaymentRecordsRefundDetailsAndPublishesPaymentRefunded() {
        Payment paid = payment(PaymentStatus.SUCCEEDED);
        when(payments.findById(50L)).thenReturn(Optional.of(paid));
        when(gateway.refund(any(), any())).thenReturn("re_test_1");

        service.cancelOrRefund(50L);

        assertThat(paid.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(paid.getRefundStatus()).isEqualTo("REFUNDED");
        assertThat(paid.getRefundAmount()).isEqualByComparingTo("900.00");
        assertThat(paid.getRefundReference()).isEqualTo("re_test_1");
        assertThat(paid.getRefundedAt()).isNotNull();
        var captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(eq(EventTopics.PAYMENT_EVENTS), eq(60L), captor.capture());
        var event = (SagaEvents.PaymentRefunded) captor.getValue();
        assertThat(event.amount()).isEqualByComparingTo("900.00");
        assertThat(event.refundedAt()).isNotNull();
    }

    @Test
    void stubSimulationCompletesTheOwnersUnpaidPaymentAndPublishesPaymentSucceeded() {
        Payment unpaid = payment(PaymentStatus.REQUIRES_PAYMENT);
        unpaid.setPaymentMethod(com.example.order_service.payment.entity.PaymentMethod.CARD);
        when(gateway.name()).thenReturn("stub");
        when(payments.findTopByOrderIdOrderByCreatedAtDesc(60L)).thenReturn(Optional.of(unpaid));

        var response = service.simulateSuccess(60L, "Buyer@Example.com");

        assertThat(response.status()).isEqualTo("SUCCEEDED");
        assertThat(unpaid.getPaidAt()).isNotNull();
        var captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(outboxEvents).publish(eq(EventTopics.PAYMENT_EVENTS), eq(60L), captor.capture());
        assertThat(captor.getValue()).isInstanceOf(SagaEvents.PaymentSucceeded.class);
    }

    @Test
    void stubSimulationIsRefusedForAnotherUserAndForTheStripeProvider() {
        Payment unpaid = payment(PaymentStatus.REQUIRES_PAYMENT);
        when(gateway.name()).thenReturn("stub");
        when(payments.findTopByOrderIdOrderByCreatedAtDesc(60L)).thenReturn(Optional.of(unpaid));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.simulateSuccess(60L, "other@example.com"))
                .hasMessageContaining("Payment not found");

        when(gateway.name()).thenReturn("stripe");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.simulateSuccess(60L, "buyer@example.com"))
                .hasMessageContaining("Not found");
        assertThat(unpaid.getStatus()).isEqualTo(PaymentStatus.REQUIRES_PAYMENT);
        verify(outboxEvents, never()).publish(any(), any(), any());
    }

    @Test
    void aDeclinedAttemptLeavesThePaymentOpenSoTheCustomerCanRetry() {
        Payment unpaid = payment(PaymentStatus.REQUIRES_PAYMENT);
        PaymentServiceImpl withMapper = new PaymentServiceImpl(payments, webhookEvents, gateway, outboxEvents,
                verifier, tools.jackson.databind.json.JsonMapper.builder().build(), null);
        when(webhookEvents.insertIfNotProcessed(eq("evt_1"), any())).thenReturn(1);

        withMapper.handleWebhook("""
                {"id":"evt_1","type":"payment_intent.payment_failed","data":{"object":{"id":"pi_test_50"}}}""",
                "sig");

        assertThat(unpaid.getStatus()).isEqualTo(PaymentStatus.REQUIRES_PAYMENT);
        verify(payments, never()).save(any());
        verify(outboxEvents, never()).publish(any(), any(), any());
    }

    @Test
    void anAlreadyRefundedOrFailedPaymentIsLeftAloneAndPublishesNothing() {
        Payment refunded = payment(PaymentStatus.REFUNDED);
        when(payments.findById(50L)).thenReturn(Optional.of(refunded));
        service.cancelOrRefund(50L);
        verify(outboxEvents, never()).publish(any(), any(), any());
        verify(gateway, never()).refund(any(), any());
    }
}
