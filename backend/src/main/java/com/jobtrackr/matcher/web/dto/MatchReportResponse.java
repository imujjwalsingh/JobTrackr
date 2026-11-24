package com.jobtrackr.matcher.web.dto;

import com.jobtrackr.matcher.domain.MatchReport;
import com.jobtrackr.matcher.domain.MatchStatus;
import com.jobtrackr.matcher.scoring.MatchResult.MatchDetails;
import com.jobtrackr.matcher.scoring.MatchResult.RequirementMatch;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MatchReportResponse(
        UUID id,
        MatchStatus status,
        String failureReason,
        UUID jobDescriptionId,
        UUID resumeVersionId,
        UUID applicationId,
        Integer overallScore,
        Breakdown breakdown,
        List<String> missingSkills,
        List<String> undersoldSkills,
        List<RequirementMatch> requirements,
        List<SuggestionResponse> suggestions,
        String rewriteNote,
        UUID tailoredVersionId,
        Instant createdAt,
        Instant completedAt) {

    public record Breakdown(Integer skills, Integer experience, Integer keywords) {
    }

    public static MatchReportResponse from(MatchReport r, MatchDetails details, List<SuggestionResponse> suggestions) {
        MatchDetails d = details == null ? new MatchDetails(List.of(), List.of(), List.of()) : details;
        return new MatchReportResponse(r.getId(), r.getStatus(), r.getFailureReason(), r.getJobDescriptionId(),
                r.getResumeVersionId(), r.getApplicationId(), r.getOverallScore(),
                new Breakdown(r.getSkillsScore(), r.getExperienceScore(), r.getKeywordScore()),
                d.missingSkills(), d.undersoldSkills(), d.requirements(), suggestions, r.getRewriteNote(),
                r.getTailoredVersionId(), r.getCreatedAt(), r.getCompletedAt());
    }
}
