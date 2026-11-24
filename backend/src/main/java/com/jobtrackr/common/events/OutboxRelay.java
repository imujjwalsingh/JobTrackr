package com.jobtrackr.common.events;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Polls the outbox and forwards events to Kafka (the "polling publisher" flavour of the outbox pattern;
 * CDC with Debezium is the heavier alternative). Delivery is at-least-once: if the app dies after the send
 * but before the commit, the event is sent again, so every consumer is idempotent.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties properties;
    private final Clock clock;

    public OutboxRelay(OutboxEventRepository repository, KafkaTemplate<String, String> kafkaTemplate,
            TransactionTemplate transactionTemplate, OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${jobtrackr.outbox.poll-interval-ms}", initialDelay = 2000)
    public void relay() {
        Integer sent = transactionTemplate.execute(status -> {
            List<OutboxEvent> batch = repository.lockNextBatch(properties.batchSize());
            int published = 0;
            for (OutboxEvent event : batch) {
                try {
                    kafkaTemplate.send(event.getTopic(), event.getMessageKey(), event.getPayload())
                            .get(10, TimeUnit.SECONDS);
                    event.markPublished(clock.instant());
                    published++;
                } catch (Exception e) {
                    event.markFailed(e.getMessage());
                    log.warn("Outbox relay could not publish event {} to {}: {}", event.getId(), event.getTopic(),
                            e.getMessage());
                    break; // keep ordering: don't publish later events before this one
                }
            }
            return published;
        });
        if (sent != null && sent > 0) {
            log.debug("Outbox relay published {} event(s)", sent);
        }
    }

    @Scheduled(cron = "0 15 3 * * *")
    public void purgePublished() {
        Integer deleted = transactionTemplate.execute(status ->
                repository.deletePublishedBefore(clock.instant().minus(properties.retention())));
        log.info("Purged {} published outbox events", deleted);
    }
}
