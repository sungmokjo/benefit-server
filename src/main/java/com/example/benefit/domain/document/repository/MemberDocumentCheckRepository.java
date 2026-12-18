package com.example.benefit.domain.document.repository;

import com.example.benefit.domain.document.entity.MemberDocumentCheck;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

public interface MemberDocumentCheckRepository extends ListCrudRepository<MemberDocumentCheck, Long> {

    List<MemberDocumentCheck> findByMemberIdAndPolicyIdIn(Long memberId, Collection<Long> policyIds);

    /** 서류 체크를 한 번이라도 저장한 정책. 관심 정책(NTF-01)·신청 이력(MY-01)이 생기면 거기에 합친다. */
    @Query("SELECT DISTINCT policy_id FROM member_document_checks WHERE member_id = :memberId ORDER BY policy_id")
    List<Long> findPolicyIdsByMemberId(@Param("memberId") Long memberId);

    @Modifying
    @Query("""
            UPDATE member_document_checks
               SET checked = :checked, updated_at = :updatedAt
             WHERE member_id = :memberId AND policy_id = :policyId AND document_id = :documentId
            """)
    int updateChecked(@Param("memberId") Long memberId, @Param("policyId") Long policyId,
                      @Param("documentId") Long documentId, @Param("checked") boolean checked,
                      @Param("updatedAt") LocalDateTime updatedAt);
}
