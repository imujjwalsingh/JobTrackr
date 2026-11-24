package com.jobtrackr.insights.web.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything the dashboard needs in one call. Rates are percentages (0-100), rounded to one decimal. */
public record InsightsResponse(
        Summary summary,
        List<SourceStats> bySource,
        List<ResumeVersionStats> byResumeVersion,
        List<SkillDemand> topSkills,
        List<FunnelStep> funnel) {

    public record Summary(long totalApplications, Map<String, Long> byStage, long applied, long responses,
            long callbacks, long offers, double responseRate, double callbackRate) {
    }

    /** responses = callbacks + explicit rejections; callbacks = reached assessment/interview/offer. */
    public record SourceStats(String source, long applied, long responses, long callbacks, double responseRate,
            double callbackRate) {
    }

    public record ResumeVersionStats(UUID resumeVersionId, String resumeName, int versionNumber, String label,
            long applied, long callbacks, double callbackRate) {
    }

    public record SkillDemand(String skill, long jobDescriptions, long requiredIn) {
    }

    public record FunnelStep(String step, long count, double conversionFromPrevious) {
    }
}
