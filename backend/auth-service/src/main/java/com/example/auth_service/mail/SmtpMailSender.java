package com.example.auth_service.mail;

import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Sends through any SMTP server (Mailpit locally, or a real relay). */
public class SmtpMailSender implements MailSender {
    private final JavaMailSender mailSender;
    private final String from;

    public SmtpMailSender(JavaMailSender mailSender, String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(MailMessage message) throws Exception {
        MimeMessage mime = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
        helper.setFrom(new jakarta.mail.internet.InternetAddress(from, true));
        helper.setTo(message.to());
        helper.setSubject(message.subject());
        helper.setText(message.text(), message.html()); // plain text first, HTML as the alternative
        mailSender.send(mime);
    }
}
