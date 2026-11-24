package com.jobtrackr.resume.repository;

import com.jobtrackr.resume.domain.ResumeVersion;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ResumeVersionRepository extends JpaRepository<ResumeVersion, UUID> {

    @Query("""
            select v from ResumeVersion v
            where v.id = :id and exists (select 1 from Resume r where r.id = v.resumeId and r.userId = :userId)
            """)
    Optional<ResumeVersion> findOwned(UUID id, UUID userId);

    List<ResumeVersion> findAllByResumeIdInOrderByVersionNumberDesc(Collection<UUID> resumeIds);

    @Query("select coalesce(max(v.versionNumber), 0) from ResumeVersion v where v.resumeId = :resumeId")
    int maxVersionNumber(UUID resumeId);
}
