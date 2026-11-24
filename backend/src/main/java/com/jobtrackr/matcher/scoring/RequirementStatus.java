package com.jobtrackr.matcher.scoring;

public enum RequirementStatus {
    /** Clearly covered: the skill is used in a bullet, or a chunk is semantically very close. */
    MATCHED,
    /** Skill is listed in the skills section but no bullet shows it being used. */
    UNDERSOLD,
    /** Responsibility only loosely matched: the closest bullet is a rewrite candidate. */
    WEAK,
    /** Nothing in the resume covers it. */
    MISSING
}
