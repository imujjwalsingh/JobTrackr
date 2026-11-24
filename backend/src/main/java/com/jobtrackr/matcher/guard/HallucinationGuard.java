package com.jobtrackr.matcher.guard;

import com.jobtrackr.ai.skills.SkillLexicon;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Deterministic check on every LLM rewrite before a user ever sees it. A rewrite is BLOCKED if it:
 * <ol>
 *   <li>names a known technology (lexicon) that appears nowhere in the original resume;</li>
 *   <li>contains a technology-looking token (PostgreSQL-style CamelCase, AWS-style acronyms, S3/EC2, Node.js)
 *       that appears nowhere in the resume, which catches tools the lexicon doesn't know;</li>
 *   <li>introduces a number/metric (e.g. "40%", "3x", "2M") that the original bullet doesn't state;</li>
 *   <li>is empty or absurdly long.</li>
 * </ol>
 * The prompt asks the model not to do any of this. The guard makes sure, because prompts are requests,
 * not guarantees.
 */
@Component
public class HallucinationGuard {

    private static final Pattern TECH_TOKEN = Pattern.compile(
            "(?<![A-Za-z0-9])(?:[A-Z][a-z0-9]+[A-Z][A-Za-z0-9]*"  // CamelCase: GraphQL, PostgreSQL
                    + "|[A-Z]{2,}[a-z]?[0-9]*"                     // acronyms: AWS, REST, GCP, APIs
                    + "|[A-Za-z]+[0-9]+[A-Za-z0-9]*"               // with digits: S3, EC2, OAuth2
                    + "|[A-Za-z]+(?:\\.[A-Za-z]+)+)"               // dotted: Node.js, Vue.js
                    + "(?![A-Za-z0-9])");
    private static final Pattern NUMBER = Pattern.compile(
            "(?<![A-Za-z0-9.])\\d+(?:[.,]\\d+)?\\s?(?:%|x|k|m|mm|bn|b|\\+)?(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE);
    /** Generic acronyms that aren't technology claims. */
    private static final Set<String> GENERIC = Set.of(
            "API", "UI", "UX", "ID", "KPI", "QA", "MVP", "SLA", "CRUD", "JSON", "XML", "HTTP", "HTTPS", "URL",
            "B2B", "B2C", "US", "USA", "EU", "UK", "HR", "IT", "PR", "CEO", "CTO", "ETA", "FAQ", "PDF", "CSV", "SDK");
    private static final int MAX_WORDS = 60;

    private final SkillLexicon lexicon;

    public HallucinationGuard(SkillLexicon lexicon) {
        this.lexicon = lexicon;
    }

    public GuardResult check(String originalBullet, String suggestion, String fullResumeText) {
        String text = suggestion == null ? "" : suggestion.strip();
        if (text.isEmpty()) {
            return GuardResult.block("Empty suggestion");
        }
        if (text.split("\\s+").length > MAX_WORDS) {
            return GuardResult.block("Suggestion is too long for a resume bullet");
        }

        Set<String> resumeSkills = lexicon.find(fullResumeText);
        for (String skill : lexicon.find(text)) {
            if (!resumeSkills.contains(skill)) {
                return GuardResult.block("Adds '" + skill + "', which does not appear anywhere in your resume");
            }
        }

        String resumeLower = fullResumeText.toLowerCase(Locale.ROOT);
        for (String token : techTokens(text)) {
            String normalized = token.endsWith("s") && token.length() > 2 && Character.isUpperCase(token.charAt(token.length() - 2))
                    ? token.substring(0, token.length() - 1) // "APIs" -> "API"
                    : token;
            if (GENERIC.contains(normalized.toUpperCase(Locale.ROOT))) {
                continue;
            }
            if (!resumeLower.contains(normalized.toLowerCase(Locale.ROOT))) {
                return GuardResult.block("Adds '" + token + "', which does not appear anywhere in your resume");
            }
        }

        Set<String> originalNumbers = numbers(originalBullet);
        for (String number : numbers(text)) {
            if (!originalNumbers.contains(number)) {
                return GuardResult.block("Adds the figure '" + number + "', which the original bullet does not state");
            }
        }
        return GuardResult.pass();
    }

    static Set<String> techTokens(String text) {
        Set<String> tokens = new LinkedHashSet<>();
        Matcher m = TECH_TOKEN.matcher(text);
        while (m.find()) {
            tokens.add(m.group());
        }
        return tokens;
    }

    static Set<String> numbers(String text) {
        Set<String> numbers = new LinkedHashSet<>();
        Matcher m = NUMBER.matcher(text == null ? "" : text);
        while (m.find()) {
            numbers.add(m.group().replaceAll("\\s", "").replace(",", "").toLowerCase(Locale.ROOT));
        }
        return numbers;
    }

    public record GuardResult(boolean allowed, String reason) {

        static GuardResult pass() {
            return new GuardResult(true, null);
        }

        static GuardResult block(String reason) {
            return new GuardResult(false, reason);
        }
    }
}
