package com.jobtrackr.jd.repository;

import com.jobtrackr.jd.domain.JdRequirement;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface JdRequirementRepository extends JpaRepository<JdRequirement, UUID> {

    List<JdRequirement> findAllByJobDescriptionIdOrderByPosition(UUID jobDescriptionId);

    @Modifying
    @Query("delete from JdRequirement r where r.jobDescriptionId = :jobDescriptionId")
    void deleteAllByJobDescriptionId(UUID jobDescriptionId);
}
