package com.jobtrackr.notification.email;

/** Port for outgoing email; SMTP in real environments, a logger when email is disabled. */
public interface EmailSender {

    void send(String to, String subject, String body);
}
