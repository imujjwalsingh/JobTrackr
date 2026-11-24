package com.jobtrackr.matcher.scoring;

import java.util.List;
import java.util.UUID;

public record MatchResult(
        int overallScore,
        int skillsScore,
        int experienceScore,
        int keywordScore,
        MatchDetails details,
        List<RewriteCandidate> rewriteCandidates) {

    /** The part stored as JSON on the report. */
    public record MatchDetails(List<RequirementMatch> requirements, List<String> missingSkills,
            List<String> undersoldSkills) {
    }

    public record RequirementMatch(
            UUID requirementId,
            String text,
            boolean skill,
            boolean required,
            RequirementStatus status,
            double similarity,
            UUID evidenceChunkId,
            String evidenceText,
            boolean keywordMatch) {
    }

    /** A bullet worth rewriting plus the requirements it should speak to. */
    public record RewriteCandidate(UUID chunkId, String text, List<String> targetRequirements) {
    }
}
