package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** 회원별 정책 판정 결과(user_policy_match). 판정할 때마다 덮어쓴다. */
public interface PolicyMatchRepository extends Repository<PolicyMatch, PolicyMatch.Key> {

    /** 같은 회원·정책 행이 있으면 덮어쓰고 없으면 넣는다(키를 직접 정하는 엔티티라 merge로 저장된다). */
    PolicyMatch save(PolicyMatch match);

    /** 요약용: 판정 상태·빠진 필드·판정 시각과 정책 마감일. */
    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$MatchRow(
                       m.status, m.missingFields, m.judgedAt, p.applyEndAt)
              FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId
            """)
    List<MatchRow> findRows(@Param("memberId") Long memberId);

    /** 판정 결과 목록용: 정책 이름·기관과 판정 상태·근거(JSON). 정책 이름 순. */
    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$JudgedRow(
                       m.policyId, p.name, p.organization, m.status, m.reasonsJson)
              FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId
             ORDER BY p.name, m.policyId
            """)
    List<JudgedRow> findJudgedRows(@Param("memberId") Long memberId);

    /** 판정하지 않게 된 정책(검수된 규칙이 없어짐)의 예전 결과를 지운다. */
    void deleteByMemberIdAndPolicyId(Long memberId, Long policyId);

    @Query("SELECT m FROM PolicyMatch m WHERE m.memberId = :memberId")
    List<PolicyMatch> findByMemberId(@Param("memberId") Long memberId);

    /** 판정 결과가 있는 회원(매일 재판정 대상). */
    @Query("SELECT DISTINCT m.memberId FROM PolicyMatch m ORDER BY m.memberId")
    List<Long> findMemberIds();

    /** 정책별 지금 판정 상태(다시 판정할 때 바뀐 것만 이력에 남기려고). */
    default Map<Long, MatchStatus> findStatuses(Long memberId) {
        Map<Long, MatchStatus> statuses = new HashMap<>();
        findByMemberId(memberId).forEach(match -> statuses.put(match.getPolicyId(), match.getStatus()));
        return statuses;
    }

    record JudgedRow(Long policyId, String policyName, String organization, MatchStatus status, String reasonsJson) {
    }

    record MatchRow(MatchStatus status, List<String> missingFields, LocalDateTime judgedAt, LocalDateTime applyEndAt) {

        /** 쿼리 결과용: 빠진 필드는 쉼표로 이어 저장돼 있다. */
        public MatchRow(MatchStatus status, String missingFields, LocalDateTime judgedAt, LocalDateTime applyEndAt) {
            this(status, missingFields == null || missingFields.isBlank() ? List.of() : Arrays.asList(missingFields.split(",")),
                    judgedAt, applyEndAt);
        }
    }
}
