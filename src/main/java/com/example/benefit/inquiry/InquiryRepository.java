package com.example.benefit.inquiry;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 1:1 문의 리포지토리.
 */
public interface InquiryRepository extends JpaRepository<InquiryEntity, Long> {

    /** 회원 소유 문의 목록(정렬은 Pageable). */
    Page<InquiryEntity> findByMemberId(Long memberId, Pageable pageable);

    /** 회원이 남긴 문의 가운데 이 상태인 건수. */
    long countByMemberIdAndStatus(Long memberId, InquiryStatus status);

    /** 운영자: 상태별 문의 목록(정렬은 Pageable). */
    Page<InquiryEntity> findByStatus(InquiryStatus status, Pageable pageable);

    /** 회원 탈퇴(API-026) 시 문의 삭제. */
    void deleteAllByMemberId(Long memberId);
}
