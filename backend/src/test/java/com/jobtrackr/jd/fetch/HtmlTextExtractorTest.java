package com.jobtrackr.jd.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HtmlTextExtractorTest {

    @Test
    void keepsStructureAndDropsNoise() {
        String html = """
                <html><head><title>x</title><script>track()</script></head>
                <body><nav>Home | Jobs</nav>
                <h1>Backend Engineer</h1>
                <p>We build <b>payments</b>&nbsp;infrastructure.</p>
                <ul><li>Java and Spring Boot</li><li>Kafka</li></ul>
                <footer>(c) Acme</footer></body></html>
                """;

        String text = HtmlTextExtractor.toText(html);

        assertThat(text.lines()).containsExactly(
                "Backend Engineer",
                "We build payments infrastructure.",
                "- Java and Spring Boot",
                "- Kafka");
    }
}
