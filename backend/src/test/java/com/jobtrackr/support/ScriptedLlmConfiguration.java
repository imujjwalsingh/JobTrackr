package com.jobtrackr.support;

import com.jobtrackr.ai.llm.BulletRewrite;
import com.jobtrackr.ai.llm.JdExtraction;
import com.jobtrackr.ai.llm.LlmClient;
import com.jobtrackr.ai.llm.RewriteRequest;
import com.jobtrackr.ai.llm.RuleBasedLlmClient;
import com.jobtrackr.ai.skills.SkillLexicon;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Deterministic stand-in for the LLM in integration tests. Extraction is rule-based; rewrites follow a
 * script so the hallucination guard can be exercised end to end:
 * a Kafka bullet gets an invented technology, a JUnit bullet gets an invented metric, anything else
 * gets an honest rephrase.
 */
@TestConfiguration(proxyBeanMethods = false)
public class ScriptedLlmConfiguration {

    public static final String NAME = "test-llm";

    @Bean
    @Primary
    LlmClient scriptedLlmClient(SkillLexicon lexicon) {
        RuleBasedLlmClient extractor = new RuleBasedLlmClient(lexicon);
        return new LlmClient() {
            @Override
            public String name() {
                return NAME;
            }

            @Override
            public JdExtraction extractJobDescription(String text) {
                return extractor.extractJobDescription(text);
            }

            @Override
            public boolean supportsRewrites() {
                return true;
            }

            @Override
            public List<BulletRewrite> rewriteBullets(RewriteRequest request) {
                return request.bullets().stream().map(b -> {
                    String text;
                    if (b.text().contains("Kafka")) {
                        text = b.text() + " running on Kubernetes";
                    } else if (b.text().contains("JUnit")) {
                        text = b.text() + ", cutting production defects by 35%";
                    } else {
                        text = "Designed and " + Character.toLowerCase(b.text().charAt(0)) + b.text().substring(1);
                    }
                    return new BulletRewrite(b.id(), text, "Speaks to: " + String.join("; ", b.targetRequirements()));
                }).toList();
            }
        };
    }
}
