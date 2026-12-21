package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.MemberDocumentCheck;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MemberDocumentCheckRepository extends JpaRepository<MemberDocumentCheck, Long> {

    List<MemberDocumentCheck> findByMemberIdAndPolicyIdIn(Long memberId, Collection<Long> policyIds);

    /** 서류 체크를 한 번이라도 저장한 정책. 관심 정책(NTF-01)·신청 이력(MY-01)이 생기면 거기에 합친다. */
    @Query("SELECT DISTINCT c.policyId FROM MemberDocumentCheck c WHERE c.memberId = :memberId ORDER BY c.policyId")
    List<Long> findPolicyIdsByMemberId(@Param("memberId") Long memberId);

    /** 이 정책에서 준비했다고 체크한 서류. */
    @Query("""
            SELECT c.documentId FROM MemberDocumentCheck c
             WHERE c.memberId = :memberId AND c.policyId = :policyId AND c.checked = TRUE
            """)
    List<Long> findCheckedDocumentIds(@Param("memberId") Long memberId, @Param("policyId") Long policyId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE MemberDocumentCheck c
               SET c.checked = :checked, c.updatedAt = :updatedAt
             WHERE c.memberId = :memberId AND c.policyId = :policyId AND c.documentId = :documentId
            """)
    int updateChecked(@Param("memberId") Long memberId, @Param("policyId") Long policyId,
                      @Param("documentId") Long documentId, @Param("checked") boolean checked,
                      @Param("updatedAt") LocalDateTime updatedAt);
}
