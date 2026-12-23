package com.example.order_service.payment.client;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import java.time.Duration;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "stripe")
public class StripePaymentGateway implements PaymentGateway {
    private final RestClient client;
    public StripePaymentGateway(@Value("${app.payment.stripe-secret-key}") String key,
            @Value("${app.payment.stripe-publishable-key:}") String publishableKey) {
        if (key == null || !key.startsWith("sk_test_")) {
            throw new IllegalStateException("Stripe provider requires a Stripe test-mode key (sk_test_...)");
        }
        // the storefront needs it to show the card form; without it no customer could pay
        if (publishableKey == null || !publishableKey.startsWith("pk_test_")) {
            throw new IllegalStateException(
                    "Stripe provider requires a Stripe test-mode publishable key (STRIPE_PUBLISHABLE_KEY=pk_test_...)");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().requestFactory(requestFactory).baseUrl("https://api.stripe.com")
                .defaultHeaders(h -> h.setBasicAuth(key, "")).build();
    }
    @Override public GatewayIntent createIntent(Long orderId, BigDecimal amount, String currency, String key) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("amount", amount.movePointRight(2).longValueExact() + "");
        form.add("currency", currency.toLowerCase());
        form.add("automatic_payment_methods[enabled]", "true");
        form.add("metadata[order_id]", orderId.toString());
        Map<?, ?> response = client.post().uri("/v1/payment_intents")
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Map.class);
        return new GatewayIntent((String) response.get("id"), (String) response.get("client_secret"));
    }
    @Override public String name() { return "stripe"; }
    @Override public String refund(String intentId, String key) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_intent", intentId);
        Map<?, ?> response = client.post().uri("/v1/refunds").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
        return (String) response.get("id");
    }
    @Override public void cancel(String intentId, String key) {
        client.post().uri("/v1/payment_intents/{id}/cancel", intentId).header("Idempotency-Key", key)
                .retrieve().toBodilessEntity();
    }
}
