package com.example.order_service.payment.client;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "stub", matchIfMissing = true)
public class TestPaymentGateway implements PaymentGateway {
    @Override public GatewayIntent createIntent(Long orderId, BigDecimal amount, String currency, String key) {
        return new GatewayIntent("pi_test_" + UUID.nameUUIDFromBytes(key.getBytes()).toString().replace("-", ""),
                "pi_test_secret_" + UUID.nameUUIDFromBytes((key + "secret").getBytes()).toString().replace("-", ""));
    }
    @Override public String name() { return "stub"; }
    @Override public String refund(String intentId, String key) { return "re_test_" + UUID.nameUUIDFromBytes(key.getBytes()).toString().replace("-", ""); }
    @Override public void cancel(String intentId, String key) { }
}
