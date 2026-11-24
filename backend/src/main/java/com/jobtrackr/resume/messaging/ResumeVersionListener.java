package com.jobtrackr.resume.messaging;

import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.resume.service.ResumeEmbeddingProcessor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ResumeVersionListener {

    private final ResumeEmbeddingProcessor processor;
    private final JsonMapper jsonMapper;

    public ResumeVersionListener(ResumeEmbeddingProcessor processor, JsonMapper jsonMapper) {
        this.processor = processor;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(id = "resume-worker", topics = Topics.RESUME_VERSION_CREATED)
    public void onVersionCreated(String payload) {
        processor.process(jsonMapper.readValue(payload, EntityEvent.class).id());
    }
}
