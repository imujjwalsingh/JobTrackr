package com.jobtrackr.ai.llm;

import java.util.List;

/**
 * Our port for the two LLM tasks. Implementations: Spring AI (Anthropic/OpenAI, chosen by properties)
 * and a rule-based fallback that works with no API key.
 */
public interface LlmClient {

    /** e.g. "anthropic/claude-opus-5-5" or "rule-based"; stored with results for traceability. */
    String name();

    JdExtraction extractJobDescription(String jobDescriptionText);

    boolean supportsRewrites();

    List<BulletRewrite> rewriteBullets(RewriteRequest request);
}
