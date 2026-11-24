package com.jobtrackr.tracker.repository;

import com.jobtrackr.tracker.domain.StageHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StageHistoryRepository extends JpaRepository<StageHistory, UUID> {

    List<StageHistory> findAllByApplicationIdOrderByChangedAtAsc(UUID applicationId);
}
