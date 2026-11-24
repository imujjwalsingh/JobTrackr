package com.jobtrackr.common.events;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishing an event = inserting an outbox row. MANDATORY propagation makes it impossible to publish
 * outside the business transaction, which is the whole point: the event exists if and only if the
 * change it describes was committed.
 */
@Component
public class EventPublisher {

    private final OutboxEventRepository repository;
    private final JsonMapper jsonMapper;

    public EventPublisher(OutboxEventRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, String key, Object event) {
        repository.save(new OutboxEvent(topic, key, jsonMapper.writeValueAsString(event)));
    }
}
