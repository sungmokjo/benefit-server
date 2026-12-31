package com.example.benefit.received;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 실제 수령 혜택 리포지토리 (MY-02).
 */
public interface ReceivedBenefitRepository extends JpaRepository<ReceivedBenefitEntity, Long> {

    /** 회원 소유 수령 혜택 목록(최근 수령 순). */
    List<ReceivedBenefitEntity> findByMemberIdOrderByReceivedAtDescIdDesc(Long memberId);

    /** 회원 소유 수령 혜택 건수. */
    long countByMemberId(Long memberId);

    /** 소유 검증용 단건 조회. */
    Optional<ReceivedBenefitEntity> findByIdAndMemberId(Long id, Long memberId);

    /** 탈퇴 시 회원 소유 수령 혜택 전체 삭제 (API-026). */
    void deleteAllByMemberId(Long memberId);
}
