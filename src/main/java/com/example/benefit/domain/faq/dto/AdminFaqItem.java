package com.example.benefit.domain.faq.dto;

import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.faq.entity.AdminFaq;
import com.example.benefit.faq.FaqCategory;
import java.time.OffsetDateTime;

/**
 * API-140~142, 144 FAQ 한 건.
 *
 * @param categoryLabel 화면에 보이는 분류 이름
 * @param visible 회원에게 보이는지
 * @param sortOrder 작을수록 먼저 보인다
 * @param version 수정 요청에 보낼 값
 */
public record AdminFaqItem(
        Long faqId,
        FaqCategory category,
        String categoryLabel,
        String question,
        String answer,
        boolean visible,
        int sortOrder,
        OffsetDateTime updatedAt,
        long version) {

    public static AdminFaqItem from(AdminFaq faq) {
        return new AdminFaqItem(faq.getId(), faq.getCategory(), faq.getCategory().label(), faq.getQuestion(),
                faq.getAnswer(), faq.isVisible(), faq.getSortOrder(), KstTime.of(faq.getUpdatedAt()), faq.getVersion());
    }
}
