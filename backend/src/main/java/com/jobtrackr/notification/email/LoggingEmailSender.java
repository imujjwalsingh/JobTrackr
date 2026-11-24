package com.jobtrackr.notification.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Used when email is disabled: the reminder logic still runs and you can see what would have been sent. */
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(String to, String subject, String body) {
        log.info("Email disabled; would send to {}: {}", to, subject);
    }
}
