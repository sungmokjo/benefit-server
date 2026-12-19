package com.example.benefit.domain.eligibility.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 판정에 필요한 다른 기능의 데이터(정책 관계·수집 상태·정책 수정일) 조회. */
@Repository
@RequiredArgsConstructor
public class EligibilityQueryRepository {

    private final JdbcClient jdbcClient;

    /**
     * 주어진 정책들과 중복 수혜 제한 관계(불가·차감·조건부·확인 필요)로 묶인 상대 정책 ID.
     * 사용자에게 보여도 되는(ACTIVE·RECHECK_REQUIRED) 관계만 본다(DUP-01).
     */
    public Set<Long> findRestrictedPartners(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> partners = new HashSet<>();
        jdbcClient.sql("""
                        SELECT policy_a_id, policy_b_id FROM policy_relations
                        WHERE (policy_a_id IN (:ids) OR policy_b_id IN (:ids))
                          AND relation_type IN ('NOT_ALLOWED', 'AMOUNT_REDUCED', 'CONDITIONAL', 'NEEDS_CHECK')
                          AND relation_status IN ('ACTIVE', 'RECHECK_REQUIRED')
                        """)
                .param("ids", policyIds)
                .query((rs, rowNum) -> List.of(rs.getLong("policy_a_id"), rs.getLong("policy_b_id")))
                .list()
                .forEach(pair -> {
                    if (policyIds.contains(pair.get(0))) {
                        partners.add(pair.get(1));
                    }
                    if (policyIds.contains(pair.get(1))) {
                        partners.add(pair.get(0));
                    }
                });
        return partners;
    }

    /** 수집 실패(STALE)·중단(STOPPED)으로 정보가 최신이 아닐 수 있는 원천. */
    public List<StaleSourceRow> findStaleSources() {
        return jdbcClient.sql("""
                        SELECT source, last_success_at FROM collection_sources
                        WHERE source_status IN ('STALE', 'STOPPED')
                        ORDER BY source
                        """)
                .query((rs, rowNum) -> new StaleSourceRow(rs.getString("source"),
                        rs.getObject("last_success_at", LocalDateTime.class)))
                .list();
    }

    public Optional<LocalDate> findPolicyUpdatedAt(Long policyId) {
        return jdbcClient.sql("SELECT updated_at FROM policies WHERE id = :policyId")
                .param("policyId", policyId)
                .query((rs, rowNum) -> rs.getObject("updated_at", LocalDateTime.class))
                .optional()
                .map(LocalDateTime::toLocalDate);
    }

    public record StaleSourceRow(String source, LocalDateTime lastSuccessAt) {
    }
}
