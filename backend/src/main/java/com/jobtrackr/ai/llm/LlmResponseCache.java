package com.jobtrackr.ai.llm;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Caches LLM results keyed by (task, prompt version, model, sha256(input)). Re-importing the same JD or
 * re-running a match doesn't pay for the same tokens twice. Fails open on Redis errors.
 */
@Component
public class LlmResponseCache {

    private static final Logger log = LoggerFactory.getLogger(LlmResponseCache.class);
    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public LlmResponseCache(StringRedisTemplate redis, JsonMapper jsonMapper) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
    }

    public <T> T getOrLoad(String task, String model, String input, Class<T> type, Supplier<T> loader) {
        String key = "llm:" + task + ":" + Prompts.VERSION + ":" + model + ":" + sha256(input);
        try {
            String hit = redis.opsForValue().get(key);
            if (hit != null) {
                return jsonMapper.readValue(hit, type);
            }
        } catch (RuntimeException e) {
            log.warn("LLM cache read failed: {}", e.getMessage());
        }
        T value = loader.get();
        if (value != null) {
            try {
                redis.opsForValue().set(key, jsonMapper.writeValueAsString(value), TTL);
            } catch (RuntimeException e) {
                log.debug("LLM cache write failed: {}", e.getMessage());
            }
        }
        return value;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
