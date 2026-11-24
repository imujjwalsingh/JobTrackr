package com.jobtrackr.ai.embedding;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;

/** Adapter from our port to whichever Spring AI EmbeddingModel is active (transformers, openai, ...). */
public class SpringAiEmbeddingClient implements EmbeddingClient {

    private static final int BATCH_SIZE = 64;

    private final EmbeddingModel model;
    private final String modelId;
    private final int expectedDimensions;

    public SpringAiEmbeddingClient(EmbeddingModel model, String modelId, int expectedDimensions) {
        this.model = model;
        this.modelId = modelId;
        this.expectedDimensions = expectedDimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += BATCH_SIZE) {
            List<String> batch = texts.subList(from, Math.min(texts.size(), from + BATCH_SIZE));
            vectors.addAll(model.embed(batch));
        }
        if (!vectors.isEmpty() && vectors.getFirst().length != expectedDimensions) {
            throw new IllegalStateException("Embedding model " + modelId + " returned " + vectors.getFirst().length
                    + " dimensions but the database expects " + expectedDimensions
                    + ". Configure the provider for " + expectedDimensions + " dimensions.");
        }
        return vectors;
    }

    @Override
    public String modelId() {
        return modelId;
    }
}
