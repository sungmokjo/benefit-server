package com.example.benefit.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 마감된 정책 카드의 재신청 안내 (MIS-01).
 * 신청이 끝난 정책에 "다음 모집은 공고처에서 확인" 안내와 공고처 링크를 붙인다.
 * 다음 회차/다음 모집 예상일 같은 없는 정보는 추정하지 않는다(모르면 공고처 안내만).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReapplyGuide(
        String message,
        String sourceUrl
) {

    private static final String WITH_LINK = "이 정책은 신청이 마감됐어요. 다음 모집 일정은 공고처에서 확인하세요.";
    private static final String NO_LINK = "이 정책은 신청이 마감됐어요. 다음 모집 공고를 기다려 주세요.";

    /** 마감 카드용 안내. sourceUrl이 비어 있으면 링크 없이 안내만. */
    public static ReapplyGuide closed(String sourceUrl) {
        String url = (sourceUrl == null || sourceUrl.isBlank()) ? null : sourceUrl.strip();
        return new ReapplyGuide(url == null ? NO_LINK : WITH_LINK, url);
    }
}
