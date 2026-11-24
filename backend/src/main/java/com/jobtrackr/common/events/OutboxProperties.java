package com.jobtrackr.common.events;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobtrackr.outbox")
public record OutboxProperties(long pollIntervalMs, int batchSize, Duration retention) {
}
