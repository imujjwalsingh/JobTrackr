package com.jobtrackr.jd.repository;

import com.jobtrackr.common.persistence.PgVector;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RequirementEmbeddingRepository {

    private final JdbcTemplate jdbc;

    public RequirementEmbeddingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void saveEmbeddings(List<UUID> requirementIds, List<float[]> vectors) {
        List<Object[]> rows = new ArrayList<>(requirementIds.size());
        for (int i = 0; i < requirementIds.size(); i++) {
            rows.add(new Object[] {PgVector.toLiteral(vectors.get(i)), requirementIds.get(i)});
        }
        jdbc.batchUpdate("UPDATE jd_requirements SET embedding = ?::vector WHERE id = ?", rows);
    }
}
