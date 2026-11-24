package com.jobtrackr.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Daily reminder run. With several app instances, @Scheduled fires on every one of them; a Postgres
 * transaction-scoped advisory lock makes sure only one actually does the work (the lock is released
 * automatically at commit/rollback, so a crashed instance can't leave it stuck). Same idea as ShedLock,
 * without the extra dependency.
 */
@Component
public class FollowUpReminderJob {

    private static final Logger log = LoggerFactory.getLogger(FollowUpReminderJob.class);
    private static final long LOCK_KEY = 7_204_311L;

    private final FollowUpService followUps;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public FollowUpReminderJob(FollowUpService followUps, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.followUps = followUps;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Scheduled(cron = "${jobtrackr.notifications.follow-up.cron}")
    public void run() {
        Integer sent = tx.execute(status -> {
            Boolean locked = jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(?)", Boolean.class, LOCK_KEY);
            if (!Boolean.TRUE.equals(locked)) {
                log.debug("Another instance is sending follow-up reminders; skipping");
                return 0;
            }
            return followUps.sendDueReminders();
        });
        log.debug("Follow-up reminder run finished: {} sent", sent);
    }
}
