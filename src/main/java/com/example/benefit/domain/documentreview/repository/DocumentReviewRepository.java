package com.example.benefit.domain.documentreview.repository;

import com.example.benefit.domain.documentreview.entity.DocumentReview;
import com.example.benefit.domain.documentreview.entity.ReviewStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** 삭제 쿼리는 검토 결과 행(document_review_findings)이 FK ON DELETE CASCADE로 함께 지워진다. */
public interface DocumentReviewRepository extends JpaRepository<DocumentReview, Long> {

    Optional<DocumentReview> findByIdAndMemberId(Long id, Long memberId);

    /** 보관 기간이 남은 내 검토, 최근에 올린 순. */
    List<DocumentReview> findByMemberIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(Long memberId, LocalDateTime now);

    /** 저장할 때까지 다른 트랜잭션(삭제·동의 철회)이 바꾸지 못하게 잠그고 읽는다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DocumentReview> findForUpdateById(Long id);

    /**
     * 내 검토 행을 먼저 잠근다. 아래 삭제 쿼리는 결과 행부터 지우는데 저장하는 쪽은 검토 행을 잡은 채 결과 행을 넣는다.
     * 순서를 맞추지 않으면 서로 기다리다 DB가 한쪽을 취소한다(MySQL deadlock). 삭제하기 전에 같은 트랜잭션에서 부른다.
     */
    @Query(value = "SELECT id FROM document_reviews WHERE member_id = :memberId FOR UPDATE", nativeQuery = true)
    List<Long> lockAllOfMember(@Param("memberId") Long memberId);

    long countByMemberIdAndStatus(Long memberId, ReviewStatus status);

    long countByStatus(ReviewStatus status);

    /** 한 정책에 보관 중인 내 서류 수(정책마다 5개까지). */
    long countByMemberIdAndPolicyIdAndExpiresAtAfter(Long memberId, Long policyId, LocalDateTime now);

    List<DocumentReview> findByMemberIdAndPolicyIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(Long memberId, Long policyId,
                                                                                            LocalDateTime now);

    /** 같은 정책으로 올려 검토를 마친 다른 서류(보관 기간이 남은 것). */
    List<DocumentReview> findByMemberIdAndPolicyIdAndIdNotAndStatusAndExpiresAtAfter(Long memberId, Long policyId,
                                                                                    Long excludedId, ReviewStatus status,
                                                                                    LocalDateTime now);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DocumentReview r WHERE r.id = :id AND r.memberId = :memberId")
    int deleteOwned(@Param("id") Long id, @Param("memberId") Long memberId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DocumentReview r WHERE r.memberId = :memberId")
    int deleteAllOfMember(@Param("memberId") Long memberId);

    /** 건강 정보 서류(진단서 등)로 판별됐거나 그 유형으로 올린 검토. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            DELETE FROM DocumentReview r
             WHERE r.memberId = :memberId
               AND (r.documentId IN (SELECT d.id FROM DocumentMaster d WHERE d.healthRelated = TRUE)
                    OR r.documentIdHint IN (SELECT d.id FROM DocumentMaster d WHERE d.healthRelated = TRUE))
            """)
    int deleteHealthRelatedOfMember(@Param("memberId") Long memberId);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE DocumentReview r SET r.status = :to, r.completedAt = :now WHERE r.status = :from")
    int changeStatus(@Param("from") ReviewStatus from, @Param("to") ReviewStatus to, @Param("now") LocalDateTime now);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM DocumentReview r WHERE r.expiresAt <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
