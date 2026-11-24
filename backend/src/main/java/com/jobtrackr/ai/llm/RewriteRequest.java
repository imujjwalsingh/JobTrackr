package com.jobtrackr.ai.llm;

import java.util.List;

/**
 * Only the weak bullets and the requirements they should address are sent, never the whole resume:
 * cheaper, and the model can't wander off rewriting things nobody asked about.
 */
public record RewriteRequest(String targetRole, List<BulletInput> bullets, List<String> allowedTechnologies) {

    public record BulletInput(String id, String text, List<String> targetRequirements) {
    }
}
