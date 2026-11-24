package com.jobtrackr.matcher.scoring;

import java.util.UUID;

/** Nearest chunk of any kind (evidence) and nearest bullet (rewrite target) for one requirement. */
public record BestMatch(UUID chunkId, double similarity, UUID bulletId, double bulletSimilarity) {
}
