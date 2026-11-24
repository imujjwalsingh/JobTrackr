package com.jobtrackr.notification;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobtrackr.notifications")
public record NotificationProperties(Email email, FollowUp followUp) {

    public record Email(boolean enabled, String from) {
    }

    /** {@code after}: how long an application may sit in APPLIED before we suggest following up. */
    public record FollowUp(Duration after, String cron) {
    }
}
