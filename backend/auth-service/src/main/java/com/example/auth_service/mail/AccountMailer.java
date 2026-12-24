package com.example.auth_service.mail;

import com.example.auth_service.entity.UserAuth;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Builds the account e-mails and hands them to the {@link MailDispatcher}. Links point at the SPA
 * ({@code APP_BASE_URL}), which then calls the API with the token.
 */
@Component
public class AccountMailer {
    private final MailDispatcher dispatcher;
    private final String baseUrl;

    public AccountMailer(MailDispatcher dispatcher,
            @Value("${app.base-url:http://localhost:8000}") String baseUrl) {
        this.dispatcher = dispatcher;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
    }

    public void sendVerification(UserAuth user, String rawToken) {
        queue("VERIFY_EMAIL", user, user.getEmail(),
                MailTemplates.verifyEmail(user.getName(), link("/auth/verify-email", rawToken)));
    }

    public void sendPasswordReset(UserAuth user, String rawToken) {
        queue("RESET_PASSWORD", user, user.getEmail(),
                MailTemplates.resetPassword(user.getName(), link("/auth/reset-password", rawToken)));
    }

    public void sendPasswordChanged(UserAuth user) {
        queue("PASSWORD_CHANGED", user, user.getEmail(), MailTemplates.passwordChanged(user.getName()));
    }

    /** To the NEW address: the link that makes the change happen. */
    public void sendConfirmNewEmail(UserAuth user, String newEmail, String rawToken) {
        queue("CONFIRM_NEW_EMAIL", user, newEmail,
                MailTemplates.confirmNewEmail(user.getName(), link("/auth/confirm-email-change", rawToken)));
    }

    /** To the OLD address: a heads-up that a change was requested (the old address stays active until confirmed). */
    public void sendEmailChangeRequested(UserAuth user, String newEmail) {
        queue("EMAIL_CHANGE_REQUESTED", user, user.getEmail(),
                MailTemplates.emailChangeRequested(user.getName(), newEmail));
    }

    private String link(String path, String rawToken) {
        return baseUrl + path + "?token=" + rawToken; // URL-safe base64: nothing to encode
    }

    private void queue(String kind, UserAuth user, String to, MailTemplates.Rendered rendered) {
        dispatcher.enqueue(new MailMessage(to, rendered.subject(), rendered.html(), rendered.text(), kind, user.getId()));
    }
}
