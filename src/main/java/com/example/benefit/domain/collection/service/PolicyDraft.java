package com.example.benefit.domain.collection.service;

import com.example.benefit.common.enums.PolicyType;
import java.time.LocalDateTime;
import lombok.Builder;

/**
 * 원천 응답 하나를 policies 열에 맞춘 정규화본(DAT-01 처리 로직 3).
 * 열 길이를 넘는 글은 잘라 끝에 '…'를 붙이고, 길이를 넘는 링크는 버린다(잘린 링크는 열리지 않으니까).
 */
@Builder
public record PolicyDraft(
        String name,
        String organization,
        PolicyType policyType,
        String sourceCategory,
        LocalDateTime applyStartAt,
        LocalDateTime applyEndAt,
        boolean applyAlwaysOpen,
        String applyPeriodText,
        String applyPlaceText,
        String applyMethodText,
        String applyUrl,
        String sourceUrl,
        String targetText,
        String selectionCriteria,
        String supportContent,
        String supportPeriodText,
        String contactText,
        String lawBasis,
        String documentsText,
        LocalDateTime sourceModifiedAt
) {

    /** TEXT 열(65,535바이트)에 4바이트 글자만 와도 들어가는 길이 */
    static final int TEXT_LIMIT = 16_000;

    public PolicyDraft {
        name = cut(name, 300);
        organization = cut(organization, 200);
        sourceCategory = cut(sourceCategory, 300);
        applyPeriodText = cut(applyPeriodText, 500);
        applyPlaceText = cut(applyPlaceText, 500);
        applyMethodText = cut(applyMethodText, TEXT_LIMIT);
        applyUrl = link(applyUrl);
        sourceUrl = link(sourceUrl);
        targetText = cut(targetText, TEXT_LIMIT);
        selectionCriteria = cut(selectionCriteria, TEXT_LIMIT);
        supportContent = cut(supportContent, TEXT_LIMIT);
        supportPeriodText = cut(supportPeriodText, 300);
        contactText = cut(contactText, 500);
        lawBasis = cut(lawBasis, 1000);
        documentsText = cut(documentsText, TEXT_LIMIT);
        if (applyAlwaysOpen) {
            applyStartAt = null;
            applyEndAt = null;
        }
    }

    static String cut(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        int end = max - 1;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + "…";
    }

    private static String link(String url) {
        return url == null || url.length() > 1000 ? null : url;
    }
}
