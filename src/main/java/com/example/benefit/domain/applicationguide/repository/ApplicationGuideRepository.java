package com.example.benefit.domain.applicationguide.repository;

import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

public interface ApplicationGuideRepository extends ListCrudRepository<ApplicationGuide, Long> {

    Optional<ApplicationGuide> findByPolicyId(Long policyId);

    List<ApplicationGuide> findByApplyUrlIsNotNull();

    @Modifying
    @Query("""
            UPDATE policy_application_guides
               SET apply_url_healthy = :healthy, apply_url_checked_at = :checkedAt
             WHERE id = :id
            """)
    void updateApplyUrlHealth(@Param("id") Long id, @Param("healthy") boolean healthy,
                              @Param("checkedAt") LocalDateTime checkedAt);
}
