package com.jobtrackr.matcher.repository;

import com.jobtrackr.matcher.scoring.BestMatch;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The pgvector part of the matcher: for every JD requirement, the closest resume chunk and the closest
 * bullet by cosine distance ({@code <=>}), in a single round trip using LATERAL joins.
 *
 * <p>Why exact search and no HNSW index: the candidate set is one resume version (a few dozen chunks), so a
 * sequential scan is both exact and fast. An approximate index pays off when searching across many rows,
 * e.g. "which of all my resume versions fits this JD best".
 *
 * <p>Design note: this read-only query joins tables owned by the jd and resume modules. It's a deliberate
 * read-model shortcut (like the insights queries); if the matcher became its own service it would keep
 * its own copy of the vectors, fed by events.
 */
@Repository
public class SimilarityRepository {

    private static final String BEST_MATCHES = """
            SELECT r.id AS requirement_id,
                   best.id AS chunk_id, best.similarity AS similarity,
                   best_bullet.id AS bullet_id, best_bullet.similarity AS bullet_similarity
            FROM jd_requirements r
            LEFT JOIN LATERAL (
                SELECT c.id, 1 - (c.embedding <=> r.embedding) AS similarity
                FROM resume_chunks c
                WHERE c.resume_version_id = ? AND c.embedding IS NOT NULL
                ORDER BY c.embedding <=> r.embedding
                LIMIT 1
            ) best ON true
            LEFT JOIN LATERAL (
                SELECT c.id, 1 - (c.embedding <=> r.embedding) AS similarity
                FROM resume_chunks c
                WHERE c.resume_version_id = ? AND c.kind = 'BULLET' AND c.embedding IS NOT NULL
                ORDER BY c.embedding <=> r.embedding
                LIMIT 1
            ) best_bullet ON true
            WHERE r.job_description_id = ? AND r.embedding IS NOT NULL
            ORDER BY r.position
            """;

    private final JdbcTemplate jdbc;

    public SimilarityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<UUID, BestMatch> bestMatches(UUID jobDescriptionId, UUID resumeVersionId) {
        Map<UUID, BestMatch> result = new LinkedHashMap<>();
        jdbc.query(BEST_MATCHES, rs -> {
            result.put(rs.getObject("requirement_id", UUID.class), new BestMatch(
                    rs.getObject("chunk_id", UUID.class), rs.getDouble("similarity"),
                    rs.getObject("bullet_id", UUID.class), rs.getDouble("bullet_similarity")));
        }, resumeVersionId, resumeVersionId, jobDescriptionId);
        return result;
    }
}
