package com.jobtrackr.matcher.repository;

import com.jobtrackr.matcher.domain.RewriteSuggestion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RewriteSuggestionRepository extends JpaRepository<RewriteSuggestion, UUID> {

    List<RewriteSuggestion> findAllByMatchReportIdOrderByCreatedAt(UUID matchReportId);

    Optional<RewriteSuggestion> findByIdAndMatchReportId(UUID id, UUID matchReportId);

    @Modifying
    @Query("delete from RewriteSuggestion s where s.matchReportId = :matchReportId")
    void deleteAllByMatchReportId(UUID matchReportId);
}
