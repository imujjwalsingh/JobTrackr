package com.jobtrackr.ai.embedding;

import java.util.List;

/**
 * Our own port for embeddings. Modules depend on this, not on Spring AI, so the provider (local ONNX model,
 * OpenAI, offline hashing) is a configuration choice and tests can run without any model.
 */
public interface EmbeddingClient {

    /** One vector per input text, in the same order. */
    List<float[]> embed(List<String> texts);

    /** Identifies the model; part of cache keys, since vectors from different models aren't comparable. */
    String modelId();
}
