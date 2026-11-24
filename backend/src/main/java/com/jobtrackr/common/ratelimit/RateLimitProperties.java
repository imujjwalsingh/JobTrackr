package com.jobtrackr.common.ratelimit;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jobtrackr.rate-limit")
public record RateLimitProperties(Map<String, Policy> policies) {

    public record Policy(int limit, Duration window) {
    }

    public Policy policy(String name) {
        Policy policy = policies == null ? null : policies.get(name);
        if (policy == null) {
            throw new IllegalStateException("No rate-limit policy named '" + name + "'");
        }
        return policy;
    }
}
