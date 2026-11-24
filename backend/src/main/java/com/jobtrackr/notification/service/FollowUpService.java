package com.jobtrackr.notification.service;

import com.jobtrackr.auth.service.UserService;
import com.jobtrackr.auth.service.UserService.UserContact;
import com.jobtrackr.notification.NotificationProperties;
import com.jobtrackr.notification.domain.FollowUpReminder;
import com.jobtrackr.notification.email.EmailSender;
import com.jobtrackr.notification.repository.FollowUpReminderRepository;
import com.jobtrackr.notification.web.dto.FollowUpResponse;
import com.jobtrackr.tracker.service.ApplicationSnapshot;
import com.jobtrackr.tracker.service.JobApplicationService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Applied 7+ days ago and still no response": in-app list plus a one-time email nudge per wait. */
@Service
public class FollowUpService {

    private static final Logger log = LoggerFactory.getLogger(FollowUpService.class);

    private final JobApplicationService applications;
    private final UserService users;
    private final FollowUpReminderRepository reminders;
    private final EmailSender emailSender;
    private final NotificationProperties properties;
    private final Clock clock;

    public FollowUpService(JobApplicationService applications, UserService users,
            FollowUpReminderRepository reminders, EmailSender emailSender, NotificationProperties properties,
            Clock clock) {
        this.applications = applications;
        this.users = users;
        this.reminders = reminders;
        this.emailSender = emailSender;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<FollowUpResponse> dueFor(UUID userId) {
        Instant now = clock.instant();
        List<ApplicationSnapshot> waiting = applications.findAwaitingResponse(userId, cutoff(now));
        Set<String> sent = reminders.findAllForApplications(waiting.stream().map(ApplicationSnapshot::id).toList())
                .stream()
                .map(r -> r.getApplicationId() + "@" + r.getStageChangedAt())
                .collect(Collectors.toSet());
        return waiting.stream()
                .sorted(Comparator.comparing(ApplicationSnapshot::stageChangedAt))
                .map(a -> new FollowUpResponse(a.id(), a.company(), a.role(), a.appliedOn(),
                        Duration.between(a.stageChangedAt(), now).toDays(),
                        sent.contains(a.id() + "@" + a.stageChangedAt())))
                .toList();
    }

    /**
     * Sends at most one email per (application, wait). Runs inside the caller's transaction, which holds the
     * advisory lock, so the row insert and the "already sent?" check can't interleave with another instance.
     */
    @Transactional
    public int sendDueReminders() {
        Instant now = clock.instant();
        int sent = 0;
        for (ApplicationSnapshot application : applications.findAwaitingResponse(cutoff(now))) {
            if (reminders.existsByApplicationIdAndStageChangedAt(application.id(), application.stageChangedAt())) {
                continue;
            }
            Optional<UserContact> contact = users.findContact(application.userId());
            if (contact.isEmpty()) {
                continue;
            }
            long days = Duration.between(application.stageChangedAt(), now).toDays();
            emailSender.send(contact.get().email(),
                    "Follow up with " + application.company() + "?",
                    body(contact.get().name(), application, days));
            reminders.save(new FollowUpReminder(application.id(), application.userId(),
                    application.stageChangedAt(), now));
            sent++;
        }
        if (sent > 0) {
            log.info("Sent {} follow-up reminder(s)", sent);
        }
        return sent;
    }

    private Instant cutoff(Instant now) {
        return now.minus(properties.followUp().after());
    }

    private static String body(String name, ApplicationSnapshot application, long days) {
        return """
                Hi %s,

                You applied for %s at %s %d days ago and haven't heard back yet.
                A short, polite follow-up to the recruiter or your referral often gets a stalled application moving.

                Good luck!
                JobTrackr
                """.formatted(name, application.role(), application.company(), days);
    }
}
