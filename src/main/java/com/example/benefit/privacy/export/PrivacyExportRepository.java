package com.example.benefit.privacy.export;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PrivacyExportRepository extends JpaRepository<PrivacyExportEntity, Long> {

    Optional<PrivacyExportEntity> findByIdAndMemberId(Long id, Long memberId);

    Optional<PrivacyExportEntity> findByMemberIdAndIdempotencyKey(Long memberId, String idempotencyKey);

    Optional<PrivacyExportEntity> findFirstByMemberIdAndStatusOrderByIdDesc(Long memberId, ExportStatus status);

    @Modifying
    @Query("delete from PrivacyExportEntity e where e.memberId = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
