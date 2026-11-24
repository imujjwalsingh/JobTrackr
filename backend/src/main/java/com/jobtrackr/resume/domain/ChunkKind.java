package com.jobtrackr.resume.domain;

public enum ChunkKind {
    /** An achievement bullet: the only kind that gets rewrite suggestions. */
    BULLET,
    /** A skills line, e.g. "Languages: Java, SQL". */
    SKILLS,
    /** An entry heading: company/role/dates, project title, school. */
    ENTRY,
    /** Free text, e.g. the summary paragraph. */
    TEXT
}
