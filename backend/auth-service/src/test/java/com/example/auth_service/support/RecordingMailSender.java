package com.example.auth_service.support;

import com.example.auth_service.mail.MailMessage;
import com.example.auth_service.mail.MailSender;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Captures every mail instead of sending it, so tests can read the links that real users would click. */
public class RecordingMailSender implements MailSender {
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    private final List<MailMessage> sent = new CopyOnWriteArrayList<>();
    private volatile int failuresRemaining;

    @Override
    public void send(MailMessage message) {
        if (failuresRemaining > 0) {
            failuresRemaining--;
            throw new IllegalStateException("simulated mail outage");
        }
        sent.add(message);
    }

    /** Makes the next {@code count} sends fail. */
    public void failNext(int count) {
        failuresRemaining = count;
    }

    public List<MailMessage> all() {
        return List.copyOf(sent);
    }

    public List<MailMessage> to(String address) {
        return sent.stream().filter(m -> m.to().equalsIgnoreCase(address)).toList();
    }

    public List<MailMessage> of(String address, String kind) {
        return sent.stream().filter(m -> m.to().equalsIgnoreCase(address) && m.kind().equals(kind)).toList();
    }

    public Optional<MailMessage> last(String address, String kind) {
        List<MailMessage> matches = of(address, kind);
        return matches.isEmpty() ? Optional.empty() : Optional.of(matches.get(matches.size() - 1));
    }

    /** The raw token in the newest mail of this kind to this address, as a user would find it in the link. */
    public String tokenOf(String address, String kind) {
        MailMessage message = last(address, kind).orElseThrow(() -> new AssertionError("no " + kind + " mail to " + address));
        Matcher matcher = TOKEN.matcher(message.text());
        if (!matcher.find()) throw new AssertionError("no token link in the " + kind + " mail");
        return matcher.group(1);
    }

    public void clear() {
        sent.clear();
        failuresRemaining = 0;
    }
}
