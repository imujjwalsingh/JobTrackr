package com.jobtrackr.resume.repository;

import com.jobtrackr.common.persistence.PgVector;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChunkEmbeddingRepository {

    private final JdbcTemplate jdbc;

    public ChunkEmbeddingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void saveEmbeddings(List<UUID> chunkIds, List<float[]> vectors) {
        List<Object[]> rows = new ArrayList<>(chunkIds.size());
        for (int i = 0; i < chunkIds.size(); i++) {
            rows.add(new Object[] {PgVector.toLiteral(vectors.get(i)), chunkIds.get(i)});
        }
        jdbc.batchUpdate("UPDATE resume_chunks SET embedding = ?::vector WHERE id = ?", rows);
    }
}
