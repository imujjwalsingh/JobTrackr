package com.jobtrackr.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobtrackr.ai")
public record AiProperties(int embeddingDimensions, int jdMaxChars) {
}
