package com.jobtrackr.insights.repository;

import com.jobtrackr.insights.web.dto.InsightsResponse.ResumeVersionStats;
import com.jobtrackr.insights.web.dto.InsightsResponse.SkillDemand;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Read side of the app (CQRS-lite): aggregate SQL straight into small projections instead of loading
 * entities and counting in Java. These queries read across module tables on purpose; insights owns no
 * data, it only reports on it.
 */
@Repository
public class InsightsQueries {

    /** Per application: did it ever reach a callback stage (from stage_history, so later rejections still count). */
    private static final String CALLBACK = """
            EXISTS (SELECT 1 FROM stage_history h
                    WHERE h.application_id = a.id AND h.to_stage IN ('ASSESSMENT', 'INTERVIEWING', 'OFFER'))
            """;

    private final JdbcTemplate jdbc;

    public InsightsQueries(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Long> countByStage(UUID userId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT stage, count(*) AS n FROM job_applications WHERE user_id = ? GROUP BY stage ORDER BY stage",
                rs -> {
                    counts.put(rs.getString("stage"), rs.getLong("n"));
                }, userId);
        return counts;
    }

    public List<SourceRow> bySource(UUID userId) {
        return jdbc.query("""
                SELECT a.source,
                       count(*) FILTER (WHERE a.stage <> 'WISHLIST') AS applied,
                       count(*) FILTER (WHERE %1$s OR a.stage = 'REJECTED') AS responses,
                       count(*) FILTER (WHERE %1$s) AS callbacks
                FROM job_applications a
                WHERE a.user_id = ?
                GROUP BY a.source
                ORDER BY applied DESC, a.source
                """.formatted(CALLBACK),
                (rs, i) -> new SourceRow(rs.getString("source"), rs.getLong("applied"), rs.getLong("responses"),
                        rs.getLong("callbacks")),
                userId);
    }

    public List<ResumeVersionStats> byResumeVersion(UUID userId) {
        return jdbc.query("""
                SELECT v.id, r.name, v.version_number, v.label,
                       count(*) FILTER (WHERE a.stage <> 'WISHLIST') AS applied,
                       count(*) FILTER (WHERE %s) AS callbacks
                FROM job_applications a
                JOIN resume_versions v ON v.id = a.resume_version_id
                JOIN resumes r ON r.id = v.resume_id
                WHERE a.user_id = ?
                GROUP BY v.id, r.name, v.version_number, v.label
                ORDER BY applied DESC, r.name, v.version_number
                """.formatted(CALLBACK),
                (rs, i) -> {
                    long applied = rs.getLong("applied");
                    long callbacks = rs.getLong("callbacks");
                    return new ResumeVersionStats(rs.getObject("id", UUID.class), rs.getString("name"),
                            rs.getInt("version_number"), rs.getString("label"), applied, callbacks,
                            percent(callbacks, applied));
                },
                userId);
    }

    public List<SkillDemand> topSkills(UUID userId, int limit) {
        return jdbc.query("""
                SELECT r.skill,
                       count(DISTINCT r.job_description_id) AS jds,
                       count(DISTINCT r.job_description_id) FILTER (WHERE r.priority = 'REQUIRED') AS required_in
                FROM jd_requirements r
                JOIN job_descriptions j ON j.id = r.job_description_id
                WHERE j.user_id = ? AND j.status = 'READY' AND r.category = 'SKILL'
                GROUP BY r.skill
                ORDER BY jds DESC, required_in DESC, r.skill
                LIMIT ?
                """,
                (rs, i) -> new SkillDemand(rs.getString("skill"), rs.getLong("jds"), rs.getLong("required_in")),
                userId, limit);
    }

    /** How many applications ever reached each step (stages can be skipped, hence "reached X or beyond"). */
    public FunnelRow funnel(UUID userId) {
        return jdbc.queryForObject("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE reached_applied) AS applied,
                       count(*) FILTER (WHERE reached_callback) AS callbacks,
                       count(*) FILTER (WHERE reached_interview) AS interviews,
                       count(*) FILTER (WHERE reached_offer) AS offers
                FROM (
                    SELECT a.id,
                           bool_or(h.to_stage <> 'WISHLIST') AS reached_applied,
                           bool_or(h.to_stage IN ('ASSESSMENT', 'INTERVIEWING', 'OFFER')) AS reached_callback,
                           bool_or(h.to_stage IN ('INTERVIEWING', 'OFFER')) AS reached_interview,
                           bool_or(h.to_stage = 'OFFER') AS reached_offer
                    FROM job_applications a
                    JOIN stage_history h ON h.application_id = a.id
                    WHERE a.user_id = ?
                    GROUP BY a.id
                ) per_application
                """,
                (rs, i) -> new FunnelRow(rs.getLong("total"), rs.getLong("applied"), rs.getLong("callbacks"),
                        rs.getLong("interviews"), rs.getLong("offers")),
                userId);
    }

    public static double percent(long part, long whole) {
        return whole == 0 ? 0 : Math.round(1000.0 * part / whole) / 10.0;
    }

    public record SourceRow(String source, long applied, long responses, long callbacks) {
    }

    public record FunnelRow(long total, long applied, long callbacks, long interviews, long offers) {
    }
}
