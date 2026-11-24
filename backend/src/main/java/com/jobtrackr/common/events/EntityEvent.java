package com.jobtrackr.common.events;

import java.util.UUID;

/**
 * Event payloads carry ids only ("event notification" style). The consumer reloads current state from the
 * database, so a delayed or replayed message can never apply stale data.
 */
public record EntityEvent(UUID id, UUID userId) {
}
