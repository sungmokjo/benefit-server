package com.example.benefit.domain.documentreview.repository;

import com.example.benefit.domain.documentreview.entity.DocumentReview;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/** 삭제 쿼리는 검토 결과 행이 FK ON DELETE CASCADE로 함께 지워진다. */
public interface DocumentReviewRepository extends CrudRepository<DocumentReview, Long> {

    Optional<DocumentReview> findByIdAndMemberId(Long id, Long memberId);

    /** 보관 기간이 남은 내 검토, 최근에 올린 순. */
    List<DocumentReview> findByMemberIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(Long memberId, LocalDateTime now);

    List<DocumentReview> findByMemberIdAndPolicyIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(Long memberId, Long policyId,
                                                                                            LocalDateTime now);

    @Modifying
    @Query("DELETE FROM document_reviews WHERE id = :id AND member_id = :memberId")
    int deleteOwned(@Param("id") Long id, @Param("memberId") Long memberId);

    @Modifying
    @Query("DELETE FROM document_reviews WHERE member_id = :memberId")
    int deleteAllOfMember(@Param("memberId") Long memberId);

    /** 건강 정보 서류(진단서 등)로 판별됐거나 그 유형으로 올린 검토. */
    @Modifying
    @Query("""
            DELETE FROM document_reviews
            WHERE member_id = :memberId
              AND (document_id IN (SELECT id FROM document_masters WHERE health_related = TRUE)
                   OR document_id_hint IN (SELECT id FROM document_masters WHERE health_related = TRUE))
            """)
    int deleteHealthRelatedOfMember(@Param("memberId") Long memberId);

    @Modifying
    @Query("DELETE FROM document_reviews WHERE expires_at <= :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
