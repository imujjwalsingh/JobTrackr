package com.jobtrackr.ai.embedding;

import com.jobtrackr.ai.skills.SkillLexicon;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Offline fallback: "feature hashing" of words, word pairs and canonical skills into a fixed-size vector.
 * It captures lexical overlap (and skill synonyms via the lexicon) but no real semantics. It's used when
 * no embedding provider is configured and in tests, where determinism matters more than quality.
 */
public class HashingEmbeddingClient implements EmbeddingClient {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "in", "into", "is", "it", "of", "on",
            "or", "our", "the", "to", "we", "with", "you", "your", "will", "using", "used", "use", "that", "this");

    private final SkillLexicon lexicon;
    private final int dimensions;

    public HashingEmbeddingClient(SkillLexicon lexicon, int dimensions) {
        this.lexicon = lexicon;
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (String text : texts) {
            vectors.add(embedOne(text));
        }
        return vectors;
    }

    @Override
    public String modelId() {
        return "hashing-v1-" + dimensions;
    }

    float[] embedOne(String text) {
        float[] vector = new float[dimensions];
        String[] tokens = text.toLowerCase(Locale.ROOT).split("[^a-z0-9+#]+");
        String previous = null;
        for (String token : tokens) {
            if (token.length() < 2 || STOP_WORDS.contains(token)) {
                continue;
            }
            add(vector, token, 1.0f);
            if (previous != null) {
                add(vector, previous + " " + token, 0.5f);
            }
            previous = token;
        }
        for (String skill : lexicon.find(text)) {
            add(vector, "skill:" + skill, 2.0f);
        }
        normalize(vector);
        return vector;
    }

    private void add(float[] vector, String feature, float weight) {
        int hash = feature.hashCode();
        int index = Math.floorMod(hash, dimensions);
        float sign = ((hash >>> 16) & 1) == 0 ? 1f : -1f;
        vector[index] += sign * weight;
    }

    private static void normalize(float[] vector) {
        double norm = 0;
        for (float v : vector) {
            norm += v * v;
        }
        if (norm == 0) {
            vector[0] = 1f; // pgvector cosine distance is undefined for the zero vector
            return;
        }
        float inverse = (float) (1.0 / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= inverse;
        }
    }
}
