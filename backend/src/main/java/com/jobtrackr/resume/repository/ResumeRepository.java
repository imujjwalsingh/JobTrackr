package com.jobtrackr.resume.repository;

import com.jobtrackr.resume.domain.Resume;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ResumeRepository extends JpaRepository<Resume, UUID> {

    Optional<Resume> findByIdAndUserId(UUID id, UUID userId);

    List<Resume> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    /** Serialises version-number allocation for one resume (two concurrent "tailor" requests). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resume r where r.id = :id")
    Optional<Resume> findForUpdate(UUID id);
}
