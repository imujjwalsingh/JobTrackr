package com.jobtrackr.support;

import com.jobtrackr.notification.email.EmailSender;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Captures emails instead of sending them, so tests can assert on reminders. */
public class RecordingEmailSender implements EmailSender {

    private final List<Email> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(String to, String subject, String body) {
        sent.add(new Email(to, subject, body));
    }

    public List<Email> sentTo(String address) {
        return sent.stream().filter(e -> e.to().equals(address)).toList();
    }

    public record Email(String to, String subject, String body) {
    }
}
