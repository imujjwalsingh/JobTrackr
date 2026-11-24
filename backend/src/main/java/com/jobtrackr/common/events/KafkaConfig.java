package com.jobtrackr.common.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
public class KafkaConfig {

    private static final int PARTITIONS = 3;

    @Bean
    KafkaAdmin.NewTopics jobTrackrTopics() {
        return new KafkaAdmin.NewTopics(
                topic(Topics.JD_IMPORTED), dlt(Topics.JD_IMPORTED),
                topic(Topics.RESUME_VERSION_CREATED), dlt(Topics.RESUME_VERSION_CREATED),
                topic(Topics.MATCH_REQUESTED), dlt(Topics.MATCH_REQUESTED));
    }

    /**
     * A listener that throws is retried twice (1s apart); then the record goes to "<topic>.DLT" so one poison
     * message can't block its partition forever. Business failures (bad JD, AI provider down) are caught by
     * the processors and stored as FAILED status instead, so the DLT only sees unexpected errors.
     */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafkaTemplate), new FixedBackOff(1000L, 2));
    }

    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(PARTITIONS).replicas(1).build();
    }

    private static NewTopic dlt(String name) {
        return topic(name + ".DLT");
    }
}
