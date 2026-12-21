package com.example.auth_service.mail;

/**
 * One outgoing e-mail, with an HTML body and a plain-text alternative. {@code kind} and {@code userId} exist only so a
 * failure can be logged without ever logging the body (which holds a secret link).
 */
public record MailMessage(String to, String subject, String html, String text, String kind, Long userId) {
    @Override
    public String toString() {
        return "MailMessage[kind=" + kind + ", userId=" + userId + "]"; // never the recipient, subject or body
    }
}
