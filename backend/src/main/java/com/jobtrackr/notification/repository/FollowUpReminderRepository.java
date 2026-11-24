package com.jobtrackr.notification.repository;

import com.jobtrackr.notification.domain.FollowUpReminder;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FollowUpReminderRepository extends JpaRepository<FollowUpReminder, UUID> {

    boolean existsByApplicationIdAndStageChangedAt(UUID applicationId, Instant stageChangedAt);

    @Query("select r from FollowUpReminder r where r.applicationId in :applicationIds")
    List<FollowUpReminder> findAllForApplications(Collection<UUID> applicationIds);
}
