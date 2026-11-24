package com.jobtrackr.jd.web.dto;

import com.jobtrackr.jd.domain.JdRequirement;
import com.jobtrackr.jd.domain.RequirementCategory;
import com.jobtrackr.jd.domain.RequirementPriority;
import java.util.UUID;

public record RequirementResponse(UUID id, RequirementCategory category, RequirementPriority priority,
        String text, String skill) {

    public static RequirementResponse from(JdRequirement r) {
        return new RequirementResponse(r.getId(), r.getCategory(), r.getPriority(), r.getText(), r.getSkill());
    }
}
