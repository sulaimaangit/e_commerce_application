package com.example.auth_service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class MailDispatcherTest {
    private static final MailMessage MESSAGE = new MailMessage("secret.person@example.com", "Verify your email",
            "<a href='https://x.test/auth/verify-email?token=SECRETTOKEN'>go</a>",
            "https://x.test/auth/verify-email?token=SECRETTOKEN", "VERIFY_EMAIL", 7L);

    /** Fails the first {@code failures} sends, then succeeds. */
    private static final class FlakySender implements MailSender {
        final List<MailMessage> delivered = new ArrayList<>();
        int attempts;
        final int failures;
        FlakySender(int failures) { this.failures = failures; }
        @Override
        public void send(MailMessage message) {
            attempts++;
            if (attempts <= failures) throw new IllegalStateException("connection refused for secret.person@example.com");
            delivered.add(message);
        }
    }

    @Test
    void retriesAFailingSendUntilItSucceeds() {
        FlakySender sender = new FlakySender(2);
        new MailDispatcher(sender, new SyncTaskExecutor(), 3, 0).enqueue(MESSAGE);
        assertThat(sender.attempts).isEqualTo(3);
        assertThat(sender.delivered).containsExactly(MESSAGE);
    }

    @Test
    void givesUpAfterTheConfiguredAttemptsWithoutThrowing() {
        FlakySender sender = new FlakySender(99);
        MailDispatcher dispatcher = new MailDispatcher(sender, new SyncTaskExecutor(), 3, 0);
        assertThatCode(() -> dispatcher.enqueue(MESSAGE)).doesNotThrowAnyException();
        assertThat(sender.attempts).isEqualTo(3);
        assertThat(sender.delivered).isEmpty();
    }

    @Test
    void aFullQueueOrABrokenExecutorNeverBreaksTheCaller() {
        Executor rejecting = task -> { throw new RejectedExecutionException("full"); };
        Executor exploding = task -> { throw new IllegalStateException("boom"); };
        assertThatCode(() -> new MailDispatcher(new FlakySender(0), rejecting, 3, 0).enqueue(MESSAGE)).doesNotThrowAnyException();
        assertThatCode(() -> new MailDispatcher(new FlakySender(0), exploding, 3, 0).enqueue(MESSAGE)).doesNotThrowAnyException();
    }

    @Test
    void sendsOnlyAfterTheTransactionCommits() {
        FlakySender sender = new FlakySender(0);
        MailDispatcher dispatcher = new MailDispatcher(sender, new SyncTaskExecutor(), 3, 0);
        TransactionSynchronizationManager.initSynchronization();
        try {
            dispatcher.enqueue(MESSAGE);
            assertThat(sender.attempts).as("nothing is sent while the transaction is open").isZero();
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
            assertThat(sender.delivered).hasSize(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aRolledBackTransactionSendsNothing() {
        FlakySender sender = new FlakySender(0);
        MailDispatcher dispatcher = new MailDispatcher(sender, new SyncTaskExecutor(), 3, 0);
        TransactionSynchronizationManager.initSynchronization();
        try {
            dispatcher.enqueue(MESSAGE);
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK); // afterCommit is never called
            }
            assertThat(sender.attempts).isZero();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aMessageNeverPrintsItsRecipientSubjectOrLink() {
        assertThat(MESSAGE.toString()).doesNotContain("secret.person").doesNotContain("SECRETTOKEN")
                .doesNotContain("Verify your email").contains("VERIFY_EMAIL").contains("7");
    }
}
