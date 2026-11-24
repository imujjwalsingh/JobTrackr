package com.jobtrackr.jd.service;

import com.jobtrackr.ai.llm.JdExtraction;
import com.jobtrackr.ai.skills.SkillLexicon;
import com.jobtrackr.jd.domain.RequirementCategory;
import com.jobtrackr.jd.domain.RequirementPriority;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Normalises an extraction into requirement rows: canonical, de-duplicated skills plus responsibilities. */
@Component
public class RequirementBuilder {

    static final int MAX_SKILLS = 40;
    static final int MAX_RESPONSIBILITIES = 15;

    private final SkillLexicon lexicon;

    public RequirementBuilder(SkillLexicon lexicon) {
        this.lexicon = lexicon;
    }

    public List<Draft> build(JdExtraction extraction) {
        Map<String, Draft> skills = new LinkedHashMap<>();
        addSkills(skills, extraction.requiredSkills(), RequirementPriority.REQUIRED);
        addSkills(skills, extraction.niceToHaveSkills(), RequirementPriority.NICE_TO_HAVE);

        List<Draft> drafts = new ArrayList<>(skills.values().stream().limit(MAX_SKILLS).toList());
        Set<String> seen = new LinkedHashSet<>();
        for (String responsibility : extraction.responsibilities()) {
            String text = responsibility == null ? "" : responsibility.strip().replaceAll("\\s+", " ");
            if (text.length() < 10 || !seen.add(text.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (text.length() > 1000) {
                text = text.substring(0, 1000);
            }
            drafts.add(new Draft(RequirementCategory.RESPONSIBILITY, RequirementPriority.REQUIRED, text, null));
            if (seen.size() == MAX_RESPONSIBILITIES) {
                break;
            }
        }
        return drafts;
    }

    private void addSkills(Map<String, Draft> skills, List<String> names, RequirementPriority priority) {
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String canonical = lexicon.canonicalize(name);
            skills.putIfAbsent(canonical.toLowerCase(Locale.ROOT),
                    new Draft(RequirementCategory.SKILL, priority, canonical, canonical));
        }
    }

    public record Draft(RequirementCategory category, RequirementPriority priority, String text, String skill) {

        /** Bare skill names embed poorly against sentences; a short phrase gets closer to how bullets read. */
        public String embeddingText() {
            return category == RequirementCategory.SKILL ? "Experience with " + skill : text;
        }
    }
}
