package com.example.auth_service.dto;

/** Confirmation to deactivate: the password for accounts with one, the typed email for Google-only accounts. */
public record DeactivateRequest(String password, String confirmEmail) { }
