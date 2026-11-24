package com.jobtrackr.resume.domain;

import java.util.Locale;

public enum ResumeSection {
    SUMMARY,
    EXPERIENCE,
    PROJECTS,
    SKILLS,
    EDUCATION,
    CERTIFICATIONS,
    ACHIEVEMENTS,
    OTHER;

    /** Classifies a section heading such as "Work Experience" or "Technical Skills". */
    public static ResumeSection fromHeading(String heading) {
        String h = heading.toLowerCase(Locale.ROOT);
        if (h.matches(".*(experience|employment|work history|professional).*")) {
            return EXPERIENCE;
        }
        if (h.contains("project")) {
            return PROJECTS;
        }
        if (h.matches(".*(skill|technolog|technical|tools|stack).*")) {
            return SKILLS;
        }
        if (h.matches(".*(education|academic).*")) {
            return EDUCATION;
        }
        if (h.matches(".*(summary|profile|objective|about).*")) {
            return SUMMARY;
        }
        if (h.contains("certif")) {
            return CERTIFICATIONS;
        }
        if (h.matches(".*(achievement|award|honou?r|accomplishment).*")) {
            return ACHIEVEMENTS;
        }
        return OTHER;
    }
}
