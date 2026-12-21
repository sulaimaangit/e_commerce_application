package com.example.auth_service.mail;

import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Hands mail to a background thread, after the surrounding transaction commits (so a rolled-back registration never
 * sends anything), and retries failures a few times. It never throws: a mail outage must not fail registration, a
 * password reset or any other request.
 *
 * <p>Logs carry the kind of mail, the user id, the attempt and a trace id, never the recipient, the subject, the
 * body or any link.
 */
@Component
public class MailDispatcher {
    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

    private final MailSender sender;
    private final Executor executor;
    private final int maxAttempts;
    private final long backoffMillis;

    public MailDispatcher(MailSender sender, @Qualifier("mailExecutor") Executor executor,
            @Value("${app.mail.max-attempts:3}") int maxAttempts,
            @Value("${app.mail.retry-backoff-ms:2000}") long backoffMillis) {
        this.sender = sender;
        this.executor = executor;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMillis = Math.max(0, backoffMillis);
    }

    public void enqueue(MailMessage message) {
        Runnable task = () -> deliver(message, UUID.randomUUID().toString());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit(task, message);
                }
            });
        } else {
            submit(task, message);
        }
    }

    private void submit(Runnable task, MailMessage message) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException exception) {
            log.error("Mail queue is full; dropped {} traceId={}", message, UUID.randomUUID());
        } catch (RuntimeException exception) {
            log.error("Could not queue mail {} cause={}", message, exception.getClass().getSimpleName());
        }
    }

    void deliver(MailMessage message, String traceId) {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                sender.send(message);
                log.info("Mail sent {} traceId={}", message, traceId);
                return;
            } catch (Exception exception) {
                // the class only: exception messages from mail libraries can quote the recipient or the body
                log.warn("Mail send failed {} attempt={}/{} traceId={} cause={}", message, attempt, maxAttempts,
                        traceId, exception.getClass().getSimpleName());
                if (attempt < maxAttempts && !pause(backoffMillis * attempt)) return;
            }
        }
        log.error("Mail gave up after {} attempts {} traceId={}", maxAttempts, message, traceId);
    }

    private boolean pause(long millis) {
        if (millis <= 0) return true;
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
