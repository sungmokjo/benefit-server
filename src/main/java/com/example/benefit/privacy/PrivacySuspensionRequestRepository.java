package com.example.benefit.privacy;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 개인정보 처리 정지 요청 리포지토리.
 */
public interface PrivacySuspensionRequestRepository extends JpaRepository<PrivacySuspensionRequestEntity, Long> {

    List<PrivacySuspensionRequestEntity> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId);

    boolean existsByMemberIdAndStatus(Long memberId, SuspensionRequestStatus status);

    /** 완료했고 회원이 다시 켜지 않은 요청이 있는지(status에 COMPLETED). */
    boolean existsByMemberIdAndStatusAndResumedAtIsNull(Long memberId, SuspensionRequestStatus status);

    List<PrivacySuspensionRequestEntity> findByMemberIdAndStatusAndResumedAtIsNull(Long memberId, SuspensionRequestStatus status);

    /** 요청한 회원. 요청을 잠그기 전에 회원부터 잠글 때 쓴다. */
    @Query("select r.memberId from PrivacySuspensionRequestEntity r where r.id = :id")
    Optional<Long> findMemberIdById(@Param("id") Long id);

    /** 두 운영자가 같은 요청을 함께 처리하지 못하게 이 트랜잭션이 끝날 때까지 잠그고 읽는다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PrivacySuspensionRequestEntity r where r.id = :id")
    Optional<PrivacySuspensionRequestEntity> findByIdForUpdate(@Param("id") Long id);

    List<PrivacySuspensionRequestEntity> findByStatusAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
            SuspensionRequestStatus status, OffsetDateTime createdUntil);

    Page<PrivacySuspensionRequestEntity> findByStatus(SuspensionRequestStatus status, Pageable pageable);

    /** 회원 탈퇴(API-026) 시 삭제. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PrivacySuspensionRequestEntity r where r.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
