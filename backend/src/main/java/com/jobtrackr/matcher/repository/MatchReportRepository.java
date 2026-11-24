package com.jobtrackr.matcher.repository;

import com.jobtrackr.matcher.domain.MatchReport;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchReportRepository extends JpaRepository<MatchReport, UUID> {

    Optional<MatchReport> findByIdAndUserId(UUID id, UUID userId);

    List<MatchReport> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<MatchReport> findAllByUserIdAndApplicationIdOrderByCreatedAtDesc(UUID userId, UUID applicationId);
}
