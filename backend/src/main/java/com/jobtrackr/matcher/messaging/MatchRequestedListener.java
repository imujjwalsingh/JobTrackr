package com.jobtrackr.matcher.messaging;

import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.matcher.service.MatchReportProcessor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MatchRequestedListener {

    private final MatchReportProcessor processor;
    private final JsonMapper jsonMapper;

    public MatchRequestedListener(MatchReportProcessor processor, JsonMapper jsonMapper) {
        this.processor = processor;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(id = "matcher-worker", topics = Topics.MATCH_REQUESTED)
    public void onMatchRequested(String payload) {
        processor.process(jsonMapper.readValue(payload, EntityEvent.class).id());
    }
}
