package com.example.benefit.domain.eligibility.repository;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.eligibility.entity.EligibilityChange;
import java.time.LocalDateTime;
import java.util.Collection;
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

    @Query("SELECT c FROM EligibilityChange c WHERE c.memberId = :memberId AND c.toStatus = :toStatus")
    List<EligibilityChange> findByToStatus(@Param("memberId") Long memberId, @Param("toStatus") MatchStatus toStatus);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE EligibilityChange c SET c.reasonSentence = NULL WHERE c.id IN :ids")
    int clearReasonsByIds(@Param("ids") Collection<Long> ids);

    /** 중복 수혜 제한 확인 필요로 바뀐 이력 가운데 이유 문장에 이 말이 든 것만 문장을 지운다. 문장은 암호화해 저장해서 읽어 봐야 안다. */
    @Transactional
    default void clearDuplicateReasons(Long memberId, String text) {
        List<Long> ids = findByToStatus(memberId, MatchStatus.DUPLICATE_CHECK).stream()
                .filter(change -> change.getReasonSentence() != null && change.getReasonSentence().contains(text))
                .map(EligibilityChange::getId)
                .toList();
        if (!ids.isEmpty()) {
            clearReasonsByIds(ids);
        }
    }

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
