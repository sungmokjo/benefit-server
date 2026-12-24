package com.example.benefit.common.audit;

/**
 * 운영 감사 로그 행위(명세 공통 규칙). 필요한 행위가 생기면 여기에 더한다.
 * 운영 알림 채널이 아직 없어 수집 운영 경보(COLLECTION_STOPPED, COLLECTION_KEY_ALERT)도 여기에 남긴다(행위자 system:collection).
 */
public enum AuditAction {
    NOTICE_CREATED,
    NOTICE_UPDATED,
    NOTICE_STATUS_CHANGED,
    NOTICE_PINNED,
    NOTICE_DELETED,
    FILE_UPLOADED,
    FILE_DELETED,
    FAQ_CHANGED,
    BANNER_CHANGED,
    INQUIRY_VIEWED,
    REFERENCE_APPROVED,
    /** 개인정보 처리 정지 요청을 완료하거나 거절했다(PRF-02) */
    PRIVACY_SUSPENSION_PROCESSED,
    /** 처리 정지 요청의 처리 기한이 가깝거나 지났다(PRF-02, 행위자 system:scheduler) */
    PRIVACY_SUSPENSION_DUE,
    /** 수집한 원문으로 정책 서류 목록을 한꺼번에 채웠다(DOC-01) */
    POLICY_DOCUMENTS_FILLED,
    /** 정책의 필요 서류 목록을 통째로 바꿨다(API-088) */
    POLICY_DOCUMENTS_REPLACED,
    /** 정책의 신청 단계 검수본을 저장했다(API-089) */
    APPLICATION_STEPS_SAVED,
    COLLECTION_RUN,
    /** 응답 형식이 바뀌어 원천 수집을 멈췄다(DAT-01) */
    COLLECTION_STOPPED,
    /** 원천이 인증키를 받지 않았거나 인증키 만료가 가깝다(DAT-01) */
    COLLECTION_KEY_ALERT
}
