package com.jobtrackr.ai.skills;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SkillLexiconTest {

    private final SkillLexicon lexicon = new SkillLexicon();

    @Test
    void findsCanonicalSkillsThroughAliases() {
        assertThat(lexicon.find("Built services on Spring-Boot with postgres, k8s and Apache Kafka"))
                .contains("Spring Boot", "PostgreSQL", "Kubernetes", "Kafka");
    }

    @Test
    void respectsWordBoundaries() {
        assertThat(lexicon.find("Wrote JavaScript widgets")).contains("JavaScript").doesNotContain("Java");
        assertThat(lexicon.find("Tuned PostgreSQL queries")).contains("PostgreSQL").doesNotContain("SQL");
        assertThat(lexicon.find("Ported a C++ engine")).contains("C++").doesNotContain("C");
    }

    @Test
    void caseSensitiveAliasesAvoidEnglishFalsePositives() {
        assertThat(lexicon.find("Ready to go the extra mile and react quickly")).doesNotContain("Go", "React");
        assertThat(lexicon.find("Microservices in Go with a React UI")).contains("Go", "React", "Microservices");
    }

    @Test
    void canonicalizesFreeFormNames() {
        assertThat(lexicon.canonicalize("Postgres")).isEqualTo("PostgreSQL");
        assertThat(lexicon.canonicalize("  spring boot ")).isEqualTo("Spring Boot");
        assertThat(lexicon.canonicalize("RESTful APIs")).isEqualTo("REST");
        assertThat(lexicon.canonicalize("Some Niche Tool")).isEqualTo("Some Niche Tool");
    }

    @Test
    void mentionsChecksOneSkill() {
        assertThat(lexicon.mentions("Deployed to EKS on amazon web services", "AWS")).isTrue();
        assertThat(lexicon.mentions("Deployed to on-prem servers", "AWS")).isFalse();
    }
}
