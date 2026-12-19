package com.example.payment_service.service;

import com.example.payment_service.client.GatewayIntent;
import com.example.payment_service.client.PaymentGateway;
import com.example.payment_service.dto.PaymentCreateRequest;
import com.example.payment_service.dto.PaymentResponse;
import com.example.payment_service.dto.StripeEvent;
import com.example.payment_service.entity.Payment;
import com.example.payment_service.entity.PaymentStatus;
import com.example.payment_service.entity.PaymentWebhookEvent;
import com.example.payment_service.repository.PaymentRepository;
import com.example.payment_service.repository.PaymentWebhookEventRepository;
import com.example.ecommerce.events.EventPublisher;
import com.example.ecommerce.events.EventTopics;
import com.example.ecommerce.events.SagaEvents;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository payments;
    private final PaymentWebhookEventRepository webhookEvents;
    private final PaymentGateway gateway;
    private final EventPublisher events;
    private final StripeWebhookVerifier verifier;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public PaymentResponse createIntent(PaymentCreateRequest request) {
        Payment existing = payments.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            if (!Objects.equals(existing.getOrderId(), request.orderId())
                    || !existing.getAmount().equals(request.amount())
                    || !existing.getOwnerEmail().equalsIgnoreCase(request.ownerEmail())
                    || !existing.getCurrency().equals(request.currency())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key was already used with different payment details");
            }
            return PaymentResponse.from(existing);
        }
        GatewayIntent intent = gateway.createIntent(request.orderId(), request.amount(), request.currency(),
                request.idempotencyKey());
        Payment payment = new Payment();
        payment.setOrderId(request.orderId());
        payment.setOwnerEmail(request.ownerEmail().toLowerCase());
        payment.setAmount(request.amount());
        payment.setCurrency(request.currency());
        payment.setStatus(PaymentStatus.REQUIRES_PAYMENT);
        payment.setIdempotencyKey(request.idempotencyKey());
        payment.setGatewayIntentId(intent.id());
        payment.setClientSecret(intent.clientSecret());
        return PaymentResponse.from(payments.save(payment));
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
        gateway.refund(payment.getGatewayIntentId(), "refund-order-" + orderId);
        payment.setStatus(PaymentStatus.REFUNDED);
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
        } else if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            gateway.refund(payment.getGatewayIntentId(), "refund-payment-" + paymentId);
            payment.setStatus(PaymentStatus.REFUNDED);
        } else {
            return;
        }
        payments.save(payment);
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
        if (webhookEvents.existsById(event.id())) return;
        boolean succeeded = "payment_intent.succeeded".equals(event.type());
        boolean failed = "payment_intent.payment_failed".equals(event.type());
        if (succeeded || failed) {
            Payment payment = payments.findByGatewayIntentId(event.data().object().id())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment intent not found"));
            PaymentStatus target = succeeded ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED;
            if (succeeded && payment.getStatus() == PaymentStatus.FAILED) {
                gateway.refund(payment.getGatewayIntentId(), "late-success-refund-" + payment.getOrderId());
                payment.setStatus(PaymentStatus.REFUNDED);
                payments.save(payment);
            } else if (succeeded && payment.getStatus() == PaymentStatus.CANCELED) {
                gateway.refund(payment.getGatewayIntentId(), "late-success-refund-" + payment.getOrderId());
                payment.setStatus(PaymentStatus.REFUNDED);
                payments.save(payment);
            } else if (payment.getStatus() == PaymentStatus.REQUIRES_PAYMENT) {
                payment.setStatus(target);
                payments.save(payment);
                if (succeeded) events.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                        new SagaEvents.PaymentSucceeded(payment.getOrderId(), payment.getId(), payment.getOwnerEmail()));
                else events.publish(EventTopics.PAYMENT_EVENTS, payment.getOrderId(),
                        new SagaEvents.PaymentFailed(payment.getOrderId(), payment.getId()));
            }
        }
        PaymentWebhookEvent processed = new PaymentWebhookEvent();
        processed.setEventId(event.id());
        processed.setProcessedAt(Instant.now());
        webhookEvents.save(processed);
    }
}
