package com.example.order_service.payment.service;

import com.example.order_service.payment.client.GatewayIntent;
import com.example.order_service.payment.client.PaymentGateway;
import com.example.order_service.payment.dto.PaymentCreateRequest;
import com.example.order_service.payment.dto.PaymentResponse;
import com.example.order_service.payment.dto.StripeEvent;
import com.example.order_service.payment.entity.Payment;
import com.example.order_service.payment.entity.PaymentMethod;
import com.example.order_service.payment.entity.PaymentStatus;
import com.example.order_service.idempotency.IdempotencyClaim;
import com.example.order_service.idempotency.IdempotencyCoordinator;
import com.example.order_service.idempotency.IdempotencyResponse;
import com.example.order_service.payment.repository.PaymentRepository;
import com.example.order_service.payment.repository.PaymentWebhookEventRepository;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import com.example.order_service.outbox.OutboxEventWriter;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private static final String CREATE_ENDPOINT = "/api/payments/internal/intents";
    private final PaymentRepository payments;
    private final PaymentWebhookEventRepository webhookEvents;
    private final PaymentGateway gateway;
    private final OutboxEventWriter outboxEvents;
    private final StripeWebhookVerifier verifier;
    private final ObjectMapper objectMapper;
    private final IdempotencyCoordinator idempotencyCoordinator;

    @Override
    @Transactional
    public PaymentResponse createIntent(PaymentCreateRequest request) {
        Payment existing = findExistingIntent(request);
        if (existing != null) return PaymentResponse.from(existing);
        GatewayIntent intent = gateway.createIntent(request.orderId(), request.amount(), request.currency(),
                request.idempotencyKey());
        return saveIntent(request, intent);
    }

    @Override
    @Transactional
    public void createSagaIntent(PaymentCreateRequest request) {
        Payment existing = findExistingIntent(request);
        if (existing != null) {
            publishIntentCreated(PaymentResponse.from(existing), request.idempotencyKey());
            return;
        }
        GatewayIntent intent;
        try {
            intent = gateway.createIntent(request.orderId(), request.amount(), request.currency(),
                    request.idempotencyKey());
        } catch (RuntimeException exception) {
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, request.orderId(),
                    new SagaEvents.PaymentIntentFailed(request.orderId(), "Payment intent creation failed"));
            return;
        }
        publishIntentCreated(saveIntent(request, intent), request.idempotencyKey());
    }

    private Payment findExistingIntent(PaymentCreateRequest request) {
        Payment existing = payments.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null
                && (!Objects.equals(existing.getOrderId(), request.orderId())
                        || !existing.getAmount().equals(request.amount())
                        || !existing.getOwnerEmail().equalsIgnoreCase(request.ownerEmail())
                        || !existing.getCurrency().equals(request.currency()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency key was already used with different payment details");
        }
        return existing;
    }

    private PaymentResponse saveIntent(PaymentCreateRequest request, GatewayIntent intent) {
        Payment payment = new Payment();
        payment.setOrderId(request.orderId());
        payment.setOwnerEmail(request.ownerEmail().toLowerCase());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currency());
        payment.setStatus(PaymentStatus.REQUIRES_PAYMENT);
        payment.setIdempotencyKey(request.idempotencyKey());
        payment.setGatewayIntentId(intent.id());
        payment.setClientSecret(intent.clientSecret());
        payment.setPaymentMethod(PaymentMethod.fromRequest(request.paymentMethod()));
        payment.setProvider(gateway.name() == null ? "unknown" : gateway.name());
        return PaymentResponse.from(payments.save(payment));
    }

    @Override
    @Transactional
    public IdempotencyResponse<PaymentResponse> createIntentIdempotent(PaymentCreateRequest request, UUID key) {
        String userId = request.ownerEmail().toLowerCase(Locale.ROOT);
        IdempotencyClaim claim = idempotencyCoordinator.claim(key, userId, CREATE_ENDPOINT, request);
        if (claim.completed()) {
            return new IdempotencyResponse<>(claim.responseStatus(), readPaymentResponse(claim.responseBody()));
        }

        PaymentResponse response;
        String responseBody;
        try {
            response = createIntent(request);
            responseBody = writeResponse(response);
        } catch (RuntimeException exception) {
            idempotencyCoordinator.release(key, userId, CREATE_ENDPOINT);
            throw exception;
        }
        idempotencyCoordinator.complete(key, userId, CREATE_ENDPOINT, HttpStatus.CREATED.value(), responseBody);
        return new IdempotencyResponse<>(HttpStatus.CREATED.value(), response);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getForOwner(Long orderId, String ownerEmail) {
        Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (!payment.getOwnerEmail().equalsIgnoreCase(ownerEmail)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found");
        }
        return PaymentResponse.from(payment);
    }

    @Override
    @Transactional
    public PaymentResponse refund(Long orderId) {
        Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() == PaymentStatus.REFUNDED) return PaymentResponse.from(payment);
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a succeeded payment can be refunded");
        }
        String reference = gateway.refund(payment.getGatewayIntentId(), "refund-order-" + orderId);
        markRefunded(payment, reference);
        return PaymentResponse.from(payments.save(payment));
    }

    @Override
    @Transactional
    public void cancelOrRefund(Long paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() == PaymentStatus.REQUIRES_PAYMENT) {
            gateway.cancel(payment.getGatewayIntentId(), "cancel-payment-" + paymentId);
            payment.setStatus(PaymentStatus.CANCELED);
            payments.save(payment);
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                    new SagaEvents.PaymentCancelled(payment.getOrderId(), payment.getId()));
        } else if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            String reference = gateway.refund(payment.getGatewayIntentId(), "refund-payment-" + paymentId);
            markRefunded(payment, reference);
            payments.save(payment);
            publishRefunded(payment);
        }
    }

    @Override
    @Transactional
    public void cancel(Long paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() == PaymentStatus.CANCELED) return;
        if (payment.getStatus() != PaymentStatus.REQUIRES_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an unpaid payment can be cancelled");
        }
        gateway.cancel(payment.getGatewayIntentId(), "cancel-payment-" + paymentId);
        payment.setStatus(PaymentStatus.CANCELED);
        payments.save(payment);
        outboxEvents.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                new SagaEvents.PaymentCancelled(payment.getOrderId(), payment.getId()));
    }

    @Override
    @Transactional
    public void handleWebhook(String payload, String signature) {
        verifier.verify(payload, signature);
        StripeEvent event;
        try { event = objectMapper.readValue(payload, StripeEvent.class); }
        catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Stripe webhook payload");
        }
        if (event.id() == null || event.type() == null || event.data() == null || event.data().object() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incomplete Stripe webhook payload");
        }
        if (webhookEvents.insertIfNotProcessed(event.id(), Instant.now()) == 0) return;
        // payment_intent.payment_failed is deliberately ignored: it reports one declined attempt, and the
        // PaymentIntent stays usable, so the customer can try another card. The order stays PENDING until a
        // payment succeeds or the customer cancels it.
        if ("payment_intent.succeeded".equals(event.type())) {
            Payment payment = payments.findByGatewayIntentId(event.data().object().id())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment intent not found"));
            applySucceeded(payment);
        }
    }

    @Override
    @Transactional
    public PaymentResponse simulateSuccess(Long orderId, String ownerEmail) {
        if (!"stub".equals(gateway.name())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        Payment payment = payments.findTopByOrderIdOrderByCreatedAtDesc(orderId)
                .filter(p -> p.getOwnerEmail().equalsIgnoreCase(ownerEmail))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() != PaymentStatus.REQUIRES_PAYMENT && payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment can no longer be completed");
        }
        applySucceeded(payment);
        return PaymentResponse.from(payment);
    }

    /** A confirmed success from the provider. Late successes for a closed payment are refunded straight away. */
    private void applySucceeded(Payment payment) {
        if (payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.CANCELED) {
            markRefunded(payment, gateway.refund(payment.getGatewayIntentId(),
                    "late-success-refund-" + payment.getOrderId()));
            payments.save(payment);
            publishRefunded(payment);
        } else if (payment.getStatus() == PaymentStatus.REQUIRES_PAYMENT) {
            payment.setStatus(PaymentStatus.SUCCEEDED);
            payment.setPaidAt(Instant.now());
            payments.save(payment);
            outboxEvents.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                    new SagaEvents.PaymentSucceeded(payment.getOrderId(), payment.getId(), payment.getOwnerEmail(),
                            payment.getPaymentMethod().name(), payment.getPaidAt()));
        }
    }

    private void publishIntentCreated(PaymentResponse payment, String idempotencyKey) {
        outboxEvents.publish(EventTopics.PAYMENT_EVENTS, payment.orderId(),
                new SagaEvents.PaymentIntentCreated(payment.orderId(), payment.id(), idempotencyKey,
                        payment.gatewayIntentId(), payment.clientSecret(), payment.paymentMethod(),
                        payment.provider()));
    }

    private void markRefunded(Payment payment, String reference) {
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundStatus("REFUNDED");
        payment.setRefundAmount(payment.getAmount());
        payment.setRefundReference(reference);
        payment.setRefundedAt(Instant.now());
    }

    private void publishRefunded(Payment payment) {
        outboxEvents.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                new SagaEvents.PaymentRefunded(payment.getOrderId(), payment.getId(), payment.getRefundAmount(),
                        payment.getRefundedAt()));
    }

    private String writeResponse(PaymentResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize idempotent payment response", exception);
        }
    }

    private PaymentResponse readPaymentResponse(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, PaymentResponse.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not read stored idempotent payment response", exception);
        }
    }
}
