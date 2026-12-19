package com.example.benefit.domain.aiexplanation.repository;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class GlossaryTermRepository {

    private final JdbcClient jdbcClient;

    /** 공통 풀이와 이 정책 전용 풀이 중 검수를 마친 것. */
    public List<GlossaryTerm> findReviewedFor(Long policyId) {
        return jdbcClient.sql("""
                        SELECT id, term, definition, source_name, source_url, policy_id FROM glossary_terms
                        WHERE reviewed = TRUE AND (policy_id IS NULL OR policy_id = :policyId)
                        ORDER BY id
                        """)
                .param("policyId", policyId)
                .query(GlossaryTerm.class)
                .list();
    }
}
