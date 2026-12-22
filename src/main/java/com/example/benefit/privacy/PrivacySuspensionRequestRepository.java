package com.example.benefit.privacy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * 개인정보 처리 정지 요청 리포지토리.
 */
public interface PrivacySuspensionRequestRepository extends JpaRepository<PrivacySuspensionRequestEntity, Long> {

    List<PrivacySuspensionRequestEntity> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId);

    boolean existsByMemberIdAndStatus(Long memberId, SuspensionRequestStatus status);

    Page<PrivacySuspensionRequestEntity> findByStatus(SuspensionRequestStatus status, Pageable pageable);

    /** 회원 탈퇴(API-026) 시 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PrivacySuspensionRequestEntity r where r.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
