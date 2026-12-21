package com.example.benefit.legal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 약관·정책 문서 리포지토리.
 */
public interface LegalDocumentRepository extends JpaRepository<LegalDocumentEntity, Long> {

    /** 현재 시행 중인 버전: 시행일이 기준일 이전인 것 중 가장 최근. */
    Optional<LegalDocumentEntity> findFirstByTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
            LegalDocumentType type, LocalDate date);

    Optional<LegalDocumentEntity> findByTypeAndVersion(LegalDocumentType type, String version);

    /** 모든 버전(시행 예정 포함), 최신순. */
    List<LegalDocumentEntity> findByTypeOrderByEffectiveFromDescIdDesc(LegalDocumentType type);
}
