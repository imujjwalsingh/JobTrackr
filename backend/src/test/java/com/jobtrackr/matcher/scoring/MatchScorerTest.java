package com.jobtrackr.matcher.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobtrackr.ai.skills.SkillLexicon;
import com.jobtrackr.jd.service.JobDescriptionView.RequirementView;
import com.jobtrackr.matcher.scoring.MatchResult.RequirementMatch;
import com.jobtrackr.resume.service.ResumeVersionView.ChunkView;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchScorerTest {

    private final MatchScorer scorer = new MatchScorer(new SkillLexicon(), new MatcherProperties(0.70, 0.45, 6));

    private final ChunkView bullet = new ChunkView(UUID.randomUUID(), "EXPERIENCE",
            "Built Java services that process payments", true, false);
    private final ChunkView skillsLine = new ChunkView(UUID.randomUUID(), "SKILLS", "Tools: AWS, Docker", false, true);

    private final RequirementView java = skill("Java", true);
    private final RequirementView aws = skill("AWS", true);
    private final RequirementView kubernetes = skill("Kubernetes", false);
    private final RequirementView responsibility = new RequirementView(UUID.randomUUID(), false, true,
            "Design event-driven microservices", null);

    @Test
    void classifiesEachRequirement() {
        MatchResult result = score();

        assertThat(statusOf(result, java)).isEqualTo(RequirementStatus.MATCHED);
        assertThat(statusOf(result, aws)).isEqualTo(RequirementStatus.UNDERSOLD);
        assertThat(statusOf(result, kubernetes)).isEqualTo(RequirementStatus.MISSING);
        assertThat(statusOf(result, responsibility)).isEqualTo(RequirementStatus.WEAK);
        assertThat(result.details().missingSkills()).containsExactly("Kubernetes");
        assertThat(result.details().undersoldSkills()).containsExactly("AWS");
    }

    @Test
    void computesWeightedScores() {
        MatchResult result = score();

        // skills: (Java 1*1 + AWS 1*0.6 + Kubernetes 0.5*0) / 2.5 = 64
        assertThat(result.skillsScore()).isEqualTo(64);
        // experience: (0.55 - 0.45) / (0.70 - 0.45) = 0.4
        assertThat(result.experienceScore()).isEqualTo(40);
        // keywords: Java and AWS appear somewhere, Kubernetes doesn't -> 2/3
        assertThat(result.keywordScore()).isEqualTo(67);
        // 0.5*64 + 0.3*40 + 0.2*67 = 57.4
        assertThat(result.overallScore()).isEqualTo(57);
    }

    @Test
    void weakAndUndersoldRequirementsTargetTheirClosestBullet() {
        MatchResult result = score();

        assertThat(result.rewriteCandidates()).singleElement().satisfies(candidate -> {
            assertThat(candidate.chunkId()).isEqualTo(bullet.id());
            assertThat(candidate.targetRequirements())
                    .containsExactly("Show hands-on use of AWS", "Design event-driven microservices");
        });
    }

    @Test
    void emptyJobDescriptionScoresFull() {
        MatchResult result = scorer.score(List.of(), List.of(bullet), Map.of());

        assertThat(result.overallScore()).isEqualTo(100);
        assertThat(result.rewriteCandidates()).isEmpty();
    }

    private MatchResult score() {
        Map<UUID, BestMatch> best = Map.of(
                java.id(), new BestMatch(bullet.id(), 0.50, bullet.id(), 0.50),
                aws.id(), new BestMatch(skillsLine.id(), 0.60, bullet.id(), 0.30),
                kubernetes.id(), new BestMatch(bullet.id(), 0.20, bullet.id(), 0.20),
                responsibility.id(), new BestMatch(bullet.id(), 0.55, bullet.id(), 0.55));
        return scorer.score(List.of(java, aws, kubernetes, responsibility), List.of(bullet, skillsLine), best);
    }

    private static RequirementStatus statusOf(MatchResult result, RequirementView requirement) {
        return result.details().requirements().stream()
                .filter(m -> m.requirementId().equals(requirement.id()))
                .map(RequirementMatch::status)
                .findFirst().orElseThrow();
    }

    private static RequirementView skill(String name, boolean required) {
        return new RequirementView(UUID.randomUUID(), true, required, name, name);
    }
}
