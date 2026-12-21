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

    record InquiryPage(List<Inquiry> items, PageMeta meta) {
    }
}
