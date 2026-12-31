package com.example.benefit.privacy.export;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface PrivacyExportRepository extends JpaRepository<PrivacyExportEntity, Long> {

    Optional<PrivacyExportEntity> findByIdAndMemberId(Long id, Long memberId);

    Optional<PrivacyExportEntity> findByMemberIdAndIdempotencyKey(Long memberId, String idempotencyKey);

    Optional<PrivacyExportEntity> findFirstByMemberIdAndStatusOrderByIdDesc(Long memberId, ExportStatus status);

    long countByMemberIdAndStatusNotAndCreatedAtAfter(Long memberId, ExportStatus status, OffsetDateTime createdAt);

    /** 기한이 지난 파일·토큰을 지운다(요청 기록은 남김). 지운 개수. */
    @Transactional
    @Modifying
    @Query("update PrivacyExportEntity e set e.contentEnc = null, e.downloadTokenHash = null "
            + "where e.expiresAt <= :now and e.contentEnc is not null")
    int purgeExpired(@Param("now") OffsetDateTime now);

    @Modifying
    @Query("delete from PrivacyExportEntity e where e.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
