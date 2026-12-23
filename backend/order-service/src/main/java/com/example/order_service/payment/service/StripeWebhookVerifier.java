package com.example.order_service.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class StripeWebhookVerifier {
    private final String secret;
    private final long toleranceSeconds;
    public StripeWebhookVerifier(@Value("${app.payment.stripe-webhook-secret:}") String secret,
            @Value("${app.payment.webhook-tolerance-seconds:300}") long toleranceSeconds) {
        this.secret = secret;
        this.toleranceSeconds = toleranceSeconds;
    }
    public void verify(String payload, String header) {
        if (secret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Stripe webhook signing secret is not configured");
        try {
            Long timestamp = null;
            String signature = null;
            for (String part : header == null ? new String[0] : header.split(",")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2 && pair[0].equals("t")) timestamp = Long.parseLong(pair[1]);
                if (pair.length == 2 && pair[0].equals("v1")) signature = pair[1];
            }
            if (timestamp == null || signature == null
                    || Math.abs(Instant.now().getEpochSecond() - timestamp) > toleranceSeconds) {
                throw new IllegalArgumentException("Invalid or expired signature");
            }
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload)
                    .getBytes(StandardCharsets.UTF_8)));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    signature.getBytes(StandardCharsets.US_ASCII))) throw new IllegalArgumentException("Signature mismatch");
        } catch (Exception exception) {
            if (exception instanceof ResponseStatusException responseStatusException) throw responseStatusException;
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Stripe webhook signature");
        }
    }
}
