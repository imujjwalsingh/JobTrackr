package com.jobtrackr.matcher.guard;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobtrackr.ai.skills.SkillLexicon;
import com.jobtrackr.matcher.guard.HallucinationGuard.GuardResult;
import org.junit.jupiter.api.Test;

class HallucinationGuardTest {

    private static final String RESUME = """
            Built REST APIs in Java and Spring Boot for a payments ledger serving 2M requests per day
            Wrote integration tests with JUnit and Mockito, raising coverage from 45% to 80%
            Worked on services that publish order events to Kafka
            Tools: Kafka, Redis, PostgreSQL, Docker, Git, AWS
            """;
    private static final String BULLET = "Wrote integration tests with JUnit and Mockito, raising coverage from 45% to 80%";

    private final HallucinationGuard guard = new HallucinationGuard(new SkillLexicon());

    @Test
    void allowsAnHonestRephrase() {
        GuardResult result = guard.check(BULLET,
                "Raised test coverage from 45% to 80% by writing JUnit and Mockito integration tests for core APIs",
                RESUME);

        assertThat(result.allowed()).isTrue();
        assertThat(result.reason()).isNull();
    }

    @Test
    void allowsSkillsFromElsewhereInTheResume() {
        assertThat(guard.check("Worked on services that publish order events to Kafka",
                "Built event publishers on AWS that stream order events to Kafka", RESUME).allowed()).isTrue();
    }

    @Test
    void blocksTechnologyNotInTheResume() {
        GuardResult result = guard.check(BULLET,
                "Wrote integration tests with JUnit and Mockito on Kubernetes, raising coverage from 45% to 80%", RESUME);

        assertThat(result.allowed()).isFalse();
        assertThat(result.reason()).contains("Kubernetes");
    }

    @Test
    void blocksUnknownTechLookingTokens() {
        GuardResult result = guard.check("Worked on services that publish order events to Kafka",
                "Streamed order events from Kafka into ClickHouse for analytics", RESUME);

        assertThat(result.allowed()).isFalse();
        assertThat(result.reason()).contains("ClickHouse");
    }

    @Test
    void blocksInventedMetrics() {
        GuardResult result = guard.check(BULLET,
                "Raised coverage from 45% to 80%, cutting production defects by 35%", RESUME);

        assertThat(result.allowed()).isFalse();
        assertThat(result.reason()).contains("35%");
    }

    @Test
    void genericAcronymsAreNotTechnologyClaims() {
        assertThat(guard.check("Worked on services that publish order events to Kafka",
                "Exposed CRUD APIs and published order events to Kafka", RESUME).allowed()).isTrue();
    }

    @Test
    void blocksEmptyAndOverlongSuggestions() {
        assertThat(guard.check(BULLET, "  ", RESUME).allowed()).isFalse();
        assertThat(guard.check(BULLET, "word ".repeat(80), RESUME).allowed()).isFalse();
    }

    @Test
    void extractsNumbersAndTechTokens() {
        assertThat(HallucinationGuard.numbers("Cut p99 latency by 40% for 2M users, 3x faster than 1.5 s"))
                .containsExactly("40%", "2m", "3x", "1.5");
        assertThat(HallucinationGuard.techTokens("Used GraphQL, AWS S3 and Node.js with OAuth2"))
                .containsExactly("GraphQL", "AWS", "S3", "Node.js", "OAuth2");
    }
}
