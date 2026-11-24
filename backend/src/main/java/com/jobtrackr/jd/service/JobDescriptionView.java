package com.jobtrackr.jd.service;

import java.util.List;
import java.util.UUID;

/**
 * What other modules (the matcher) get to see of a job description. Plain types only, so consumers don't
 * depend on jd's entities or enums.
 */
public record JobDescriptionView(UUID id, boolean ready, String roleTitle, String company,
        List<RequirementView> requirements) {

    public record RequirementView(UUID id, boolean skill, boolean required, String text, String skillName) {
    }
}
