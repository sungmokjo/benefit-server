package com.example.benefit.domain.documentreview.entity;

public enum ReviewStatus {
    PROCESSING,
    DONE,
    /** 글자를 읽지 못함(OCR 신뢰도 낮음·읽기 실패) — 다시 찍어 올려야 한다 */
    RETAKE_REQUIRED,
    /** 서류 유형을 판별하지 못함 — 유형을 골라(documentIdHint) 다시 올려야 한다 */
    TYPE_SELECTION_REQUIRED
}
