package com.example.benefit.common.enums;

/**
 * 알림 종류 NotificationType (명세 5장, NTF-01~03).
 */
public enum NotificationType {
    APPLY_START,          // 신청 시작
    DEADLINE,             // 마감 D-7·D-3·D-1
    EXTRA_DEADLINE,       // 정책별 추가 마감(예: 가구원 동의 마감)
    DOCUMENT_REMINDER,    // 서류 준비 — 체크리스트 미완료이고 마감 D-5
    NEW_MATCH,            // 신규 맞춤 정책
    POLICY_CHANGED,       // 관심 정책 내용 변경
    RESULT_ANNOUNCEMENT,  // 결과 발표
    REAPPLY,              // 재모집
    PRIVACY_REQUEST_PROCESSED, // 개인정보 처리 정지 요청의 처리 결과 (명세 5장 외 추가)
    INQUIRY_ANSWERED      // 1:1 문의 답변 등록 (명세 5장 외 추가, S11 알림함 "문의 답변")
}
