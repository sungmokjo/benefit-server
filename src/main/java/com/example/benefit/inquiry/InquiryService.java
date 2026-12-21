package com.example.benefit.inquiry;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;

import java.util.List;

/**
 * 1:1 문의 서비스 계약.
 */
public interface InquiryService {

    /** API-124: 문의 등록. */
    Inquiry create(Long memberId, InquiryCreateRequest request);

    /** API-125: 내 문의 내역(최신순). */
    InquiryPage list(Long memberId, int page, int size);

    /** 운영자: 문의 목록(status가 null이면 전체, 최신순). */
    InquiryPage adminList(InquiryStatus status, int page, int size);

    /** 운영자: 답변 등록(이미 답변했으면 수정). 첫 답변이면 회원 알림함에 INQUIRY_ANSWERED 알림을 남긴다. */
    Inquiry answer(Long inquiryId, String answer);

    record InquiryPage(List<Inquiry> items, PageMeta meta) {
    }
}
