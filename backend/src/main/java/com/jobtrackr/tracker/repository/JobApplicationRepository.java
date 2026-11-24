package com.jobtrackr.tracker.repository;

import com.jobtrackr.tracker.domain.ApplicationSource;
import com.jobtrackr.tracker.domain.JobApplication;
import com.jobtrackr.tracker.domain.Stage;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface JobApplicationRepository
        extends JpaRepository<JobApplication, UUID>, JpaSpecificationExecutor<JobApplication> {

    /** Every read is scoped by owner, so one user can never load another user's row by guessing an id. */
    Optional<JobApplication> findByIdAndUserId(UUID id, UUID userId);

    List<JobApplication> findAllByUserIdOrderByStageChangedAtDesc(UUID userId);

    List<JobApplication> findAllByStageAndStageChangedAtBefore(Stage stage, Instant cutoff);

    List<JobApplication> findAllByUserIdAndStageAndStageChangedAtBefore(UUID userId, Stage stage, Instant cutoff);

    static Specification<JobApplication> search(UUID userId, Stage stage, ApplicationSource source, String query) {
        Specification<JobApplication> spec = (root, q, cb) -> cb.equal(root.get("userId"), userId);
        if (stage != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("stage"), stage));
        }
        if (source != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("source"), source));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.strip().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.get("company")), like, '\\'),
                    cb.like(cb.lower(root.get("role")), like, '\\')));
        }
        return spec;
    }
}
