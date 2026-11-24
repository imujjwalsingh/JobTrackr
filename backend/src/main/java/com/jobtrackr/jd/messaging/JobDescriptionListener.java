package com.jobtrackr.jd.messaging;

import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.jd.service.JobDescriptionProcessor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class JobDescriptionListener {

    private final JobDescriptionProcessor processor;
    private final JsonMapper jsonMapper;

    public JobDescriptionListener(JobDescriptionProcessor processor, JsonMapper jsonMapper) {
        this.processor = processor;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(id = "jd-worker", topics = Topics.JD_IMPORTED)
    public void onJobDescriptionImported(String payload) {
        processor.process(jsonMapper.readValue(payload, EntityEvent.class).id());
    }
}
