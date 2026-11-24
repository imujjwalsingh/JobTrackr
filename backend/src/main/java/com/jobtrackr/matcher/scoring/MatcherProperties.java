package com.jobtrackr.matcher.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cosine-similarity thresholds are model-specific (all-MiniLM-L6-v2 scores related sentences lower than
 * OpenAI's models do), so they are configuration, not constants.
 */
@ConfigurationProperties("jobtrackr.matcher")
public record MatcherProperties(double strongSimilarity, double weakSimilarity, int maxRewriteBullets) {
}
