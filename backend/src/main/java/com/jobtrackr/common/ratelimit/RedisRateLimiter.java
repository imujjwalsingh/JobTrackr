package com.jobtrackr.common.ratelimit;

import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Fixed-window counter in Redis. The INCR + PEXPIRE pair runs as one Lua script, so it is atomic across
 * app instances (two separate commands could leave a key without a TTL if the app died in between).
 *
 * <p>Fails open: if Redis is down we let the request through. For a personal productivity tool,
 * availability beats strict enforcement; a payments API would choose to fail closed.
 */
@Component
public class RedisRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> FIXED_WINDOW = RedisScript.of("""
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            return {current, ttl}
            """, List.class);

    private final StringRedisTemplate redis;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Decision tryAcquire(String key, RateLimitProperties.Policy policy) {
        try {
            List<?> result = redis.execute(FIXED_WINDOW, List.of(key), String.valueOf(policy.window().toMillis()));
            long count = ((Number) result.get(0)).longValue();
            long ttlMillis = Math.max(0, ((Number) result.get(1)).longValue());
            boolean allowed = count <= policy.limit();
            long remaining = Math.max(0, policy.limit() - count);
            return new Decision(allowed, remaining, Duration.ofMillis(ttlMillis));
        } catch (RuntimeException e) {
            log.warn("Rate limiter unavailable, allowing request: {}", e.getMessage());
            return new Decision(true, policy.limit(), Duration.ZERO);
        }
    }

    public record Decision(boolean allowed, long remaining, Duration retryAfter) {
    }
}
