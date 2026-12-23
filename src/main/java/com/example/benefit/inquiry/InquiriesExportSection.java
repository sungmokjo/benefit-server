package com.example.benefit.inquiry;

import com.example.benefit.privacy.export.PrivacyExportSection;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Comparator;

/** 개인정보 내보내기(API-023): 1:1 문의 내역. */
@Component
class InquiriesExportSection implements PrivacyExportSection {

    private final InquiryRepository inquiryRepository;

    InquiriesExportSection(InquiryRepository inquiryRepository) {
        this.inquiryRepository = inquiryRepository;
    }

    public record Inquiry(String category, String title, String content, String replyEmail, String status, String answer,
                   OffsetDateTime createdAt, OffsetDateTime answeredAt) {
    }

    @Override
    public String name() {
        return "inquiries";
    }

    @Override
    public int order() {
        return 50;
    }

    @Override
    public Object export(Long memberId) {
        return inquiryRepository.findByMemberId(memberId, Pageable.unpaged()).getContent().stream()
                .sorted(Comparator.comparing(InquiryEntity::getCreatedAt))
                .map(i -> new Inquiry(String.valueOf(i.getCategory()), i.getTitle(), i.getContent(),
                        i.getReplyEmail(), String.valueOf(i.getStatus()), i.getAnswer(), i.getCreatedAt(), i.getAnsweredAt()))
                .toList();
    }
}
