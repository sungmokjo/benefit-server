package com.example.benefit.domain.aiexplanation.repository;

import com.example.benefit.domain.aiexplanation.entity.GlossaryTerm;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface GlossaryTermRepository extends Repository<GlossaryTerm, Long> {

    /** 공통 풀이와 이 정책 전용 풀이 중 검수를 마친 것. */
    @Query("""
            SELECT g FROM GlossaryTerm g
             WHERE g.reviewed = TRUE AND (g.policyId IS NULL OR g.policyId = :policyId)
             ORDER BY g.id
            """)
    List<GlossaryTerm> findReviewedFor(@Param("policyId") Long policyId);
}
