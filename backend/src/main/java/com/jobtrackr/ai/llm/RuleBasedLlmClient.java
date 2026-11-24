package com.jobtrackr.ai.llm;

import com.jobtrackr.ai.skills.SkillLexicon;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works with no API key: finds skills with the lexicon, splits required vs nice-to-have by section headings,
 * and takes bullet-like lines as responsibilities. Less accurate than an LLM, but the whole matcher
 * pipeline stays usable (and testable) offline. It never suggests rewrites.
 */
public class RuleBasedLlmClient implements LlmClient {

    private static final Pattern NICE_HEADING = Pattern.compile(
            "(?i)\\b(nice to have|good to have|preferred|bonus|desirable|plus points?|would be a plus)\\b");
    private static final Pattern OTHER_HEADING = Pattern.compile(
            "(?i)^\\W*(requirements|qualifications|must have|what you('ll| will) (do|bring)|responsibilities"
                    + "|about (you|the role|us)|skills|who you are|key skills|your role)\\b.{0,40}$");
    private static final Pattern RESPONSIBILITY_HEADING = Pattern.compile(
            "(?i)^\\W*(responsibilities|what you('ll| will) do|your role|the role|duties|day to day)\\b.{0,40}$");
    private static final Pattern YEARS = Pattern.compile("(?i)(\\d{1,2})\\s*\\+?\\s*(?:-|to)?\\s*\\d{0,2}\\s*\\+?\\s*years?");
    private static final Pattern LOCATION = Pattern.compile("(?im)^\\W*location\\s*[:\\-]\\s*(.{2,100})$");
    private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*\\u2022\\u00b7\\u25aa\\u2013]|\\d+[.)])\\s+(.+)$");
    private static final Pattern ROLE_WORDS = Pattern.compile(
            "(?i)\\b(engineer|developer|architect|analyst|manager|lead|sde|scientist|consultant|programmer)\\b");

    private final SkillLexicon lexicon;

    public RuleBasedLlmClient(SkillLexicon lexicon) {
        this.lexicon = lexicon;
    }

    @Override
    public String name() {
        return "rule-based";
    }

    @Override
    public JdExtraction extractJobDescription(String text) {
        List<String> lines = text.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();

        Set<String> required = new LinkedHashSet<>();
        Set<String> nice = new LinkedHashSet<>();
        List<String> responsibilities = new ArrayList<>();
        List<String> bulletFallback = new ArrayList<>();
        boolean inNiceSection = false;
        boolean inResponsibilities = false;

        for (String line : lines) {
            boolean shortLine = line.length() <= 60;
            if (shortLine && NICE_HEADING.matcher(line).find() && lexicon.find(line).isEmpty()) {
                inNiceSection = true;
                inResponsibilities = false;
                continue;
            }
            if (shortLine && OTHER_HEADING.matcher(line).find()) {
                inNiceSection = false;
                inResponsibilities = RESPONSIBILITY_HEADING.matcher(line).find();
                continue;
            }
            Set<String> skills = lexicon.find(line);
            boolean niceLine = inNiceSection || NICE_HEADING.matcher(line).find();
            (niceLine ? nice : required).addAll(skills);

            String content = bulletContent(line);
            if (content.length() >= 25 && content.length() <= 300) {
                if (inResponsibilities) {
                    responsibilities.add(content);
                } else if (!niceLine && BULLET.matcher(line).matches()) {
                    bulletFallback.add(content);
                }
            }
        }
        nice.removeAll(required);
        if (responsibilities.isEmpty()) {
            responsibilities = bulletFallback;
        }
        return new JdExtraction(roleTitle(lines), null, location(text), minYears(text),
                List.copyOf(required), List.copyOf(nice), responsibilities.stream().limit(12).toList());
    }

    @Override
    public boolean supportsRewrites() {
        return false;
    }

    @Override
    public List<BulletRewrite> rewriteBullets(RewriteRequest request) {
        return List.of();
    }

    private static String bulletContent(String line) {
        Matcher m = BULLET.matcher(line);
        return m.matches() ? m.group(1).strip() : line;
    }

    private static String roleTitle(List<String> lines) {
        return lines.stream().limit(8)
                .filter(l -> l.length() <= 100 && ROLE_WORDS.matcher(l).find())
                .findFirst()
                .orElse(lines.isEmpty() ? null : truncate(lines.getFirst(), 100));
    }

    private static String location(String text) {
        Matcher m = LOCATION.matcher(text);
        return m.find() ? m.group(1).strip() : null;
    }

    private static Integer minYears(String text) {
        Matcher m = YEARS.matcher(text.toLowerCase(Locale.ROOT));
        Integer min = null;
        while (m.find()) {
            int years = Integer.parseInt(m.group(1));
            if (years > 0 && years <= 30 && (min == null || years < min)) {
                min = years;
            }
        }
        return min;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
