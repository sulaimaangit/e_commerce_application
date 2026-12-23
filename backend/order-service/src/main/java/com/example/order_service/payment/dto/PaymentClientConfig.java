package com.example.order_service.payment.dto;

/**
 * Public payment settings for the storefront.
 *
 * @param provider       {@code stripe} or {@code stub}
 * @param publishableKey the Stripe publishable key ({@code pk_test_...}); null unless the provider is Stripe
 */
public record PaymentClientConfig(String provider, String publishableKey) {
}
