package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.PolicyType;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** 회원별 정책 판정 결과(user_policy_match). 같은 정책이 여러 개면(Policy.duplicateOf) 판정은 모두 하고, 목록과 개수에는 대표만 넣는다. 회원의 첫 판정은 판정 작업이 모든 정책을 한꺼번에 남긴다. */
public interface PolicyMatchRepository extends Repository<PolicyMatch, PolicyMatch.Key> {

    /** 같은 회원·정책 행이 있으면 덮어쓰고 없으면 넣는다(키를 직접 정하는 엔티티라 merge로 저장된다). */
    PolicyMatch save(PolicyMatch match);

    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$StatusCount(m.status, COUNT(m))
              FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND p.duplicateOf IS NULL GROUP BY m.status
            """)
    List<StatusCount> countByStatus(@Param("memberId") Long memberId);

    /** 아직 마감 전이고 마감이 to보다 앞인 정책 수. 오늘 자정으로 저장된 마감은 오늘 끝까지다({@code ApplyEnd}). */
    @Query("""
            SELECT COUNT(m) FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.status IN :statuses AND p.duplicateOf IS NULL
               AND (p.applyEndAt >= :now OR p.applyEndAt = :today) AND p.applyEndAt < :to
            """)
    long countEndingBefore(@Param("memberId") Long memberId, @Param("statuses") Collection<MatchStatus> statuses,
                           @Param("now") LocalDateTime now, @Param("today") LocalDateTime today,
                           @Param("to") LocalDateTime to);

    /**
     * 판정 결과 목록용: 정책 이름·기관과 판정 상태·근거(JSON). 신청 가능성 높음부터 대상 아님까지, 같은 상태 안에서는 정책 이름 순.
     *
     * @param anyPolicy true면 policyIds를 보지 않고, 같은 정책은 대표만 준다. 고른 정책은 대표가 아니어도 준다
     */
    @Query(value = """
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$JudgedRow(
                       m.policyId, p.name, p.organization, m.status, m.reasonsJson)
              FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.status IN :statuses AND (:anyPolicy = TRUE AND p.duplicateOf IS NULL OR m.policyId IN :policyIds)
             ORDER BY CASE m.status
                          WHEN com.example.benefit.common.enums.MatchStatus.LIKELY THEN 0
                          WHEN com.example.benefit.common.enums.MatchStatus.DUPLICATE_CHECK THEN 1
                          WHEN com.example.benefit.common.enums.MatchStatus.NEEDS_INFO THEN 2
                          WHEN com.example.benefit.common.enums.MatchStatus.NOTICE_CHECK THEN 3
                          WHEN com.example.benefit.common.enums.MatchStatus.PARTIAL THEN 4
                          WHEN com.example.benefit.common.enums.MatchStatus.UPCOMING THEN 5
                          WHEN com.example.benefit.common.enums.MatchStatus.CLOSED THEN 6
                          ELSE 7
                      END, p.name, m.policyId
            """, countQuery = """
            SELECT COUNT(m) FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.status IN :statuses AND (:anyPolicy = TRUE AND p.duplicateOf IS NULL OR m.policyId IN :policyIds)
            """)
    Page<JudgedRow> findJudgedRows(@Param("memberId") Long memberId, @Param("statuses") Collection<MatchStatus> statuses,
                                   @Param("anyPolicy") boolean anyPolicy, @Param("policyIds") Collection<Long> policyIds,
                                   Pageable pageable);

    boolean existsByMemberId(Long memberId);

    Optional<PolicyMatch> findByMemberIdAndPolicyId(Long memberId, Long policyId);

    List<PolicyMatch> findByMemberIdAndPolicyIdIn(Long memberId, Collection<Long> policyIds);

    /** 판정 결과가 있는 회원(매일 재판정 대상). */
    @Query("SELECT DISTINCT m.memberId FROM PolicyMatch m ORDER BY m.memberId")
    List<Long> findMemberIds();

    /** 회원이 더 알려주면 다시 판정할 수 있는 정책과 빠진 항목(쉼표 구분), 정책 번호 순. 판정 근거는 길고 암호화돼 있어 읽지 않는다. */
    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$MissingRow(
                       m.policyId, m.missingFields)
              FROM PolicyMatch m
             WHERE m.memberId = :memberId AND m.missingFields IS NOT NULL
               AND NOT EXISTS (SELECT 1 FROM Policy p WHERE p.id = m.policyId AND p.duplicateOf IS NOT NULL)
               AND m.status = com.example.benefit.common.enums.MatchStatus.NEEDS_INFO
             ORDER BY m.policyId
            """)
    List<MissingRow> findMissingFields(@Param("memberId") Long memberId);

    List<PolicyMatch> findByMemberIdAndStatusIn(Long memberId, Collection<MatchStatus> statuses);

    /** 맞춤 혜택 목록에 넣을 정책과 정렬에 쓸 값. 정책 원문과 판정 근거는 길어서 읽지 않는다. policyType·category가 null이면 거르지 않는다. */
    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.PolicyMatchRepository$ListedRow(
                       m.policyId, m.status, p.applyEndAt, p.applyAlwaysOpen, p.createdAt)
              FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.status IN :statuses AND p.duplicateOf IS NULL
               AND (:policyType IS NULL OR p.policyType = :policyType)
               AND (:category IS NULL OR p.category = :category)
            """)
    List<ListedRow> findListedRows(@Param("memberId") Long memberId, @Param("statuses") Collection<MatchStatus> statuses,
                                   @Param("policyType") PolicyType policyType, @Param("category") Category category);

    /** {@link #findListedRows}가 주는 정책 수. */
    @Query("""
            SELECT COUNT(m) FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.status IN :statuses AND p.duplicateOf IS NULL
               AND (:policyType IS NULL OR p.policyType = :policyType)
               AND (:category IS NULL OR p.category = :category)
            """)
    long countListed(@Param("memberId") Long memberId, @Param("statuses") Collection<MatchStatus> statuses,
                     @Param("policyType") PolicyType policyType, @Param("category") Category category);

    /**
     * 검토한 규칙으로 맞춰 보고 '대상 아님'이 된 정책(이름 순). 규칙 없이 사는 지역만 달라 빠진 정책은
     * 수천 건이라 넣지 않는다. policyType·category가 null이면 거르지 않는다.
     */
    @Query("""
            SELECT m.policyId FROM PolicyMatch m JOIN Policy p ON p.id = m.policyId
             WHERE m.memberId = :memberId AND m.ruleVersion IS NOT NULL AND p.duplicateOf IS NULL
               AND m.status = com.example.benefit.common.enums.MatchStatus.NOT_ELIGIBLE
               AND (:policyType IS NULL OR p.policyType = :policyType)
               AND (:category IS NULL OR p.category = :category)
             ORDER BY p.name, m.policyId
            """)
    List<Long> findExcludedPolicyIds(@Param("memberId") Long memberId, @Param("policyType") PolicyType policyType,
                                     @Param("category") Category category, Limit limit);

    record ListedRow(Long policyId, MatchStatus status, LocalDateTime applyEndAt, boolean applyAlwaysOpen,
                     LocalDateTime createdAt) {
    }

    record JudgedRow(Long policyId, String policyName, String organization, MatchStatus status, String reasonsJson) {
    }

    record StatusCount(MatchStatus status, long count) {
    }

    record MissingRow(Long policyId, String missingFields) {
    }
}
