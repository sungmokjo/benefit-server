package com.example.benefit.domain.applicationguide.repository;

import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ApplicationGuideRepository extends JpaRepository<ApplicationGuide, Long> {

    Optional<ApplicationGuide> findByPolicyId(Long policyId);

    List<ApplicationGuide> findByPolicyIdIn(Collection<Long> policyIds);

    List<ApplicationGuide> findByApplyUrlIsNotNull();

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ApplicationGuide g
               SET g.applyUrlHealthy = :healthy, g.applyUrlCheckedAt = :checkedAt
             WHERE g.id = :id
            """)
    void updateApplyUrlHealth(@Param("id") Long id, @Param("healthy") boolean healthy,
                              @Param("checkedAt") LocalDateTime checkedAt);
}
