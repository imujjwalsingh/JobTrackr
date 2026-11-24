package com.jobtrackr.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Sample inputs shared by unit and integration tests. */
public final class Fixtures {

    public static final String JD_TEXT = """
            Senior Backend Engineer
            Location: Bengaluru, India

            What you'll do
            - Design and build event-driven microservices that process millions of orders a day
            - Own REST APIs end to end, from design reviews to production monitoring
            - Mentor engineers and improve our CI/CD pipelines

            Requirements
            - 3+ years of experience with Java and Spring Boot
            - Strong SQL skills with PostgreSQL
            - Experience with Kafka and Docker

            Nice to have
            - Kubernetes and AWS
            - Familiarity with Redis caching
            """;

    private Fixtures() {
    }

    /** One-page LaTeX resume in the \resumeItem macro style (src/test/resources/fixtures/sample-resume.tex). */
    public static String sampleResume() {
        try (InputStream in = Fixtures.class.getResourceAsStream("/fixtures/sample-resume.tex")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
