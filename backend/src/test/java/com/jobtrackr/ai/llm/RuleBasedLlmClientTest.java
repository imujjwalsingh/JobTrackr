package com.jobtrackr.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;

import static com.jobtrackr.support.Fixtures.JD_TEXT;

import com.jobtrackr.ai.skills.SkillLexicon;
import org.junit.jupiter.api.Test;

class RuleBasedLlmClientTest {

    private final RuleBasedLlmClient client = new RuleBasedLlmClient(new SkillLexicon());

    @Test
    void extractsRoleLocationAndYears() {
        JdExtraction extraction = client.extractJobDescription(JD_TEXT);

        assertThat(extraction.roleTitle()).isEqualTo("Senior Backend Engineer");
        assertThat(extraction.location()).isEqualTo("Bengaluru, India");
        assertThat(extraction.minYearsExperience()).isEqualTo(3);
    }

    @Test
    void splitsRequiredAndNiceToHaveSkills() {
        JdExtraction extraction = client.extractJobDescription(JD_TEXT);

        assertThat(extraction.requiredSkills()).contains("Java", "Spring Boot", "PostgreSQL", "Kafka", "Docker", "SQL");
        assertThat(extraction.niceToHaveSkills()).contains("Kubernetes", "AWS", "Redis");
        assertThat(extraction.niceToHaveSkills()).doesNotContainAnyElementsOf(extraction.requiredSkills());
    }

    @Test
    void takesResponsibilitiesFromTheirSection() {
        JdExtraction extraction = client.extractJobDescription(JD_TEXT);

        assertThat(extraction.responsibilities()).hasSize(3);
        assertThat(extraction.responsibilities().getFirst()).startsWith("Design and build event-driven microservices");
    }

    @Test
    void neverSuggestsRewrites() {
        assertThat(client.supportsRewrites()).isFalse();
    }
}
