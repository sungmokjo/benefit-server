package com.example.benefit.domain.documentreview.entity;

/**
 * 검토 결과는 이 세 가지로만 표시한다(화면: 누락 / 확인 필요 / 형식상 이상 없음). '서류 적합' 판정은 하지 않는다(DOC-02).
 * 올린 서류는 확인 필요나 형식상 이상 없음이고, 누락은 아직 올리지 않은 필수 서류 행에만 쓴다. 선언 순서가 심각도 순서다.
 */
public enum DocumentReviewResult {
    MISSING,
    NEEDS_CHECK,
    NO_ISSUE_FOUND;

    public static DocumentReviewResult worst(Iterable<DocumentReviewResult> results) {
        DocumentReviewResult worst = NO_ISSUE_FOUND;
        for (DocumentReviewResult result : results) {
            if (result.ordinal() < worst.ordinal()) {
                worst = result;
            }
        }
        return worst;
    }
}
