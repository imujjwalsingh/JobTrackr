package com.jobtrackr.ai.skills;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Curated dictionary of technologies with aliases ("postgres" -> PostgreSQL, "k8s" -> Kubernetes).
 * Used for offline JD extraction, ATS-style keyword scoring and the anti-hallucination guard, so all
 * three agree on what counts as "the same skill".
 */
@Component
public class SkillLexicon {

    private final Map<String, List<Pattern>> patternsByCanonical = new LinkedHashMap<>();
    private final Map<String, String> canonicalByAlias = new LinkedHashMap<>();

    public SkillLexicon() {
        this(readResource("skills/skill-lexicon.txt"));
    }

    SkillLexicon(List<String> lines) {
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] names = line.split("\\|");
            String canonical = stripMarker(names[0].strip());
            List<Pattern> patterns = new ArrayList<>();
            for (String name : names) {
                String alias = name.strip();
                boolean caseSensitive = alias.startsWith("=");
                alias = stripMarker(alias);
                patterns.add(boundaryPattern(alias, caseSensitive));
                canonicalByAlias.putIfAbsent(alias.toLowerCase(Locale.ROOT), canonical);
            }
            patternsByCanonical.put(canonical, List.copyOf(patterns));
        }
    }

    /** Canonical names of every known technology mentioned in {@code text}, in lexicon order. */
    public Set<String> find(String text) {
        Set<String> found = new LinkedHashSet<>();
        if (text == null || text.isBlank()) {
            return found;
        }
        patternsByCanonical.forEach((canonical, patterns) -> {
            if (patterns.stream().anyMatch(p -> p.matcher(text).find())) {
                found.add(canonical);
            }
        });
        return found;
    }

    public boolean mentions(String text, String canonical) {
        List<Pattern> patterns = patternsByCanonical.get(canonical);
        if (patterns == null) {
            return text != null && boundaryPattern(canonical, false).matcher(text).find();
        }
        return text != null && patterns.stream().anyMatch(p -> p.matcher(text).find());
    }

    public boolean isKnown(String canonical) {
        return patternsByCanonical.containsKey(canonical);
    }

    /**
     * Maps a free-form skill name (e.g. from an LLM: "Postgres", "Spring-Boot") to its canonical form.
     * Unknown names are returned cleaned up rather than dropped: the lexicon is not exhaustive.
     */
    public String canonicalize(String name) {
        String cleaned = name.strip().replaceAll("\\s+", " ");
        String exact = canonicalByAlias.get(cleaned.toLowerCase(Locale.ROOT));
        if (exact != null) {
            return exact;
        }
        Set<String> found = find(cleaned);
        if (found.size() == 1) {
            String only = found.iterator().next();
            if (cleaned.length() <= only.length() + 8) {
                return only;
            }
        }
        return cleaned.length() > 100 ? cleaned.substring(0, 100) : cleaned;
    }

    public Optional<String> lookup(String alias) {
        return Optional.ofNullable(canonicalByAlias.get(alias.strip().toLowerCase(Locale.ROOT)));
    }

    private static Pattern boundaryPattern(String alias, boolean caseSensitive) {
        // Not preceded by a letter/digit, not followed by a letter/digit/+/# (so "C" doesn't match "C++").
        String regex = "(?<![A-Za-z0-9])" + Pattern.quote(alias) + "(?![A-Za-z0-9+#])";
        return caseSensitive ? Pattern.compile(regex) : Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    private static String stripMarker(String name) {
        return name.startsWith("=") ? name.substring(1) : name;
    }

    private static List<String> readResource(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read skill lexicon " + path, e);
        }
    }
}
