package com.example.auth_service.mail;

/** Delivers one message. Implementations throw on failure; {@link MailDispatcher} handles retry and logging. */
public interface MailSender {
    void send(MailMessage message) throws Exception;
}
