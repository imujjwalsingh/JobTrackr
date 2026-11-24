package com.jobtrackr.resume.repository;

import com.jobtrackr.resume.domain.ResumeChunk;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeChunkRepository extends JpaRepository<ResumeChunk, UUID> {

    List<ResumeChunk> findAllByResumeVersionIdOrderByPosition(UUID resumeVersionId);
}
