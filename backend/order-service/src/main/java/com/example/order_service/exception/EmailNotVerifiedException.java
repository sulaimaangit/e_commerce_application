package com.example.order_service.exception;

/** The caller's email address has not been verified yet, so they may browse and fill a cart but not place orders. */
public class EmailNotVerifiedException extends RuntimeException {
    public EmailNotVerifiedException() {
        super("Verify your email address to place orders. We sent you a link; you can request another from your account.");
    }
}
