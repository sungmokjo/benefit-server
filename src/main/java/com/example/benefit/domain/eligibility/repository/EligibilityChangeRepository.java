package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.EligibilityChange;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** 판정 변경 이력(eligibility_changes). */
public interface EligibilityChangeRepository extends Repository<EligibilityChange, Long> {

    EligibilityChange save(EligibilityChange change);

    @Query("""
            SELECT new com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository$ChangeRow(
                       c.policyId, p.name, p.organization, c.fromStatus, c.toStatus, c.reasonSentence, c.triggerReason,
                       c.changedAt)
              FROM EligibilityChange c JOIN Policy p ON p.id = c.policyId
             WHERE c.memberId = :memberId AND c.changedAt >= :since AND p.duplicateOf IS NULL
             ORDER BY c.changedAt DESC, c.id DESC
            """)
    List<ChangeRow> findRecentRows(@Param("memberId") Long memberId, @Param("since") LocalDateTime since, Pageable pageable);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM EligibilityChange c WHERE c.changedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") LocalDateTime cutoff);

    /** 이유 문장만 지운다(회원이 지운 값이 문장에 남지 않게). */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("UPDATE EligibilityChange c SET c.reasonSentence = NULL WHERE c.memberId = :memberId")
    int clearReasons(@Param("memberId") Long memberId);

    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM EligibilityChange c WHERE c.memberId = :memberId")
    int deleteByMemberId(@Param("memberId") Long memberId);

    /** since 이후에 바뀐 판정, 최근 순으로 limit건. */
    default List<ChangeRow> findRecent(Long memberId, LocalDateTime since, int limit) {
        return findRecentRows(memberId, since, PageRequest.of(0, limit));
    }

    record ChangeRow(Long policyId, String policyName, String organization, MatchStatus fromStatus,
                     MatchStatus toStatus, String reasonSentence, String triggerReason, LocalDateTime changedAt) {
    }
}
