package com.jobtrackr.jd.repository;

import com.jobtrackr.jd.domain.JobDescription;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobDescriptionRepository extends JpaRepository<JobDescription, UUID> {

    Optional<JobDescription> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    Page<JobDescription> findAllByUserId(UUID userId, Pageable pageable);
}
