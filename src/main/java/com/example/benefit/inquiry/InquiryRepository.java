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
}
