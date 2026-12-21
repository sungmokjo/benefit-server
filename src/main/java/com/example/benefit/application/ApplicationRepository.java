package com.example.benefit.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 신청 이력 리포지토리 (MY-01).
 */
public interface ApplicationRepository extends JpaRepository<ApplicationEntity, Long> {

    /** 회원 소유 신청 이력 페이지 조회. */
    Page<ApplicationEntity> findByMemberId(Long memberId, Pageable pageable);

    /** 회원 소유 신청 이력 건수. */
    long countByMemberId(Long memberId);

    /** 소유 검증용 단건 조회. */
    Optional<ApplicationEntity> findByIdAndMemberId(Long id, Long memberId);

    /** 탈퇴 시 회원 소유 신청 이력 전체 삭제 (API-026). */
    void deleteAllByMemberId(Long memberId);
}
