package com.jobtrackr.ai.llm;

import java.util.List;

/** Structured view of a job description. Also the JSON schema the LLM is asked to fill. */
public record JdExtraction(
        String roleTitle,
        String company,
        String location,
        Integer minYearsExperience,
        List<String> requiredSkills,
        List<String> niceToHaveSkills,
        List<String> responsibilities) {

    public JdExtraction {
        requiredSkills = requiredSkills == null ? List.of() : List.copyOf(requiredSkills);
        niceToHaveSkills = niceToHaveSkills == null ? List.of() : List.copyOf(niceToHaveSkills);
        responsibilities = responsibilities == null ? List.of() : List.copyOf(responsibilities);
    }
}
