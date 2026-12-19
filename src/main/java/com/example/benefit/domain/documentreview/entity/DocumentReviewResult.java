package com.example.benefit.domain.documentreview.entity;

/** 검토 결과는 이 세 가지로만 표시한다. '서류 적합' 판정은 하지 않는다(DOC-02). 선언 순서가 심각도 순서다. */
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
