package com.jobtrackr.ai.embedding;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Decorator that caches vectors in Redis by (model, sha256(text)). The same skill or bullet gets embedded
 * across many JDs and resume versions, so this saves model time (or API cost). One MGET per batch; cache
 * errors are logged and bypassed rather than failing the request.
 */
public class CachingEmbeddingClient implements EmbeddingClient {

    private static final Logger log = LoggerFactory.getLogger(CachingEmbeddingClient.class);
    private static final Duration TTL = Duration.ofDays(30);

    private final EmbeddingClient delegate;
    private final StringRedisTemplate redis;

    public CachingEmbeddingClient(EmbeddingClient delegate, StringRedisTemplate redis) {
        this.delegate = delegate;
        this.redis = redis;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        List<String> keys = texts.stream().map(this::key).toList();
        List<String> cached = readCache(keys);

        List<float[]> result = new ArrayList<>(texts.size());
        List<Integer> missingIndexes = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            String hit = cached.get(i);
            result.add(hit == null ? null : decode(hit));
            if (hit == null) {
                missingIndexes.add(i);
            }
        }
        if (!missingIndexes.isEmpty()) {
            List<float[]> computed = delegate.embed(missingIndexes.stream().map(texts::get).toList());
            for (int j = 0; j < missingIndexes.size(); j++) {
                int index = missingIndexes.get(j);
                result.set(index, computed.get(j));
                writeCache(keys.get(index), computed.get(j));
            }
        }
        return result;
    }

    @Override
    public String modelId() {
        return delegate.modelId();
    }

    private List<String> readCache(List<String> keys) {
        try {
            List<String> values = redis.opsForValue().multiGet(keys);
            if (values != null && values.size() == keys.size()) {
                return values;
            }
        } catch (RuntimeException e) {
            log.warn("Embedding cache read failed, computing instead: {}", e.getMessage());
        }
        return new ArrayList<>(java.util.Collections.nCopies(keys.size(), null));
    }

    private void writeCache(String key, float[] vector) {
        try {
            redis.opsForValue().set(key, encode(vector), TTL);
        } catch (RuntimeException e) {
            log.debug("Embedding cache write failed: {}", e.getMessage());
        }
    }

    private String key(String text) {
        return "emb:" + delegate.modelId() + ":" + sha256(text);
    }

    static String encode(float[] vector) {
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES);
        buffer.asFloatBuffer().put(vector);
        return Base64.getEncoder().encodeToString(buffer.array());
    }

    static float[] decode(String value) {
        ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(value));
        float[] vector = new float[buffer.remaining() / Float.BYTES];
        buffer.asFloatBuffer().get(vector);
        return vector;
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
