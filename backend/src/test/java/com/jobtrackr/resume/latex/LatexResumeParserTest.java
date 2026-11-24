package com.jobtrackr.resume.latex;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobtrackr.resume.domain.ChunkKind;
import com.jobtrackr.resume.domain.ResumeSection;
import com.jobtrackr.support.Fixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

class LatexResumeParserTest {

    private final LatexResumeParser parser = new LatexResumeParser();

    @Test
    void parsesMacroStyleResume() {
        String source = Fixtures.sampleResume();

        List<ParsedChunk> chunks = parser.parse(source);

        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.BULLET).extracting(ParsedChunk::text).containsExactly(
                "Built REST APIs in Java and Spring Boot for a payments ledger serving 2M requests per day",
                "Wrote integration tests with JUnit and Mockito, raising coverage from 45% to 80%",
                "Worked on services that publish order events to Kafka",
                "Fixed production issues and improved slow SQL queries in PostgreSQL",
                "Created a URL shortener with Redis caching and per-user rate limiting",
                "Containerized the services with Docker Compose for local development");
        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.SKILLS).extracting(ParsedChunk::text).containsExactly(
                "Languages: Java, SQL, JavaScript",
                "Frameworks: Spring Boot, Hibernate, JUnit, Mockito",
                "Tools: Kafka, Redis, PostgreSQL, Docker, Git, AWS");
        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.ENTRY).extracting(ParsedChunk::text).containsExactly(
                "Acme Fintech | Jul 2025 – Present | Associate Software Engineer | Bengaluru, India",
                "URL Shortener | Spring Boot, Redis, Docker | 2026",
                "State Institute of Technology | 2021 – 2025 | B.Tech in Computer Science | India");
        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.TEXT).singleElement()
                .satisfies(c -> {
                    assertThat(c.section()).isEqualTo(ResumeSection.SUMMARY);
                    assertThat(c.text()).startsWith("Backend engineer with 1 year");
                });
    }

    @Test
    void assignsSections() {
        List<ParsedChunk> chunks = parser.parse(Fixtures.sampleResume());

        assertThat(chunks).filteredOn(c -> c.text().startsWith("Built REST")).singleElement()
                .extracting(ParsedChunk::section).isEqualTo(ResumeSection.EXPERIENCE);
        assertThat(chunks).filteredOn(c -> c.text().startsWith("Created a URL")).singleElement()
                .extracting(ParsedChunk::section).isEqualTo(ResumeSection.PROJECTS);
        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.SKILLS)
                .allSatisfy(c -> assertThat(c.section()).isEqualTo(ResumeSection.SKILLS));
    }

    @Test
    void bulletSpansPointAtTheEditableLatex() {
        String source = Fixtures.sampleResume();

        ParsedChunk bullet = parser.parse(source).stream()
                .filter(c -> c.text().startsWith("Wrote integration tests")).findFirst().orElseThrow();

        assertThat(source.substring(bullet.start(), bullet.end()))
                .isEqualTo("Wrote integration tests with JUnit and Mockito, raising coverage from 45\\% to 80\\%");
    }

    @Test
    void commentedOutBulletsAreIgnored() {
        assertThat(parser.parse(Fixtures.sampleResume()))
                .noneMatch(c -> c.text().contains("commented out"));
    }

    @Test
    void parsesPlainItemizeResume() {
        String source = """
                \\documentclass{article}
                \\begin{document}
                \\section*{Work Experience}
                \\textbf{Globex} \\hfill 2024--2025
                \\begin{itemize}
                  \\item Migrated batch jobs to \\textbf{Spring Batch}, cutting runtime by 30\\%
                  \\item[--] Mentored two interns
                \\end{itemize}
                \\section*{Skills}
                \\begin{itemize}
                  \\item Java, Kotlin \\\\ Docker, Kubernetes
                \\end{itemize}
                \\end{document}
                """;

        List<ParsedChunk> chunks = parser.parse(source);

        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.BULLET).extracting(ParsedChunk::text).containsExactly(
                "Migrated batch jobs to Spring Batch, cutting runtime by 30%",
                "Mentored two interns");
        assertThat(chunks).filteredOn(c -> c.kind() == ChunkKind.SKILLS).extracting(ParsedChunk::text)
                .containsExactly("Java, Kotlin", "Docker, Kubernetes");
    }
}
